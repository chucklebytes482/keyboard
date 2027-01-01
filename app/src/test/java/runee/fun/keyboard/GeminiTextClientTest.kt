package runee.`fun`.keyboard

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import runee.`fun`.keyboard.data.AiTextAction
import runee.`fun`.keyboard.data.GeminiHttpResponse
import runee.`fun`.keyboard.data.GeminiHttpTransport
import runee.`fun`.keyboard.data.GeminiResult
import runee.`fun`.keyboard.data.GeminiTextClient
import java.io.IOException
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@LooperMode(LooperMode.Mode.LEGACY)
class GeminiTextClientTest {

    @Test
    fun modelChain_racesTwoDistinctLiteModelsWithoutThinkingConfigAndFallsBackToHelium() {
        assertEquals(
            listOf(
                "gemini-3.1-flash-lite" to null,
                "gemini-3.5-flash-lite" to null,
            ),
            GeminiTextClient.DEFAULT_RACE_MODELS.map { it.modelId to it.thinkingLevel }
        )
        assertEquals(
            listOf("gemini-4-helium" to "MINIMAL"),
            GeminiTextClient.DEFAULT_FALLBACK_MODELS.map { it.modelId to it.thinkingLevel }
        )
        assertEquals(
            "gemini-3.1-flash-lite ∥ gemini-3.5-flash-lite → gemini-4-helium",
            GeminiTextClient.CHAIN_LABEL
        )
    }

    @Test
    fun process_usesSystemInstructionHeaderAuthAndParallelRaceFastWinner() = runBlocking {
        val capturedKeys = Collections.synchronizedList(mutableListOf<String>())
        val capturedBodies = Collections.synchronizedList(mutableListOf<String>())
        val capturedUrls = Collections.synchronizedList(mutableListOf<String>())
        val slowGate = CountDownLatch(1)
        val sampleKey = "AQ.demo-test-placeholder-key-00000000000000"

        val transport = GeminiHttpTransport { url, apiKey, body, _, _ ->
            capturedUrls += url
            capturedKeys += apiKey
            capturedBodies += body
            if (url.contains("gemini-3.5-flash-lite")) {
                slowGate.await(2, TimeUnit.SECONDS)
                GeminiHttpResponse(
                    code = 200,
                    body = """{"candidates":[{"content":{"parts":[{"text":"Slow answer"}]}}]}"""
                )
            } else {
                GeminiHttpResponse(
                    code = 200,
                    body = """
                        {
                          "candidates": [
                            {
                              "content": {
                                "parts": [
                                  {"text": "internal thought", "thought": true},
                                  {"text": "Halo, apa kabar?"}
                                ]
                              }
                            }
                          ]
                        }
                    """.trimIndent()
                )
            }
        }

        val result = GeminiTextClient.process(
            apiKey = "  $sampleKey  ",
            inputText = "halo apa kbr",
            action = AiTextAction.FIX,
            transport = transport
        )
        slowGate.countDown()

        assertTrue(result is GeminiResult.Success)
        val ok = result as GeminiResult.Success
        assertEquals("Halo, apa kabar?", ok.text)
        assertEquals("gemini-3.1-flash-lite", ok.modelId)
        assertTrue(capturedKeys.all { it == sampleKey })
        assertTrue(capturedUrls.any { it.endsWith("/gemini-3.1-flash-lite:generateContent") })
        assertTrue(capturedUrls.all { !it.contains("key=") })
        assertTrue(capturedBodies.all { it.contains("\"systemInstruction\"") && !it.contains("\"thinkingConfig\"") })
    }

    @Test
    fun process_fallsBackToHeliumMinimalWhenBothLiteModelsFail() = runBlocking {
        val attempted = Collections.synchronizedList(mutableListOf<String>())
        val transport = GeminiHttpTransport { url, _, body, _, _ ->
            val model = url.substringAfter("/models/").substringBefore(":generateContent")
            attempted += model
            when (model) {
                "gemini-3.1-flash-lite" -> GeminiHttpResponse(429, """{"error":{"code":429}}""")
                "gemini-3.5-flash-lite" -> throw IOException("timeout")
                "gemini-4-helium" -> {
                    assertTrue(body.contains("\"thinkingLevel\":\"MINIMAL\""))
                    assertTrue(body.contains("\"systemInstruction\""))
                    GeminiHttpResponse(
                        200,
                        """{"candidates":[{"content":{"parts":[{"text":"Fixed text."}]}}]}"""
                    )
                }
                else -> GeminiHttpResponse(500, "")
            }
        }

        val result = GeminiTextClient.process(
            apiKey = "AQ.test-key-123456",
            inputText = "fixd txt",
            action = AiTextAction.FIX,
            transport = transport
        )

        assertTrue(attempted.contains("gemini-3.1-flash-lite"))
        assertTrue(attempted.contains("gemini-3.5-flash-lite"))
        assertEquals("gemini-4-helium", attempted.last())
        assertTrue(result is GeminiResult.Success)
        assertEquals("gemini-4-helium", (result as GeminiResult.Success).modelId)
        assertEquals("Fixed text.", result.text)
    }

    @Test
    fun process_stopsImmediatelyOnInvalidKeyWithoutFallback() = runBlocking {
        val attempted = Collections.synchronizedList(mutableListOf<String>())
        val transport = GeminiHttpTransport { url, _, _, _, _ ->
            attempted += url.substringAfter("/models/").substringBefore(":generateContent")
            GeminiHttpResponse(401, """{"error":{"code":401}}""")
        }

        val result = GeminiTextClient.process(
            apiKey = "bad-key",
            inputText = "hello",
            action = AiTextAction.TRANSLATE,
            transport = transport
        )

        assertFalse(attempted.contains("gemini-4-helium"))
        assertTrue(result is GeminiResult.Failure)
        val fail = result as GeminiResult.Failure
        assertEquals(GeminiResult.ErrorKind.INVALID_KEY, fail.kind)
        assertEquals(401, fail.httpCode)
    }

    @Test
    fun process_rejectsEmptyKeyAndOversizedInputWithoutNetworkCall() = runBlocking {
        var calls = 0
        val transport = GeminiHttpTransport { _, _, _, _, _ ->
            calls++
            GeminiHttpResponse(200, "")
        }

        val emptyRes = GeminiTextClient.process("   ", "hi", AiTextAction.FIX, transport = transport)
        assertEquals(GeminiResult.ErrorKind.EMPTY_KEY, (emptyRes as GeminiResult.Failure).kind)

        val longText = "a".repeat(GeminiTextClient.MAX_INPUT_CHARS + 1)
        val longRes = GeminiTextClient.process("AQ.valid-key", longText, AiTextAction.FORMAL, transport = transport)
        assertEquals(GeminiResult.ErrorKind.TOO_LONG, (longRes as GeminiResult.Failure).kind)
        assertEquals(0, calls)
    }

    @Test
    fun prewarm_throttlesRepeatedCallsWithinCooldownWindow() {
        GeminiTextClient.resetPrewarmCooldownForTest()
        val calls = mutableListOf<String>()
        assertTrue(GeminiTextClient.prewarm("AQ.test-key", nowMs = 1_000L) { url, _ -> calls += url })
        assertFalse(GeminiTextClient.prewarm("AQ.test-key", nowMs = 10_000L) { url, _ -> calls += url })
        assertTrue(GeminiTextClient.prewarm("AQ.test-key", nowMs = 50_000L) { url, _ -> calls += url })
        assertEquals(2, calls.size)
        assertTrue(calls[0].endsWith("/gemini-3.1-flash-lite"))
    }
}
