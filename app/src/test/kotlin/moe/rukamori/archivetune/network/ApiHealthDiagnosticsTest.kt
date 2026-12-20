package moe.rukamori.archivetune.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiHealthDiagnosticsTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client =
            OkHttpClient
                .Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .callTimeout(4, TimeUnit.SECONDS)
                .build()
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun endpoint(
        url: String,
        method: String = "GET",
        accepted: Set<Int> = setOf(200, 204),
    ) = ApiServiceEndpoint(
        id = "test",
        name = "Test Service",
        category = ApiEndpointCategory.STREAMING,
        url = url,
        method = method,
        acceptedStatuses = accepted,
    )

    @Test
    fun defaultEndpointsAreUniqueAndHttps() {
        val endpoints = ApiHealthDiagnostics.defaultEndpoints
        assertTrue(endpoints.isNotEmpty())
        assertEquals(endpoints.size, endpoints.map { it.id }.toSet().size)
        endpoints.forEach { endpoint ->
            assertTrue(endpoint.url.startsWith("https://"))
            assertTrue(endpoint.name.isNotBlank())
            assertTrue(endpoint.acceptedStatuses.isNotEmpty())
        }
    }

    @Test
    fun runDiagnosticsPreservesOrderAndCountsReachable() =
        runTest {
            val endpoints =
                listOf(
                    endpoint("https://a.example/"),
                    endpoint("https://b.example/"),
                    endpoint("https://c.example/"),
                )
            val snapshot =
                ApiHealthDiagnostics.runDiagnostics(
                    endpoints = endpoints,
                    dispatcher = Dispatchers.Unconfined,
                    probeFn = { ep ->
                        ApiServiceHealthResult(
                            endpoint = ep,
                            state = if (ep.id == "test" && ep.url.contains("b.")) ApiHealthState.DEGRADED else ApiHealthState.REACHABLE,
                            httpCode = 200,
                            latencyMs = 12L,
                        )
                    },
                )
            assertEquals(3, snapshot.totalCount)
            assertEquals(2, snapshot.reachableCount)
            assertEquals(listOf("https://a.example/", "https://b.example/", "https://c.example/"), snapshot.results.map { it.endpoint.url })
            assertEquals(ApiHealthState.DEGRADED, snapshot.results[1].state)
            assertTrue(snapshot.checkedAtMs > 0L)
        }

    @Test
    fun runDiagnosticsTurnsThrownErrorIntoSanitizedUnreachableResult() =
        runTest {
            val target = endpoint("https://secret.example/api?token=abc")
            val snapshot =
                ApiHealthDiagnostics.runDiagnostics(
                    endpoints = listOf(target),
                    dispatcher = Dispatchers.Unconfined,
                    probeFn = {
                        throw IOException("failed calling https://secret.example/api?token=abc because timeout")
                    },
                )
            val result = snapshot.results.single()
            assertEquals(ApiHealthState.UNREACHABLE, result.state)
            assertEquals("failed calling <url> because timeout", result.detail)
            assertEquals(0, snapshot.reachableCount)
        }

    @Test(expected = CancellationException::class)
    fun runDiagnosticsRethrowsCancellation() =
        runTest {
            ApiHealthDiagnostics.runDiagnostics(
                endpoints = listOf(endpoint("https://a.example/")),
                dispatcher = Dispatchers.Unconfined,
                probeFn = { throw CancellationException("cancelled") },
            )
        }

    @Test
    fun sanitizeFailureDetailRedactsUrlsTruncatesAndFallsBackToClassName() {
        val redacted = ApiHealthDiagnostics.sanitizeFailureDetail(IOException("connect to http://example.com/path failed"))
        assertEquals("connect to <url> failed", redacted)

        val long = ApiHealthDiagnostics.sanitizeFailureDetail(IOException("x".repeat(200)))
        assertEquals(100, long.length)

        assertEquals("IOException", ApiHealthDiagnostics.sanitizeFailureDetail(IOException()))
        assertEquals("IllegalStateException", ApiHealthDiagnostics.sanitizeFailureDetail(IllegalStateException("   ")))
    }

    @Test
    fun probeEndpointMarksAcceptedStatusReachableAndSendsHead() {
        server.enqueue(MockResponse().setResponseCode(204))
        val result =
            ApiHealthDiagnostics.probeEndpoint(
                client = client,
                endpoint = endpoint(server.url("/health").toString(), method = "HEAD", accepted = setOf(204)),
            )
        assertEquals(ApiHealthState.REACHABLE, result.state)
        assertEquals(204, result.httpCode)
        assertNull(result.detail)
        assertTrue(result.latencyMs >= 0L)
        val recorded = server.takeRequest()
        assertEquals("HEAD", recorded.method)
        assertEquals("Ariya/2.0.0 (Android)", recorded.getHeader("User-Agent"))
    }

    @Test
    fun probeEndpointMarksUnacceptedStatusDegraded() {
        server.enqueue(MockResponse().setResponseCode(500))
        val result =
            ApiHealthDiagnostics.probeEndpoint(
                client = client,
                endpoint = endpoint(server.url("/health").toString(), accepted = setOf(200)),
            )
        assertEquals(ApiHealthState.DEGRADED, result.state)
        assertEquals(500, result.httpCode)
    }

    @Test
    fun probeEndpointMarksIoFailureUnreachable() {
        val baseUrl = server.url("/").toString()
        val deadEndpoint = endpoint(baseUrl, accepted = setOf(200))
        server.shutdown()
        val result = ApiHealthDiagnostics.probeEndpoint(client = client, endpoint = deadEndpoint)
        assertEquals(ApiHealthState.UNREACHABLE, result.state)
        assertNull(result.httpCode)
        assertTrue(result.detail?.isNotBlank() == true)
        assertTrue(result.detail?.contains("http://") != true && result.detail?.contains("https://") != true)
    }
}
