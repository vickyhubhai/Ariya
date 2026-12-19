/*
 * Ariya (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.autoeq

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.audiodsp.ParametricEQ
import moe.rukamori.archivetune.audiodsp.ParametricEQParser
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** How the headphone sits in the ear, which decides which AutoEQ target it was equalised against. */
enum class AutoEqFormFactor {
    OVER_EAR,
    IN_EAR,
}

/** One headphone result in the AutoEQ database (`results/INDEX.md`). */
data class AutoEqEntry(
    val name: String,
    val source: String,
    val rig: String?,
    /** Percent-encoded path below `results/`, exactly as the index writes it. */
    val encodedPath: String,
) {
    val formFactor: AutoEqFormFactor
        get() {
            val folder = decode(encodedPath.replace("+", "%2B")).lowercase()
            return if ("in-ear" in folder || "earbud" in folder) AutoEqFormFactor.IN_EAR else AutoEqFormFactor.OVER_EAR
        }

    /** The stem of the result's file names: the decoded last path segment. */
    val folderName: String
        get() = decode(encodedPath.substringAfterLast('/').replace("+", "%2B"))

    val subtitle: String
        get() = if (rig.isNullOrBlank()) source else "$source • $rig"

    private companion object {
        // URLDecoder with an explicit charset, because the one-argument form wants API 33 and this
        // also runs on phones that do not have it.
        fun decode(value: String): String = URLDecoder.decode(value, "UTF-8")
    }
}

/**
 * Parsing and search over the AutoEQ index, with no network and no Android in sight.
 *
 * The index is machine-written markdown rather than an API, so the shape it has today is the shape
 * to parse; anything that stops matching simply yields fewer entries instead of a wrong guess.
 */
object AutoEqIndexParser {
    private val LINE = Regex("""^- \[(.+)]\(\./(.+)\) by (.+?)(?: on (.+))?\s*$""")

    fun parse(markdown: String): List<AutoEqEntry> =
        markdown.lineSequence().mapNotNull { line ->
            val match = LINE.find(line.trim()) ?: return@mapNotNull null
            AutoEqEntry(
                name = match.groupValues[1].trim(),
                encodedPath = match.groupValues[2].trim(),
                source = match.groupValues[3].trim(),
                rig = match.groupValues[4].trim().ifBlank { null },
            )
        }.toList()

    /** Every word of the query has to appear in the name, the lab or the rig; the best name prefix wins. */
    fun search(
        entries: List<AutoEqEntry>,
        query: String,
        limit: Int = 200,
    ): List<AutoEqEntry> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return entries.asSequence()
            .filter { entry ->
                val haystack = "${entry.name} ${entry.source} ${entry.rig.orEmpty()}".lowercase()
                words.all { it in haystack }
            }
            .sortedWith(
                compareBy<AutoEqEntry> { !it.name.lowercase().startsWith(words.first()) }
                    .thenBy { it.name.length }
                    .thenBy { it.name.lowercase() },
            )
            .take(limit)
            .toList()
    }

    /** A file name as the repository wants it: spaces as `%20`, not as pluses. */
    fun encodeSegment(segment: String): String = URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    /**
     * The lab's raw response and target curve from its result CSV, or null when the file does not
     * hold both columns. A missing `target` column is not fatal: plenty of older results only
     * publish `raw`, and the raw curve is still worth drawing.
     */
    fun parseMeasurementCsv(csv: String): AutoEqMeasurement? {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.size < 3) return null
        val header = lines.first().split(',').map { it.trim().lowercase() }
        val frequencyIndex = header.indexOf("frequency")
        val rawIndex = header.indexOf("raw")
        val targetIndex = header.indexOf("target")
        if (frequencyIndex < 0 || rawIndex < 0) return null

        val frequencies = ArrayList<Double>(lines.size)
        val raw = ArrayList<Double>(lines.size)
        val target = ArrayList<Double>(lines.size)
        for (line in lines.drop(1)) {
            val columns = line.split(',')
            val frequency = columns.getOrNull(frequencyIndex)?.toDoubleOrNull() ?: continue
            val rawValue = columns.getOrNull(rawIndex)?.toDoubleOrNull() ?: continue
            frequencies += frequency
            raw += rawValue
            target += if (targetIndex >= 0) columns.getOrNull(targetIndex)?.toDoubleOrNull() ?: Double.NaN else Double.NaN
        }
        if (frequencies.size < 3) return null
        return AutoEqMeasurement(frequencies.toDoubleArray(), raw.toDoubleArray(), target.toDoubleArray())
    }
}

