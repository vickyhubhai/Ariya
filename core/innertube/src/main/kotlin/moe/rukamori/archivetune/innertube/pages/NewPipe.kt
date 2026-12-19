/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.innertube.pages

import moe.rukamori.archivetune.innertube.PlaybackAuthState
import moe.rukamori.archivetune.innertube.YouTube
import io.ktor.http.URLBuilder
import io.ktor.http.parseQueryString
import kotlinx.coroutines.CancellationException
import moe.rukamori.archivetune.innertube.models.YouTubeClient
import moe.rukamori.archivetune.innertube.models.response.PlayerResponse
import moe.rukamori.archivetune.cipher.CipherBridge
import moe.rukamori.archivetune.cipher.CipherEngineType
import moe.rukamori.archivetune.cipher.CipherTrace
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ParsingException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit

private const val NEWPIPE_NEXT_ENDPOINT = "/youtubei/v1/next"
private const val NEWPIPE_EMPTY_NEXT_RESPONSE =
    """{"responseContext":{},"contents":{},"currentVideoEndpoint":{},"trackingParams":""}"""
private const val NEWPIPE_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

internal class NewPipeDownloaderImpl(
    proxy: Proxy?,
    clientOverride: OkHttpClient? = null,
) : Downloader() {
    private val client =
        clientOverride
            ?: OkHttpClient
                .Builder()
                .proxy(proxy ?: Proxy.NO_PROXY)
                .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
                .pingInterval(5, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .callTimeout(25, TimeUnit.SECONDS)
                .build()

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val url = request.url()
        // NewPipe's fetchPage() calls /youtubei/v1/next solely for related recommendations that
        // Ariya never reads, adding seconds (or multi-second stalls) to fallback extraction.
        if (NEWPIPE_NEXT_ENDPOINT in url) {
            return Response(200, "OK", emptyMap(), NEWPIPE_EMPTY_NEXT_RESPONSE, url)
        }
        val httpMethod = request.httpMethod()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder =
            okhttp3.Request
                .Builder()
                .method(httpMethod, dataToSend?.toRequestBody())
                .url(url)

        var hasUserAgent = false
        headers.forEach { (headerName, headerValueList) ->
            if (headerName.equals("User-Agent", ignoreCase = true) && headerValueList.isNotEmpty()) {
                hasUserAgent = true
            }

            if (headerValueList.size > 1) {
                requestBuilder.removeHeader(headerName)
                headerValueList.forEach { headerValue ->
                    requestBuilder.addHeader(headerName, headerValue)
                }
            } else if (headerValueList.size == 1) {
                requestBuilder.header(headerName, headerValueList[0])
            }
        }

        if (!hasUserAgent) {
            requestBuilder.header("User-Agent", NEWPIPE_CHROME_UA)
        }

        val response = client.newCall(requestBuilder.build()).execute()

        if (response.code == 429) {
            response.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }

        val responseBodyToReturn = response.body.string()
        val latestUrl = response.request.url.toString()
        return Response(response.code, response.message, response.headers.toMultimap(), responseBodyToReturn, latestUrl)
    }
}

object NewPipeUtils {
    init {
        NewPipe.init(NewPipeDownloaderImpl(YouTube.streamProxy))
    }

    suspend fun getSignatureTimestamp(videoId: String): Result<Int> {
        val moriResult = CipherBridge.signatureTimestamp(videoId)

        moriResult.getOrNull()?.let {
            return Result.success(it)
        }

        CipherTrace.log("NEWPIPE_FALLBACK", "operation=ST")
        return try {
            Result.success(
                withJavaScriptPlayerCacheRecovery {
                    YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId)
                },
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Result.failure(error)
        } catch (linkage: LinkageError) {
            Result.failure(linkage)
        }
    }

    suspend fun getStreamUrl(
        format: PlayerResponse.StreamingData.Format,
        videoId: String,
        client: YouTubeClient? = null,
        authState: PlaybackAuthState = YouTube.currentPlaybackAuthState(),
    ): Result<String> {
        try {
            val directUrl = format.url
            if (directUrl != null) {
                val nParam = directUrl.toHttpUrlOrNull()?.queryParameter("n")
                val hasN = !nParam.isNullOrBlank()
                val transform = if (hasN) "N" else "NONE"
                CipherTrace.log("STREAM_PATH", "path=DIRECT_URL transform=$transform")

                val resolvedDirectUrl =
                    if (hasN) {
                        val nResult = CipherBridge.transformN(videoId, directUrl)
                        val nResolved = nResult.getOrNull()
                        if (nResolved != null) {
                            nResolved
                        } else {
                            val exception = nResult.exceptionOrNull()
                            System.err.println("NewPipeUtils: MoriCipherRuntime.transformNParameter failed for $videoId: ${exception?.message}")
                            exception?.printStackTrace()
                            CipherTrace.log("NEWPIPE_FALLBACK", "operation=N_TRANSFORM")
                            getUrlWithThrottlingParameterDeobfuscated(videoId, directUrl)
                        }
                    } else {
                        directUrl
                    }

                return Result.success(
                    YouTube.appendGvsPoToken(
                        url = resolvedDirectUrl,
                        client = client,
                        authState = authState,
                    ),
                )
            }

            val cipherString =
                format.signatureCipher ?: format.cipher
                    ?: return Result.failure(ParsingException("Could not find format url"))

            CipherTrace.log("STREAM_PATH", "path=SIGNATURE_CIPHER")

            val mResult = CipherBridge.resolveStreamUrl(videoId, cipherString)
            val resolved = mResult.getOrNull()
            if (resolved != null) {
                return Result.success(
                    YouTube.appendGvsPoToken(
                        url = resolved,
                        client = client,
                        authState = authState,
                    ),
                )
            } else {
                val exception = mResult.exceptionOrNull()
                System.err.println("NewPipeUtils: MoriCipherRuntime.resolveStreamUrl failed for $videoId: ${exception?.message}")
                exception?.printStackTrace()
            }

            CipherTrace.log("NEWPIPE_FALLBACK", "operation=SIGNATURE")
            val params = parseQueryString(cipherString)
            val obfuscatedSignature = params["s"] ?: throw ParsingException("Could not parse cipher signature")
            val signatureParam = params["sp"]?.takeIf { it.isNotBlank() } ?: "signature"
            val urlString = params["url"] ?: throw ParsingException("Could not parse cipher url")

            val urlBuilder = URLBuilder(urlString)

            val deobfuscatedSig =
                withJavaScriptPlayerCacheRecovery {
                    YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, obfuscatedSignature)
                }

            urlBuilder.parameters[signatureParam] = deobfuscatedSig

            val resolvedUrl = getUrlWithThrottlingParameterDeobfuscated(videoId, urlBuilder.buildString())

            return Result.success(
                YouTube.appendGvsPoToken(
                    url = resolvedUrl,
                    client = client,
                    authState = authState,
                ),
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            return Result.failure(error)
        } catch (linkage: LinkageError) {
            return Result.failure(linkage)
        }
    }

    private fun getUrlWithThrottlingParameterDeobfuscated(
        videoId: String,
        url: String,
    ): String =
        withJavaScriptPlayerCacheRecovery {
            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, url)
        }

    private inline fun <T> withJavaScriptPlayerCacheRecovery(block: () -> T): T =
        try {
            block()
        } catch (parsingFailure: ParsingException) {
            throw parsingFailure
        } catch (error: Exception) {
            runCatching { YoutubeJavaScriptPlayerManager.clearAllCaches() }
            throw error
        }
}
