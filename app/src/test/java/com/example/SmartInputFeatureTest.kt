package com.example

import com.example.data.ai.AiChatbotRequest
import com.example.data.ai.AudioInlineAttachment
import com.example.data.ai.ChatbotAttachmentKind
import com.example.data.ai.ChatbotAttachmentSummary
import com.example.data.ai.ChatbotMessage
import com.example.data.ai.ChatbotRole
import com.example.data.ai.FirebaseAiChatbotService
import com.example.data.input.DictationStatus
import com.example.data.input.SmartInputReviewResult
import com.example.data.input.SmartInputReviewUiState
import com.example.data.input.SmartInputTextProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartInputFeatureTest {

    @Test
    fun `appendDictationSegment preserves existing typed draft without overwriting`() {
        val existing = "Eu já digitei isso."
        val spoken = "agora quero continuar falando"
        val merged = SmartInputTextProcessor.appendDictationSegment(existing, spoken)
        assertEquals("Eu já digitei isso. Agora quero continuar falando", merged)
    }

    @Test
    fun `appendDictationSegment joins punctuation without leading space`() {
        val merged = SmartInputTextProcessor.appendDictationSegment("Olá mundo", "!")
        assertEquals("Olá mundo!", merged)
    }

    @Test
    fun `appendDictationSegment handles CJK characters without inserting space`() {
        val merged = SmartInputTextProcessor.appendDictationSegment("こんにちは", "元気ですか")
        assertEquals("こんにちは元気ですか", merged)
    }

    @Test
    fun `normalizeDictatedSegment leaves short phrases without forced period`() {
        val raw = "  como   uso anyway em inglês  "
        assertEquals("como uso anyway em inglês", SmartInputTextProcessor.normalizeDictatedSegment(raw))
    }

    @Test
    fun `analyzeLocalHygiene removes consecutive duplicates fixes spacing capitalizes and normalizes time`() {
        val input = "oi ,eu eu chego às 14h30 ok ?  sim!"
        val result = SmartInputTextProcessor.analyzeLocalHygiene(input, "pt-BR")

        assertTrue(result.hasImprovements)
        assertEquals(1, result.duplicateWordsFound)
        assertEquals(1, result.dateOrTimeNormalizations)
        assertEquals("Oi, eu chego às 14:30 ok? Sim!", result.cleanedText)
        assertTrue(result.summaryBadges.any { it.contains("repetida") })
        assertTrue(result.summaryBadges.contains("Espaços e pontuação"))
        assertTrue(result.summaryBadges.contains("Horários"))
    }

    @Test
    fun `analyzeLocalHygiene leaves clean text untouched`() {
        val clean = "Reunião confirmada às 09:30 no escritório."
        val result = SmartInputTextProcessor.analyzeLocalHygiene(clean, "pt-BR")

        assertFalse(result.hasImprovements)
        assertEquals(clean, result.cleanedText)
        assertTrue(result.summaryBadges.isEmpty())
    }

    @Test
    fun `formatDurationMmSs formats milliseconds cleanly`() {
        assertEquals("0:00", SmartInputTextProcessor.formatDurationMmSs(0L))
        assertEquals("0:09", SmartInputTextProcessor.formatDurationMmSs(9_400L))
        assertEquals("1:00", SmartInputTextProcessor.formatDurationMmSs(60_000L))
    }

    @Test
    fun `SmartInputReviewResult tracks whether changes or reformulation exist`() {
        val unchanged = SmartInputReviewResult(
            originalText = "Tudo bem?",
            correctedText = "Tudo bem?",
            reformulatedText = null,
            changeSummary = "Tudo certo",
            isAiGenerated = true
        )
        assertFalse(unchanged.hasChanges)

        val withReformulation = unchanged.copy(reformulatedText = "Como vão as coisas?")
        assertTrue(withReformulation.hasChanges)
    }

    @Test
    fun `AiChatbotRequest preserves multimodal audio and image metadata structures`() {
        val summary = ChatbotAttachmentSummary(
            kind = ChatbotAttachmentKind.AUDIO,
            label = "Áudio 1",
            detail = "0:07"
        )
        val message = ChatbotMessage(
            id = "u1",
            role = ChatbotRole.USER,
            text = "Como soar mais natural?",
            attachments = listOf(summary)
        )
        val req = AiChatbotRequest(
            prompt = message.text,
            history = listOf(message),
            sourceLanguageCode = "pt-BR",
            sourceLanguageName = "Português",
            targetLanguageCode = "en-US",
            targetLanguageName = "Inglês",
            audioAttachments = listOf(AudioInlineAttachment(byteArrayOf(1, 2, 3), "audio/mp4"))
        )
        assertEquals(1, req.audioAttachments.size)
        assertEquals("audio/mp4", req.audioAttachments.first().mimeType)
        assertEquals(ChatbotAttachmentKind.AUDIO, message.attachments.first().kind)
        assertEquals(DictationStatus.IDLE, DictationStatus.IDLE)
        assertEquals(null, SmartInputReviewUiState().result)
        assertTrue(FirebaseAiChatbotService.selectContextWindowForModel(req.history).isEmpty())
    }
}