/** A lab's raw measurement and the target it was equalised against, for the detail chart. */
data class AutoEqMeasurement(
    val frequencies: DoubleArray,
    val raw: DoubleArray,
    val target: DoubleArray,
)

/** A profile that has been read, parsed and judged before anybody puts it in the audio path. */
data class AutoEqProfile(
    val entry: AutoEqEntry,
    val eq: ParametricEQ,
    /** Reasons the profile should not be trusted as-is, in the words [ParametricEQParser] used. */
    val problems: List<String>,
    /** The lab's own text, kept so the profile can be re-applied without another download. */
    val sourceText: String,
) {
    val isUsable: Boolean
        get() = problems.isEmpty()

    /** True when installing this would leave the samples untouched: no preamp, no live band. */
    val isFlat: Boolean
        get() = eq.preamp == 0.0 && eq.bands.none { it.enabled && it.gain != 0.0 }
}

/**
 * Judgement on a lab's filter list, separated from the download so it can be checked on a host.
 *
 * The clipping question is the one a listener cannot see: AutoEQ writes a negative preamp to make
 * room for its own boosts, and a profile whose biggest boost exceeds that room would push the
 * signal past full scale. Nothing here silently fixes that, because a curve quietly altered away
 * from the measurement is no longer the curve the listener chose.
 */
object AutoEqProfiles {
    fun fromText(
        entry: AutoEqEntry,
        text: String,
    ): AutoEqProfile {
        val eq = ParametricEQParser.parseText(text)
        val problems = ParametricEQParser.validate(eq).toMutableList()
        headroomWarning(eq)?.let(problems::add)
        return AutoEqProfile(entry = entry, eq = eq, problems = problems, sourceText = text)
    }

    /**
     * Null when the preamp leaves enough room for every boost that will actually run.
     *
     * [HEADROOM_TOLERANCE_DB] exists because AutoEq's own published preamp is a rounded number: the
     * HD 600 curve asks for 6.5 dB of low shelf behind a -6.3 dB preamp, and calling that a clipping
     * fault would put a warning on half the catalogue while saying nothing a listener could act on.
     */
    fun headroomWarning(eq: ParametricEQ): String? {
        // A muted band is not installed by the DSP, so it cannot clip: only the live bands count.
        val biggestBoost = eq.bands.filter { it.enabled }.maxOfOrNull { it.gain } ?: return null
        if (biggestBoost <= 0.0) return null
        val room = -eq.preamp
        if (biggestBoost <= room + HEADROOM_TOLERANCE_DB) return null
        return "Preamp leaves %.1f dB of room but the profile asks for %.1f dB of boost — the loudest band will clip".format(
            room,
            biggestBoost,
        )
    }

    /** Half a decibel of slack, so a rounded preamp is not reported as a fault. */
    private const val HEADROOM_TOLERANCE_DB = 0.5
}

/**
 * Reads the AutoEQ index and single results from the public jaakkopasanen/AutoEq repository (MIT)
 * and keeps what it read on disk, so a chosen headphone keeps working with no network at all.
 *
 * A refresh that fails while a usable cache exists is not an error the listener sees: the cache is
 * the point of having one. What the listener does see is the reason a list is empty, which is why
 * [IndexOutcome] distinguishes a fresh index, a stale cache and no data whatsoever.
 */
