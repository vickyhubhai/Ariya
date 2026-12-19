package moe.rukamori.archivetune.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import io.mockk.mockk
import moe.rukamori.archivetune.playback.engine.PatientHttpDataSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class PatientHttpDataSourceTest {
    private val testUri: Uri = mockk(relaxed = true)

    private class ScriptedHttpDataSource(
        private val actions: ArrayDeque<Result<Long>>,
    ) : DataSource {
        var closedCount = 0

        override fun addTransferListener(transferListener: TransferListener) = Unit

        override fun open(dataSpec: DataSpec): Long {
            val next = actions.removeFirstOrNull() ?: return 0L
            return next.getOrThrow()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = C.RESULT_END_OF_INPUT

        override fun getUri(): Uri? = null

        override fun close() {
            closedCount++
        }
    }

    private fun httpException(code: Int, retryAfterSeconds: String? = null): HttpDataSource.InvalidResponseCodeException {
        val headers = if (retryAfterSeconds != null) mapOf("Retry-After" to listOf(retryAfterSeconds)) else emptyMap()
        val spec = DataSpec(testUri)
        return HttpDataSource.InvalidResponseCodeException(code, null, IOException("HTTP $code"), headers, spec, ByteArray(0))
    }

    @Test
    fun `retries HTTP 429 using Retry-After seconds header and succeeds`() {
        val sleeps = mutableListOf<Long>()
        val script = ScriptedHttpDataSource(
            ArrayDeque(
                listOf(
                    Result.failure(httpException(429, retryAfterSeconds = "2")),
                    Result.success(4096L),
                ),
            ),
        )
        val ds = PatientHttpDataSource(script, sleepFn = { sleeps += it })
        val length = ds.open(DataSpec(testUri))
        assertEquals(4096L, length)
        assertEquals(listOf(2_000L), sleeps)
        assertEquals(1, script.closedCount)
    }

    @Test
    fun `uses exponential backoff without header and stops after max retries`() {
        val sleeps = mutableListOf<Long>()
        val script = ScriptedHttpDataSource(
            ArrayDeque(
                listOf(
                    Result.failure(httpException(429)),
                    Result.failure(httpException(429)),
                    Result.failure(httpException(429)),
                ),
            ),
        )
        val ds = PatientHttpDataSource(script, sleepFn = { sleeps += it })
        assertThrows(HttpDataSource.InvalidResponseCodeException::class.java) {
            ds.open(DataSpec(testUri))
        }
        assertEquals(listOf(1_500L, 3_000L), sleeps)
    }

    @Test
    fun `does not retry Retry-After above cap or non-429 status`() {
        val sleeps = mutableListOf<Long>()
        val excessive = ScriptedHttpDataSource(ArrayDeque(listOf(Result.failure(httpException(429, "15")))))
        assertThrows(HttpDataSource.InvalidResponseCodeException::class.java) {
            PatientHttpDataSource(excessive, sleepFn = { sleeps += it }).open(DataSpec(testUri))
        }
        assertEquals(emptyList<Long>(), sleeps)

        val forbidden = ScriptedHttpDataSource(ArrayDeque(listOf(Result.failure(httpException(403)))))
        assertThrows(HttpDataSource.InvalidResponseCodeException::class.java) {
            PatientHttpDataSource(forbidden, sleepFn = { sleeps += it }).open(DataSpec(testUri))
        }
        assertEquals(emptyList<Long>(), sleeps)
    }
}
