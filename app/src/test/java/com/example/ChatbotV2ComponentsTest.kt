package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontWeight
import com.example.audio.ChatbotAudioDspProcessor
import com.example.audio.NeuralAudioCache
import com.example.audio.ProcessedPcmAudio
import com.example.audio.SpeechChunkPlanner
import com.example.data.ai.AiChatbotRequest
import com.example.data.ai.ChatbotMessage
import com.example.data.ai.ChatbotRole
import com.example.data.ai.ChatbotSpeechSanitizer
import com.example.data.ai.FirebaseAiChatbotService
import com.example.ui.components.ChatbotContrastUtils
import com.example.ui.components.ChatbotMarkdownFormatter
import com.example.ui.components.ChatbotRefPalette
import com.example.ui.components.inferChatbotSpeechLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class ChatbotV2ComponentsTest {

    @Test
    fun `speech sanitizer removes asterisks markdown syntax and adds natural list pauses`() {
        val raw = """
            **Oi** **Como posso ajudar você?**
            
            # Dicas rápidas
            - Use `break a leg` para desejar sorte
            - Leia o [guia oficial](https://example.com/guide)
        """.trimIndent()

        val spoken = ChatbotSpeechSanitizer.prepareForSpeech(raw)

        assertFalse("Spoken text must never contain markdown asterisks", spoken.contains("*"))
        assertFalse("Spoken text must never contain heading hashes", spoken.contains("#"))
        assertFalse("Spoken text must never contain backticks", spoken.contains("`"))
        assertFalse("Spoken text must strip raw URLs", spoken.contains("https://"))
        assertTrue(spoken.contains("Oi Como posso ajudar você?"))
        assertTrue(spoken.contains("Use break a leg para desejar sorte."))
        assertTrue(spoken.contains("Leia o guia oficial."))
    }

    @Test
    fun `speech sanitizer skips fenced code blocks and strips inline HTML tags`() {
        val raw = """
            Olá!<br>Veja o exemplo abaixo:
            ```kotlin
            val secretCode = 12345
            println("never read this aloud")
            ```
            Agora pratique em <b>voz alta</b>.
        """.trimIndent()

        val spoken = ChatbotSpeechSanitizer.prepareForSpeech(raw)

        assertFalse("Code block internals must not be spoken", spoken.contains("secretCode"))
        assertFalse("Code block internals must not be spoken", spoken.contains("println"))
        assertFalse("HTML tags must be stripped", spoken.contains("<br>"))
        assertFalse("HTML tags must be stripped", spoken.contains("<b>"))
        assertTrue(spoken.contains("Veja o exemplo abaixo:"))
        assertTrue(spoken.contains("Agora pratique em voz alta."))
    }

    @Test
    fun `inferChatbotSpeechLanguage distinguishes Portuguese explanations from English replies`() {
        assertEquals(
            "pt-BR",
            inferChatbotSpeechLanguage("Em inglês, essa expressão significa algo ótimo!", "en-US")
        )
        assertEquals(
            "en-US",
            inferChatbotSpeechLanguage("Hello! You can say break a leg before a show.", "en-US")
        )
        assertEquals(
            "pt-BR",
            inferChatbotSpeechLanguage("Bom dia!", "pt-BR")
        )
    }

    @Test
    fun `chatbot system guide identifies assistant as Ana`() {
        val guide = FirebaseAiChatbotService.buildSystemGuide(
            AiChatbotRequest(
                prompt = "Oi",
                history = emptyList(),
                sourceLanguageCode = "pt-BR",
                sourceLanguageName = "Português",
                targetLanguageCode = "en-US",
                targetLanguageName = "Inglês"
            )
        )
        assertTrue(guide.contains("Ana"))
    }

    @Test
    fun `markdown formatter renders clean rich text without raw double asterisks and preserves safe links`() {
        val raw = """
            ## Cumprimento natural
            **Oi**, tudo ótimo! Em inglês você pode dizer:
            - **How's it going?** (`informal`)
            - Veja mais em [Dicionário](https://example.com/dict) ou [Unsafe](javascript:alert(1))
        """.trimIndent()

        val annotated = ChatbotMarkdownFormatter.parseToAnnotatedString(raw)
        val rendered = annotated.text

        assertFalse("Rendered UI text must not leak ** markers", rendered.contains("**"))
        assertFalse("Rendered UI text must not leak raw ##", rendered.contains("##"))
        assertFalse("Rendered UI text must not leak raw backticks", rendered.contains("`"))
        assertTrue(rendered.contains("Oi, tudo ótimo!"))
        assertTrue(rendered.contains("•  How's it going? (informal)"))

        val hasBoldSpan = annotated.spanStyles.any { it.item.fontWeight == FontWeight.SemiBold }
        assertTrue("Expected bold SpanStyle on formatted spans", hasBoldSpan)

        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals("Only https link should become clickable LinkAnnotation", 1, links.size)
        val urlAnnotation = links.first().item as LinkAnnotation.Url
        assertEquals("https://example.com/dict", urlAnnotation.url)

        val copied = ChatbotMarkdownFormatter.stripMarkdownForClipboard(raw)
        assertFalse(copied.contains("**"))
        assertTrue(copied.contains("Dicionário (https://example.com/dict)"))
    }

    @Test
    fun `audio dsp rejects empty and corrupt odd-byte payloads`() {
        assertNull(ChatbotAudioDspProcessor.processEncodedPayload(ByteArray(0), "audio/pcm"))
        assertNull(ChatbotAudioDspProcessor.processEncodedPayload(byteArrayOf(1, 2, 3), "audio/L16;rate=24000"))

        val truncatedWav = "RIFF".toByteArray() + ByteArray(20)
        assertNull(ChatbotAudioDspProcessor.decodeAudioPayload(truncatedWav, "audio/wav"))
    }

    @Test
    fun `audio dsp parses WAV header removes DC offset normalizes headroom and applies edge fade`() {
        val sampleRate = 24_000
        val totalSamples = 2_400 // 100ms
        val dcShiftedSine = ShortArray(totalSamples) { i ->
            // Clean 220Hz vocal-like fundamental + persistent +6000 DC offset
            val wave = (5000.0 * sin(2.0 * PI * 220.0 * i / sampleRate)).toInt() + 6000
            wave.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val wavBytes = encodeTestWav(dcShiftedSine, sampleRate, channels = 1)

        val processed = ChatbotAudioDspProcessor.processEncodedPayload(wavBytes, "audio/wav")
        assertNotNull(processed)
        val result = processed!!
        assertEquals(sampleRate, result.sampleRateHz)
        assertEquals(1, result.channelCount)
        assertEquals(totalSamples * 2, result.pcm16Bytes.size)

        val outSamples = decodeLittleEndian(result.pcm16Bytes)
        val mean = outSamples.map { it.toDouble() }.average()
        assertTrue("Expected DC offset near zero after processing, was $mean", abs(mean) < 150.0)

        // First and last samples must be strongly attenuated by linear fade-in/out to avoid clicks.
        val midPeak = outSamples.slice(350..2000).maxOf { abs(it.toInt()) }
        assertTrue("Mid signal should normalize strongly (> 15000 peak), was $midPeak", midPeak > 15_000)
        assertTrue("Fade-in start sample should stay tiny, was ${outSamples.first()}", abs(outSamples.first().toInt()) < 1500)
        assertTrue("Fade-out end sample should stay tiny, was ${outSamples.last()}", abs(outSamples.last().toInt()) < 1500)
    }

    @Test
    fun `audio dsp smooths harsh high-ZCR sibilance while preserving clean vocal fundamental`() {
        val sampleRate = 24_000
        // Build 100ms of alternating extreme +/-18000 Nyquist sibilance spikes
        val harshSibilance = ShortArray(2400) { i ->
            if (i % 2 == 0) 18_000 else -18_000
        }
        val cleanVowel = ShortArray(2400) { i ->
            (12_000.0 * sin(2.0 * PI * 180.0 * i / sampleRate)).toInt().toShort()
        }

        val floatSibilance = FloatArray(harshSibilance.size) { harshSibilance[it] / 32768f }
        val beforeSibilanceRms = rms(floatSibilance)
        ChatbotAudioDspProcessor.applyTargetedSibilanceSmoothing(floatSibilance, sampleRate)
        val afterSibilanceRms = rms(floatSibilance)
        assertTrue(
            "Targeted smoothing must attenuate harsh Nyquist sibilance (before=$beforeSibilanceRms, after=$afterSibilanceRms)",
            afterSibilanceRms < beforeSibilanceRms * 0.4f
        )

        val floatVowel = FloatArray(cleanVowel.size) { cleanVowel[it] / 32768f }
        val beforeVowelRms = rms(floatVowel)
        ChatbotAudioDspProcessor.applyTargetedSibilanceSmoothing(floatVowel, sampleRate)
        val afterVowelRms = rms(floatVowel)
        assertTrue(
            "Clean 180Hz vowel must not be damped (before=$beforeVowelRms, after=$afterVowelRms)",
            afterVowelRms > beforeVowelRms * 0.98f
        )
    }

    @Test
    fun `selectContextWindowForModel keeps complete dependent pairs within char budget`() {
        val fullHistory = listOf(
            ChatbotMessage("u1", ChatbotRole.USER, "Pergunta antiga sobre café"),
            ChatbotMessage("a1", ChatbotRole.ASSISTANT, "Resposta antiga sobre café"),
            ChatbotMessage("u2", ChatbotRole.USER, "Pergunta recente sobre gírias"),
            ChatbotMessage("a2", ChatbotRole.ASSISTANT, "Resposta recente sobre gírias"),
            ChatbotMessage("u3", ChatbotRole.USER, "Última dúvida"),
            ChatbotMessage("a3", ChatbotRole.ASSISTANT, "Última resposta")
        )

        // Budget allows ~2 latest pairs (4 turns), dropping oldest pair cleanly as a unit
        val selected = FirebaseAiChatbotService.selectContextWindowForModel(
            messages = fullHistory,
            maxTurns = 4,
            maxTotalChars = 500
        )

        assertEquals(4, selected.size)
        assertEquals(listOf("u2", "a2", "u3", "a3"), selected.map { it.id })
        // Visual fullHistory itself remains intact (6 items)
        assertEquals(6, fullHistory.size)
    }

    @Test
    fun `deep slate and electric blue palette meets WCAG AA contrast thresholds`() {
        assertEquals(Color(0xFF090B10), ChatbotRefPalette.CanvasBg)
        assertEquals(Color(0xFF121722), ChatbotRefPalette.PanelSurface)
        assertEquals(Color(0xFF1A2230), ChatbotRefPalette.ComposerSurface)
        assertEquals(Color(0xFF2563EB), ChatbotRefPalette.VibrantBlue)
        assertEquals(Color(0xFF60A5FA), ChatbotRefPalette.ElectricBlueText)
        assertEquals(Color(0xFFF4F6FA), ChatbotRefPalette.TextPrimary)
        assertEquals(Color(0xFFA7B0C0), ChatbotRefPalette.TextSecondary)
        assertEquals(Color(0xFF303B4D), ChatbotRefPalette.SubtleBorder)
        assertEquals(Color(0xFFFF4D57), ChatbotRefPalette.DestructiveRed)

        val textSurfaces = listOf(
            ChatbotRefPalette.CanvasBg,
            ChatbotRefPalette.PanelSurface,
            ChatbotRefPalette.ComposerSurface
        )
        textSurfaces.forEach { bg ->
            assertTrue(
                "Primary text contrast on $bg must be >= 4.5",
                ChatbotContrastUtils.contrastRatio(ChatbotRefPalette.TextPrimary, bg) >= 4.5
            )
            assertTrue(
                "Secondary text contrast on $bg must be >= 4.5",
                ChatbotContrastUtils.contrastRatio(ChatbotRefPalette.TextSecondary, bg) >= 4.5
            )
            assertTrue(
                "Readable secondary blue contrast on $bg must be >= 4.5",
                ChatbotContrastUtils.contrastRatio(ChatbotRefPalette.ElectricBlueText, bg) >= 4.5
            )
            assertTrue(
                "Focus ring contrast on $bg must be >= 3.0",
                ChatbotContrastUtils.contrastRatio(ChatbotRefPalette.FocusRingBlue, bg) >= 3.0
            )
        }

        assertTrue(
            "White text on ElectricBlueButton (#2563EB) must be >= 4.5",
            ChatbotContrastUtils.contrastRatio(Color.White, ChatbotRefPalette.ElectricBlueButton) >= 4.5
        )
        assertTrue(
            "White icon on VibrantBlue (#2563EB) must be >= 3.0",
            ChatbotContrastUtils.contrastRatio(Color.White, ChatbotRefPalette.VibrantBlue) >= 3.0
        )
        assertTrue(
            "Disabled icon contrast on CircleButtonSurface must be >= 3.0",
            ChatbotContrastUtils.contrastRatio(
                ChatbotRefPalette.IconDisabled,
                ChatbotRefPalette.CircleButtonSurface
            ) >= 3.0
        )
        assertTrue(
            "DestructiveRed on CanvasBg must be >= 4.5",
            ChatbotContrastUtils.contrastRatio(ChatbotRefPalette.DestructiveRed, ChatbotRefPalette.CanvasBg) >= 4.5
        )
        assertTrue(
            "DestructiveRed on PanelSurface must be >= 4.5",
            ChatbotContrastUtils.contrastRatio(ChatbotRefPalette.DestructiveRed, ChatbotRefPalette.PanelSurface) >= 4.5
        )
        assertTrue(
            "DestructiveRed on ErrorSurface must be >= 4.5",
            ChatbotContrastUtils.contrastRatio(ChatbotRefPalette.DestructiveRed, ChatbotRefPalette.ErrorSurface) >= 4.5
        )
    }

    @Test
    fun `speech chunk planner keeps short texts intact and splits long multi-sentence texts cleanly`() {
        val shortText = "Em inglês, 'break a leg' significa desejar boa sorte antes de uma apresentação."
        assertEquals(listOf(shortText), SpeechChunkPlanner.planChunks(shortText))

        val longReply = "Oi! Essa expressão é muito comum no teatro e no cinema em inglês. " +
            "Antigamente, desejar boa sorte diretamente era visto como azar nos bastidores, então os atores criaram o oposto. " +
            "Hoje você pode usar em reuniões importantes ou entrevistas também."
        val chunks = SpeechChunkPlanner.planChunks(longReply)
        assertTrue("Expected at least 2 chunks for long reply, got ${chunks.size}", chunks.size >= 2)
        assertTrue(
            "Opening chunk must be concise (<= ${SpeechChunkPlanner.MAX_OPENING_CHUNK_CHARS} chars), was ${chunks.first().length}",
            chunks.first().length <= SpeechChunkPlanner.MAX_OPENING_CHUNK_CHARS
        )
        assertEquals(longReply, chunks.joinToString(" "))
    }

    @Test
    fun `neural audio cache normalizes keys, evicts LRU entries under byte budget, and combines PCM chunks`() {
        val cache = NeuralAudioCache(maxSizeBytes = 2048)
        val audio1 = ProcessedPcmAudio(ByteArray(600) { 1 }, 24_000, 1, 12)
        val audio2 = ProcessedPcmAudio(ByteArray(600) { 2 }, 24_000, 1, 12)
        val audio3 = ProcessedPcmAudio(ByteArray(600) { 3 }, 24_000, 1, 12)
        val audio4 = ProcessedPcmAudio(ByteArray(600) { 4 }, 24_000, 1, 12)

        cache.put("Aoede", "  Bom   dia!  ", audio1)
        assertNotNull(cache.get("aoede", "Bom dia!"))

        cache.put("Aoede", "segunda frase", audio2)
        cache.put("Aoede", "terceira frase", audio3)
        // Touch first entry so it stays hot while second becomes LRU
        assertNotNull(cache.get("Aoede", "Bom dia!"))
        cache.put("Aoede", "quarta frase", audio4)

        assertNotNull("Hot first entry should still be cached", cache.get("Aoede", "Bom dia!"))
        assertNull("Least-recently-used second entry should be evicted", cache.get("Aoede", "segunda frase"))

        val combined = NeuralAudioCache.combinePcmChunks(listOf(audio1, audio2))
        assertNotNull(combined)
        assertEquals(1200, combined!!.pcm16Bytes.size)
        assertEquals(24L, combined.durationMs)
    }

    private fun rms(audio: FloatArray): Double {
        val sumSq = audio.sumOf { (it * it).toDouble() }
        return kotlin.math.sqrt(sumSq / audio.size.coerceAtLeast(1))
    }

    private fun decodeLittleEndian(bytes: ByteArray): ShortArray {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return ShortArray(bytes.size / 2) { buf.short }
    }

    private fun encodeTestWav(samples: ShortArray, sampleRate: Int, channels: Int): ByteArray {
        val dataSize = samples.size * 2
        val byteRate = sampleRate * channels * 2
        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * 2).toShort())
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        out.write(header.array())
        val pcmBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { pcmBuf.putShort(it) }
        out.write(pcmBuf.array())
        return out.toByteArray()
    }
}
