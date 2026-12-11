package com.example

import com.example.domain.ai.VoiceDraftMerger
import com.example.domain.ai.VoiceSpeechLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceInputModelsTest {

    @Test
    fun `speech language resolves English and Kiswahili BCP-47 tags`() {
        assertEquals(VoiceSpeechLanguage.ENGLISH, VoiceSpeechLanguage.fromStored(null))
        assertEquals(VoiceSpeechLanguage.ENGLISH, VoiceSpeechLanguage.fromStored("unknown"))
        assertEquals(VoiceSpeechLanguage.KISWAHILI, VoiceSpeechLanguage.fromStored("KISWAHILI"))
        assertEquals("en-KE", VoiceSpeechLanguage.ENGLISH.bcp47Tag)
        assertEquals("sw-KE", VoiceSpeechLanguage.KISWAHILI.bcp47Tag)
    }

    @Test
    fun `mergeDraftWithTranscript appends cleanly without clobbering typed prefix`() {
        assertEquals(
            "How much did I spend on M-PESA",
            VoiceDraftMerger.mergeDraftWithTranscript("", "  How much did I spend on M-PESA  ")
        )
        assertEquals(
            "Budget check: Je, nimepita bajeti?",
            VoiceDraftMerger.mergeDraftWithTranscript("Budget check:   ", "Je, nimepita bajeti?")
        )
        assertEquals(
            "Existing draft",
            VoiceDraftMerger.mergeDraftWithTranscript("Existing draft", "   ")
        )
    }

    @Test
    fun `normalizeRmsDb clamps Android speech levels cleanly`() {
        assertEquals(0f, VoiceDraftMerger.normalizeRmsDb(-5f), 0.001f)
        assertEquals(0.5f, VoiceDraftMerger.normalizeRmsDb(4f), 0.001f)
        assertEquals(1f, VoiceDraftMerger.normalizeRmsDb(14f), 0.001f)
        assertEquals(0f, VoiceDraftMerger.normalizeRmsDb(Float.NaN), 0.001f)
    }

    @Test
    fun `mapSpeechErrorMessage gives language-aware guidance`() {
        val swPackMsg = VoiceDraftMerger.mapSpeechErrorMessage(13, VoiceSpeechLanguage.KISWAHILI)
        assertTrue(swPackMsg.contains("Kiswahili"))

        val noMatchMsg = VoiceDraftMerger.mapSpeechErrorMessage(7, VoiceSpeechLanguage.ENGLISH)
        assertTrue(noMatchMsg.contains("EN/SW"))

        val permMsg = VoiceDraftMerger.mapSpeechErrorMessage(9, VoiceSpeechLanguage.ENGLISH)
        assertTrue(permMsg.contains("permission", ignoreCase = true))
    }
}