@Singleton
class AutoEqCatalog @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    // Built lazily and held: an HttpClient per request is a thread pool per request, and the
    // repository's own connection keep-alive is what makes browsing a long list bearable.
    private val client: HttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MS
                socketTimeoutMillis = READ_TIMEOUT_MS
                requestTimeoutMillis = REQUEST_TIMEOUT_MS
            }
        }
    }

    private val root: File
        get() = File(context.filesDir, "autoeq").apply { mkdirs() }
    private val indexFile: File
        get() = File(root, "INDEX.md")
    private val profileDir: File
        get() = File(root, "profiles").apply { mkdirs() }

    private val mutex = Mutex()

    @Volatile
    private var cachedEntries: List<AutoEqEntry>? = null

    /** True when an index is on disk, so a failed refresh still leaves something to browse. */
    val hasCachedIndex: Boolean
        get() = indexFile.length() > 0L

    /** The catalogue index: cached when fresh, refetched when stale, forced, or missing. */
    suspend fun entries(forceRefresh: Boolean = false): IndexOutcome =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val hadIndex = indexFile.length() > 0L
                val stale = !hadIndex || System.currentTimeMillis() - indexFile.lastModified() > INDEX_MAX_AGE_MS
                if (!(forceRefresh || stale)) {
                    return@withContext IndexOutcome.Fresh(cachedEntries ?: readIndex())
                }
                runCatching { download("$BASE_URL/INDEX.md") }
                    .onSuccess { body ->
                        // A half-written index would black out the browser for the next two weeks,
                        // so only a body that still looks like the real thing replaces the cache.
                        if (AutoEqIndexParser.parse(body).size > MIN_USABLE_ENTRIES) {
                            indexFile.writeText(body)
                            cachedEntries = null
                        } else {
                            Log.w(TAG, "AutoEQ index download looked truncated, keeping the cached copy")
                        }
                    }
                    .onFailure { error ->
                        if (!hadIndex) return@withContext IndexOutcome.Failure(emptyList(), error)
                        Log.w(TAG, "AutoEQ index refresh failed, keeping the cached copy", error)
                        return@withContext IndexOutcome.StaleCache(cachedEntries ?: readIndex())
                    }
                IndexOutcome.Fresh(cachedEntries ?: readIndex())
            }
        }

    private fun readIndex(): List<AutoEqEntry> =
        runCatching { AutoEqIndexParser.parse(indexFile.readText()) }
            .onFailure { Log.w(TAG, "AutoEQ index cache could not be read", it) }
            .getOrDefault(emptyList())
            .also { cachedEntries = it }

    /** Search over the index, downloading it first when it is not on disk yet. */
    suspend fun search(query: String): List<AutoEqEntry> = AutoEqIndexParser.search(entries().entries, query)

    /** The lab's `ParametricEQ.txt` for [entry], read from disk when it has been fetched before. */
    suspend fun profile(entry: AutoEqEntry): AutoEqProfile =
        withContext(Dispatchers.IO) {
            val cache = File(profileDir, "${key(entry)}.txt")
            val text =
                if (cache.length() > 0L) {
                    cache.readText()
                } else {
                    download(fileUrl(entry, "${entry.folderName} ParametricEQ.txt")).also { cache.writeText(it) }
                }
            AutoEqProfiles.fromText(entry, text)
        }

    /** True when this headphone is already on disk and can be applied without a network. */
    suspend fun isCached(entry: AutoEqEntry): Boolean = withContext(Dispatchers.IO) { File(profileDir, "${key(entry)}.txt").length() > 0L }

    /** The lab's raw measurement CSV, or null when it published none for this headphone. */
    suspend fun measurement(entry: AutoEqEntry): AutoEqMeasurement? =
        withContext(Dispatchers.IO) {
            val cache = File(profileDir, "${key(entry)}.csv")
            val noCsvMarker = File(profileDir, "${key(entry)}.nocsv")
            if (noCsvMarker.exists()) return@withContext null
            val text =
                if (cache.length() > 0L) {
                    cache.readText()
                } else {
                    runCatching { download(fileUrl(entry, "${entry.folderName}.csv")) }
                        .onSuccess { cache.writeText(it) }
                        .getOrElse { error ->
                            if (error is FileNotFoundException) noCsvMarker.writeText("")
                            return@withContext null
                        }
                }
            AutoEqIndexParser.parseMeasurementCsv(text)
        }

    /** An imported profile is written into the same cache, so imports behave like downloads. */
    suspend fun importProfile(
        entry: AutoEqEntry,
        text: String,
    ): AutoEqProfile =
        withContext(Dispatchers.IO) {
            val profile = AutoEqProfiles.fromText(entry, text)
            File(profileDir, "${key(entry)}.txt").writeText(text)
            profile
        }

    /** Drops the index cache so the next browse refetches it. Profiles stay; they are what plays. */
    suspend fun refreshIndex(): IndexOutcome = entries(forceRefresh = true)

    /** Space the cache takes, so a settings row can say what clearing it would cost. */
    suspend fun cacheSizeBytes(): Long =
        withContext(Dispatchers.IO) {
            runCatching { profileDir.walk().filter { it.isFile }.sumOf { it.length() } + indexFile.length() }.getOrDefault(0L)
        }

    /** Removes downloaded profiles; the active selection keeps working from its stored text. */
    suspend fun clearProfileCache() {
        withContext(Dispatchers.IO) {
            runCatching { profileDir.deleteRecursively() }
            profileDir.mkdirs()
        }
    }

    /** A stand-in entry for a profile the listener imported by hand instead of picking from the index. */
    fun importedEntry(
        name: String,
        source: String = IMPORTED_SOURCE,
    ): AutoEqEntry =
        AutoEqEntry(
            name = name.ifBlank { IMPORTED_NAME }.take(120),
            source = source,
            rig = null,
            encodedPath = "imported/${AutoEqIndexParser.encodeSegment(name.ifBlank { IMPORTED_NAME })}",
        )

    private fun fileUrl(
        entry: AutoEqEntry,
        fileName: String,
    ): String = "$BASE_URL/${entry.encodedPath}/${AutoEqIndexParser.encodeSegment(fileName)}"

    private suspend fun download(url: String): String {
        val response = client.get(url)
        if (response.status == HttpStatusCode.NotFound) throw FileNotFoundException("Not found: $url")
        if (!response.status.isSuccess()) throw IOException("HTTP ${response.status.value} for $url")
        return response.bodyAsText().also { if (it.isBlank()) throw IOException("Empty body for $url") }
    }

    private fun key(entry: AutoEqEntry): String =
        MessageDigest.getInstance("SHA-1")
            .digest(entry.encodedPath.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)

    /** What a browse found: the list, plus how much of it came from the network. */
    sealed interface IndexOutcome {
        val entries: List<AutoEqEntry>

        /** Fetched this call, or already fresh on disk. */
        data class Fresh(override val entries: List<AutoEqEntry>) : IndexOutcome

        /** Served from disk because the repository could not be reached or the file is stale. */
        data class StaleCache(override val entries: List<AutoEqEntry>) : IndexOutcome

        /** Nothing to show. [error] is why; [entries] is whatever partial list survived. */
        data class Failure(override val entries: List<AutoEqEntry>, val error: Throwable) : IndexOutcome
    }

    companion object {
        private const val TAG = "AutoEqCatalog"

        /** The public AutoEQ project's own published results, on its default branch. */
        const val BASE_URL = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"

        /** Label for a profile the listener brought in themselves. */
        const val IMPORTED_SOURCE = "Imported"

        private const val IMPORTED_NAME = "Imported profile"

        private const val INDEX_MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000

        /** Below this the index is a truncated or replaced file, not the database. */
        private const val MIN_USABLE_ENTRIES = 100

        private const val CONNECT_TIMEOUT_MS = 15_000L
        private const val READ_TIMEOUT_MS = 30_000L
        private const val REQUEST_TIMEOUT_MS = 45_000L
    }
}
