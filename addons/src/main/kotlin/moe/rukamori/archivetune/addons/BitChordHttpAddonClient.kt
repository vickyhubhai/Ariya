package moe.rukamori.archivetune.addons

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.net.InetAddress
import java.net.URLEncoder
import java.net.UnknownHostException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * BitChord HTTP add-on client.
 *
 * Transport hardened after OpenTune's `AddonHttp`: bounded timeouts, no ambient
 * cookies/authenticators, redirects followed manually so a public add-on can never
 * bounce the app onto this device's own loopback services, and a DNS guard that
 * refuses private/loopback answers for internet names (DNS-rebinding defense).
 * Add-on base URLs must be HTTPS, or plain HTTP to this device itself.
 */
class BitChordHttpAddonClient(
    baseClient: OkHttpClient = defaultClient,
) {
    // Derived lazily so constructing the manager never touches the network stack
    // (and unit tests handing in a mock client stay hermetic); falls back to the
    // injected client if it cannot be rebuilt.
    private val httpClient: OkHttpClient by lazy {
        runCatching {
            baseClient.newBuilder()
                .cookieJar(CookieJar.NO_COOKIES)
                .authenticator(Authenticator.NONE)
                .proxyAuthenticator(Authenticator.NONE)
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.SECONDS)
                .dns { host ->
                    val addresses = Dns.SYSTEM.lookup(host)
                    val allowed = if (isLoopbackHost(host)) {
                        addresses.all { it.isLoopbackAddress }
                    } else {
                        addresses.all(::isPublicAddress)
                    }
                    if (addresses.isEmpty() || !allowed) {
                        throw UnknownHostException("Add-ons must use a public HTTPS address, or HTTP on this device.")
                    }
                    addresses
                }
                .build()
        }.getOrElse { err ->
            Timber.tag(TAG).w(err, "Could not harden add-on HTTP client; using injected client as-is")
            baseClient
        }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // Per-add-on 429 cooldowns (epoch-ms until which requests are skipped fast).
    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()
    // Manifest cache: descriptor id -> (fetchedAtMs, merged descriptor).
    private val manifestCache = ConcurrentHashMap<String, Pair<Long, AddonDescriptor>>()

    suspend fun search(
        addon: AddonDescriptor,
        query: String,
        title: String = "",
        artist: String = "",
        quality: String,
    ): Result<List<AddonTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            checkCooldown(addon.id)
            val base = validatedBase(addon)
            val httpUrl = "$base/search".toHttpUrlOrNull()
                ?: throw IOException("Invalid search URL for addon ${addon.id}")
            val urlBuilder = httpUrl.newBuilder()
            addon.defaultSettings.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
            urlBuilder.setQueryParameter("quality", quality)
            urlBuilder.setQueryParameter("q", query)
            if (title.isNotBlank()) urlBuilder.setQueryParameter("title", title)
            if (artist.isNotBlank()) urlBuilder.setQueryParameter("artist", artist)

            val request = Request.Builder().url(urlBuilder.build()).header("Accept", "application/json").build()
            val body = executeText(request, addon.id)
            AddonResponseParser.parseTracks(body)
        }
    }

    suspend fun stream(
        addon: AddonDescriptor,
        trackId: String,
        quality: String,
    ): Result<AddonStream?> = withContext(Dispatchers.IO) {
        runCatching {
            checkCooldown(addon.id)
            val base = validatedBase(addon)
            val encodedId = URLEncoder.encode(trackId, "UTF-8").replace("+", "%20")
            val httpUrl = "$base/stream/$encodedId".toHttpUrlOrNull()
                ?: throw IOException("Invalid stream URL for addon ${addon.id}")
            val urlBuilder = httpUrl.newBuilder()
            addon.defaultSettings.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
            urlBuilder.setQueryParameter("quality", quality)

            val request = Request.Builder().url(urlBuilder.build()).header("Accept", "application/json").build()
            val body = executeText(request, addon.id, allowEmpty = true)
            if (body.isBlank()) return@runCatching null

            val parsed = parseStreamBody(body, addon.id) ?: return@runCatching null
            // The media address itself must be a safe public URL (or this device).
            if (validatedMediaUrl(parsed.url) == null) {
                Timber.tag(TAG).w("Stream URL rejected for $trackId in ${addon.id}")
                null
            } else {
                parsed
            }
        }
    }

    /**
     * Fetches and caches the add-on's own `manifest.json`, merged onto [addon]
     * (permission flags, quality options, settings defaults). Fail-soft: any error
     * returns null and the caller keeps the descriptor it already has.
     */
    suspend fun manifest(addon: AddonDescriptor): AddonDescriptor? = withContext(Dispatchers.IO) {
        runCatching {
            val base = validatedBase(addon)
            val cached = manifestCache[addon.id]
            if (cached != null && System.currentTimeMillis() - cached.first < MANIFEST_TTL_MS) {
                return@runCatching cached.second
            }
            val request = Request.Builder().url("$base/manifest.json")
                .header("Accept", "application/json").build()
            val body = executeText(request, addon.id)
            val detected = AddonUrlDetector().detect(body, "$base/manifest.json").getOrNull()
                ?: return@runCatching null
            val fresh = (detected as? DetectedAddonSource.HttpAddon)?.descriptor ?: return@runCatching null
            val merged = addon.copy(
                allowDownloads = fresh.allowDownloads,
                outputRequired = fresh.outputRequired,
                qualityOptions = fresh.qualityOptions.ifEmpty { addon.qualityOptions },
                defaultSettings = fresh.defaultSettings.ifEmpty { addon.defaultSettings },
                name = fresh.name.ifBlank { addon.name },
                version = fresh.version.ifBlank { addon.version },
            )
            manifestCache[addon.id] = System.currentTimeMillis() to merged
            merged
        }.getOrNull()
    }

    fun resolveQualityParam(addon: AddonDescriptor, pickedQuality: String?, requestedQuality: Int): String {
        if (!pickedQuality.isNullOrBlank()) {
            if (addon.qualityOptions.isEmpty()) return pickedQuality
            val match = addon.qualityOptions.firstOrNull { it.value.equals(pickedQuality, ignoreCase = true) }
            if (match != null) return match.value
        }

        val tier = when {
            requestedQuality >= 3 -> "LOSSLESS"
            requestedQuality == 2 -> "HIGH"
            else -> "LOW"
        }
        if (addon.qualityOptions.isEmpty()) return tier

        val keywords = if (tier == "HIGH") listOf("high", "320", "normal", "standard") else listOf("low", "96", "128", "min")
        return if (tier == "LOSSLESS") {
            addon.qualityOptions.first().value
        } else {
            addon.qualityOptions.firstOrNull { opt ->
                keywords.any { k -> opt.value.contains(k, ignoreCase = true) || opt.label.contains(k, ignoreCase = true) }
            }?.value ?: addon.qualityOptions.first().value
        }
    }

    private fun parseStreamBody(body: String, addonId: String): AddonStream? {
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            ?: return AddonResponseParser.parseStream(body, addonId)

        val errorMsg = obj["error"]?.jsonPrimitive?.content
        val url = obj["url"]?.jsonPrimitive?.content ?: obj["streamUrl"]?.jsonPrimitive?.content
        if (!errorMsg.isNullOrBlank() && url.isNullOrBlank()) {
            Timber.tag(TAG).w("Stream error in $addonId: $errorMsg")
            return null
        }

        val encPrim = runCatching { obj["encrypted"]?.jsonPrimitive }.getOrNull()
        val isEncrypted = encPrim?.booleanOrNull == true || encPrim?.intOrNull == 1 ||
            encPrim?.content?.lowercase()?.let { it != "false" && it != "none" && it != "0" } == true
        if (isEncrypted) {
            Timber.tag(TAG).w("Encrypted DRM stream skipped in $addonId")
            return null
        }
        if (url.isNullOrBlank()) return null

        var sampleRate = obj["sampleRate"]?.jsonPrimitive?.longOrNull?.toInt()
            ?: obj["sampleRateHz"]?.jsonPrimitive?.longOrNull?.toInt()
        if (sampleRate != null && sampleRate < 1000) sampleRate *= 1000

        val bitDepth = obj["bitDepth"]?.jsonPrimitive?.longOrNull?.toInt()
            ?: obj["bitsPerSample"]?.jsonPrimitive?.longOrNull?.toInt()

        var bitrate = obj["bitrate"]?.jsonPrimitive?.longOrNull?.toInt()
            ?: obj["bitrateKbps"]?.jsonPrimitive?.longOrNull?.toInt()
        if (bitrate != null && bitrate > 3000) bitrate /= 1000

        val codec = obj["codec"]?.jsonPrimitive?.content
            ?: obj["fileCodec"]?.jsonPrimitive?.content
            ?: obj["container"]?.jsonPrimitive?.content
            ?: obj["containerFormat"]?.jsonPrimitive?.content

        val fallbackText = listOfNotNull(
            obj["quality"]?.jsonPrimitive?.content,
            obj["streamQuality"]?.jsonPrimitive?.content,
            obj["audioQuality"]?.jsonPrimitive?.content,
            obj["format"]?.jsonPrimitive?.content,
        ).joinToString(" ")

        val headersMap =
            (obj["headers"] as? JsonObject)
                ?.mapNotNull { (k, v) ->
                    runCatching { v.jsonPrimitive.content }.getOrNull()?.takeIf { it.isNotBlank() }?.let { k to it }
                }?.toMap()
                .orEmpty()

        val transport = detectTransport(obj, url)

        return AddonStream(
            url = url,
            codec = codec,
            sampleRateHz = (sampleRate ?: extractKhz(fallbackText))?.takeIf { it in 8_000..768_000 },
            bitsPerSample = (bitDepth ?: extractBitDepth(fallbackText))?.takeIf { it in 8..32 },
            bitrateKbps = (bitrate ?: extractKbps(fallbackText))?.takeIf { it > 0 },
            origin = addonId,
            headers = headersMap,
            transport = transport,
        )
    }

    private fun detectTransport(obj: JsonObject, url: String): String? {
        val kind = listOf("manifest", "mediaType", "format")
            .firstNotNullOfOrNull { key -> obj[key]?.jsonPrimitive?.content }
            ?.trim()?.lowercase().orEmpty()
        val path = url.substringBefore('?').lowercase()
        return when {
            kind in HLS_KINDS || path.endsWith(".m3u8") -> "hls"
            kind in DASH_KINDS || path.endsWith(".mpd") -> "dash"
            else -> null
        }
    }

    /** Executes [request], following up to [MAX_REDIRECTS] guarded redirects. */
    private fun executeText(request: Request, addonId: String, allowEmpty: Boolean = false): String {
        var current = request
        var redirects = 0
        while (true) {
            httpClient.newCall(current).execute().use { resp ->
                when (resp.code) {
                    429 -> {
                        startCooldown(addonId, resp.header("Retry-After"))
                        throw IOException("HTTP 429 from $addonId (rate limited)")
                    }
                    301, 302, 303, 307, 308 -> {
                        val location = resp.header("Location")
                            ?: throw IOException("HTTP ${resp.code} from $addonId without Location")
                        if (++redirects > MAX_REDIRECTS) throw IOException("Too many redirects from $addonId")
                        val next = current.url.resolve(location)
                            ?: throw IOException("Invalid redirect target from $addonId")
                        if (!redirectAllowed(current.url, next)) {
                            throw IOException("Add-on redirect to a local address was refused")
                        }
                        if (validatedMediaUrl(next.toString()) == null && !isLoopbackHost(next.host)) {
                            // Public redirect targets still must be HTTPS (or this device).
                            if (!next.isHttps) throw IOException("Add-on redirect to a non-HTTPS address was refused")
                        }
                        current = Request.Builder().url(next)
                            .header("Accept", "application/json").build()
                    }
                    else -> {
                        if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} from $addonId")
                        val body = resp.body.string()
                        if (!allowEmpty && body.isEmpty()) throw IOException("Empty response body from $addonId")
                        return body
                    }
                }
            }
        }
    }

    private fun checkCooldown(addonId: String) {
        val until = cooldownUntilMs[addonId] ?: return
        if (System.currentTimeMillis() < until) {
            val secs = ((until - System.currentTimeMillis()) + 999) / 1000
            throw IOException("Add-on $addonId is rate limited; retry in ${secs}s")
        }
        cooldownUntilMs.remove(addonId, until)
    }

    private fun startCooldown(addonId: String, retryAfter: String?) {
        val delayMs = parseRetryAfterMs(retryAfter) ?: DEFAULT_COOLDOWN_MS
        cooldownUntilMs[addonId] = System.currentTimeMillis() + delayMs.coerceIn(0L, MAX_COOLDOWN_MS)
    }

    private fun parseRetryAfterMs(value: String?): Long? {
        val trimmed = value?.trim().takeIf { !it.isNullOrEmpty() } ?: return null
        trimmed.toLongOrNull()?.let { return (it * 1000).coerceAtLeast(0L) }
        return runCatching {
            val whenMs = ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
            (whenMs - System.currentTimeMillis()).coerceAtLeast(0L)
        }.getOrNull()
    }

    private fun validatedBase(addon: AddonDescriptor): String {
        val base = addon.downloadUrl.ifBlank { addon.repositoryUrl }.trimEnd('/')
        require(validatedMediaUrl(base) != null) {
            "Add-on URL must be HTTPS (plain HTTP only on this device): $base"
        }
        return base
    }

    companion object {
        private const val TAG = "BitChordHttpClient"
        private const val MANIFEST_TTL_MS = 10 * 60 * 1000L
        private const val DEFAULT_COOLDOWN_MS = 60_000L
        private const val MAX_COOLDOWN_MS = 600_000L
        private const val MAX_REDIRECTS = 5

        private val HLS_KINDS = setOf("hls", "m3u8", "application/x-mpegurl", "application/vnd.apple.mpegurl")
        private val DASH_KINDS = setOf("dash", "mpd", "application/dash+xml")
        private val LOOPBACK_V4 = Regex("""127(\.(25[0-5]|2[0-4]\d|1?\d?\d)){3}""")

        internal fun isLoopbackHost(host: String): Boolean =
            host == "localhost" || host == "::1" || LOOPBACK_V4.matches(host)

        internal fun isPublicAddress(address: InetAddress): Boolean =
            !address.isLoopbackAddress && !address.isLinkLocalAddress &&
                !address.isSiteLocalAddress && !address.isMulticastAddress && !address.isAnyLocalAddress

        /** A public add-on must not be able to turn the app toward this device. */
        internal fun redirectAllowed(first: HttpUrl, next: HttpUrl): Boolean =
            !isLoopbackHost(next.host) || isLoopbackHost(first.host)

        /**
         * Safe add-on/media URL: HTTPS anywhere, or HTTP only to this device;
         * never with embedded credentials or a fragment.
         */
        internal fun validatedMediaUrl(raw: String): HttpUrl? {
            val url = raw.trim().toHttpUrlOrNull() ?: return null
            if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.fragment != null) return null
            return url.takeIf { it.isHttps || (url.scheme == "http" && isLoopbackHost(url.host)) }
        }

        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }

    private fun extractKhz(text: String): Int? {
        val match = Regex("""(\d+(?:\.\d+)?)\s*kHz""", RegexOption.IGNORE_CASE).find(text) ?: return null
        return (match.groupValues[1].toDoubleOrNull()?.let { it * 1000 })?.toInt()
    }

    private fun extractBitDepth(text: String): Int? =
        Regex("""(\d+)\s*bit""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toIntOrNull()

    private fun extractKbps(text: String): Int? =
        Regex("""(\d+)\s*kbps""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toIntOrNull()
}
