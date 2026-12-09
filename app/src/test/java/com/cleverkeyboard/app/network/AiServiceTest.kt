package com.cleverkeyboard.app.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiServiceTest {

    @Test
    fun cleanResultText_stripsMultiOptionMarkdownAndExtractsCleanMessage() {
        val raw = """
            Here are a few ways to make the text longer while keeping the original meaning, depending on the tone you want:

            **Option 1: Warm and casual (Best for friends or family)**
            > "What are you up to right now? I was just heading into the kitchen, so let me know if you need water, snacks, or help with anything."

            **Option 2: Polite and attentive (Best for a guest, partner, or coworker)**
            > "May I ask what you are currently working on? Please let me know if you need a cold drink or snack."
        """.trimIndent()

        val cleaned = AiService.getInstance().cleanResultText(raw)
        assertFalse(cleaned.contains("Here are a few ways"))
        assertFalse(cleaned.contains("Option 1"))
        assertFalse(cleaned.contains("Option 2"))
        assertFalse(cleaned.startsWith(">"))
        assertFalse(cleaned.startsWith("\""))
        assertTrue(cleaned.contains("What are you up to right now?"))
    }

    @Test
    fun cleanResultText_preservesSingleCleanMessage() {
        val raw = "How are you faring today?"
        assertEquals("How are you faring today?", AiService.getInstance().cleanResultText(raw))
    }

    @Test
    fun cleanResultText_stripsPrefixedFillerAndQuotes() {
        val raw = "Longer version: \"Could you let me know if you need water or snacks from the kitchen?\""
        assertEquals(
            "Could you let me know if you need water or snacks from the kitchen?",
            AiService.getInstance().cleanResultText(raw)
        )
    }
}
