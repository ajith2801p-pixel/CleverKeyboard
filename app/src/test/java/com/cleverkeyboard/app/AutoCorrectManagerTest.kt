package com.cleverkeyboard.app

import com.cleverkeyboard.app.autocorrect.AutoCorrectManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AutoCorrectManagerTest {

    @Before
    fun setup() {
        AutoCorrectManager.setTestWordsList(
            listOf(
                "the", "receive", "because", "their", "hello", "weird",
                "separate", "definitely", "until", "truly", "tomorrow",
                "across", "believe", "surprise", "grammar", "world", "word",
                "clever", "keyboard", "crearemind", "project", "development",
                "technology", "good", "morning", "thank", "you", "king", "work"
            )
        )
    }

    @Test
    fun testCommonTypoCorrections() {
        assertEquals("the", AutoCorrectManager.getCorrection(null, "teh"))
        assertEquals("receive", AutoCorrectManager.getCorrection(null, "recieve"))
        assertEquals("because", AutoCorrectManager.getCorrection(null, "becuase"))
        assertEquals("their", AutoCorrectManager.getCorrection(null, "thier"))
        assertEquals("hello", AutoCorrectManager.getCorrection(null, "helllo"))
        assertEquals("hello", AutoCorrectManager.getCorrection(null, "helo"))
        assertEquals("weird", AutoCorrectManager.getCorrection(null, "wierd"))
        assertEquals("separate", AutoCorrectManager.getCorrection(null, "seperate"))
        assertEquals("definitely", AutoCorrectManager.getCorrection(null, "definately"))
        assertEquals("until", AutoCorrectManager.getCorrection(null, "untill"))
        assertEquals("truly", AutoCorrectManager.getCorrection(null, "truely"))
        assertEquals("don't", AutoCorrectManager.getCorrection(null, "dont"))
        assertEquals("can't", AutoCorrectManager.getCorrection(null, "cant"))
        assertEquals("won't", AutoCorrectManager.getCorrection(null, "wont"))
        assertEquals("I'm", AutoCorrectManager.getCorrection(null, "im"))
        assertEquals("you're", AutoCorrectManager.getCorrection(null, "youre"))
        assertEquals("good morning", AutoCorrectManager.getCorrection(null, "goodmorning"))
        assertEquals("thank you", AutoCorrectManager.getCorrection(null, "thankyou"))
        // Fuzzy QWERTY proximity auto-corrections:
        assertEquals("king", AutoCorrectManager.getCorrection(null, "kinf"))
        assertEquals("King", AutoCorrectManager.getCorrection(null, "Kinf"))
        assertEquals("work", AutoCorrectManager.getCorrection(null, "wprk"))
    }

    @Test
    fun testCasePreservation() {
        assertEquals("The", AutoCorrectManager.getCorrection(null, "Teh"))
        assertEquals("THE", AutoCorrectManager.getCorrection(null, "TEH"))
        assertEquals("Receive", AutoCorrectManager.getCorrection(null, "Recieve"))
        assertEquals("RECEIVE", AutoCorrectManager.getCorrection(null, "RECIEVE"))
    }

    @Test
    fun testPersonalDictionaryProtection() {
        // Seed words should be recognized as personal words and NEVER autocorrected
        assertTrue(AutoCorrectManager.isPersonalWord("cleverkeyboard"))
        assertTrue(AutoCorrectManager.isPersonalWord("crearemind"))
        assertTrue(AutoCorrectManager.isPersonalWord("development"))
        assertTrue(AutoCorrectManager.isPersonalWord("project"))
        assertTrue(AutoCorrectManager.isPersonalWord("technology"))

        assertNull(AutoCorrectManager.getCorrection(null, "cleverkeyboard"))
        assertNull(AutoCorrectManager.getCorrection(null, "CleverKeyboard"))
        assertNull(AutoCorrectManager.getCorrection(null, "crearemind"))
        assertNull(AutoCorrectManager.getCorrection(null, "Crearemind"))
    }

    @Test
    fun testNextWordDynamicSuggestionsReturnsExactlyFiveItems() {
        val suggestions = AutoCorrectManager.getDynamicSuggestions(null, "how ")
        assertEquals(5, suggestions.size)

        // Center item (index 2) must be the primary prediction
        assertTrue(suggestions[2].isPrimary)
        assertFalse(suggestions[0].isPrimary)
        assertFalse(suggestions[1].isPrimary)
        assertFalse(suggestions[3].isPrimary)
        assertFalse(suggestions[4].isPrimary)

        // No duplicates
        val distinct = suggestions.map { it.text.lowercase() }.distinct()
        assertEquals(5, distinct.size)
    }

    @Test
    fun testTypoDynamicSuggestionsCentersBestCorrection() {
        val suggestions = AutoCorrectManager.getDynamicSuggestions(null, "teh")
        assertEquals(5, suggestions.size)

        // Center item (index 2) must be primary and marked as correction
        assertEquals("the", suggestions[2].text.lowercase())
        assertTrue(suggestions[2].isPrimary)
        assertTrue(suggestions[2].isCorrection)

        // Must have 5 distinct suggestions
        val distinct = suggestions.map { it.text.lowercase() }.distinct()
        assertEquals(5, distinct.size)
    }

    @Test
    fun testLevenshteinDistance() {
        assertEquals(0, AutoCorrectManager.levenshteinDistance("hello", "hello"))
        assertEquals(1, AutoCorrectManager.levenshteinDistance("helo", "hello"))
        assertEquals(1, AutoCorrectManager.levenshteinDistance("helllo", "hello"))
        assertEquals(1, AutoCorrectManager.levenshteinDistance("world", "wrld"))
    }

    @Test
    fun testUndoAutocorrectReversionLogic() {
        val orig = "kinf"
        val repl = AutoCorrectManager.getCorrection(null, orig)
        assertEquals("king", repl)

        // Scenario 1: Cursor right after space after autocorrect
        val beforeWithSpace = "I am a $repl "
        val replWithSpace = "$repl "
        assertTrue(beforeWithSpace.endsWith(replWithSpace, ignoreCase = true))
        val restored1 = beforeWithSpace.dropLast(replWithSpace.length) + orig
        assertEquals("I am a kinf", restored1)

        // Scenario 2: Cursor after word without space
        val beforeWithoutSpace = "I am a $repl"
        assertTrue(beforeWithoutSpace.endsWith(repl!!, ignoreCase = true))
        val restored2 = beforeWithoutSpace.dropLast(repl.length) + orig
        assertEquals("I am a kinf", restored2)
    }

    @Test
    fun testCleanDictionaryAndTanglishFiltering() {
        assertFalse(AutoCorrectManager.isCleanDictionaryWord("item60"))
        assertFalse(AutoCorrectManager.isCleanDictionaryWord("c"))
        assertFalse(AutoCorrectManager.isCleanDictionaryWord("de"))
        assertFalse(AutoCorrectManager.isCleanDictionaryWord("hp"))
        assertTrue(AutoCorrectManager.isCleanDictionaryWord("a"))
        assertTrue(AutoCorrectManager.isCleanDictionaryWord("i"))
        assertTrue(AutoCorrectManager.isCleanDictionaryWord("in"))
        assertTrue(AutoCorrectManager.isCleanDictionaryWord("write"))

        assertFalse(AutoCorrectManager.isNaturalTanglishWord("epdiu"))
        assertFalse(AutoCorrectManager.isNaturalTanglishWord("sapaduu"))
        assertFalse(AutoCorrectManager.isNaturalTanglishWord("enakkuitu"))
        assertTrue(AutoCorrectManager.isNaturalTanglishWord("eppadi"))
        assertTrue(AutoCorrectManager.isNaturalTanglishWord("saapadu"))
        assertTrue(AutoCorrectManager.isNaturalTanglishWord("vanakkam"))
    }

    @Test
    fun testRankedWordCandidatesPrioritizesPrefixesOverDist1Noise() {
        AutoCorrectManager.setTestWordsList(
            listOf("the", "sri", "fri", "uri", "write", "writing", "written", "world", "word", "work", "hello")
        )
        val candidates = AutoCorrectManager.getRankedWordCandidates(null, "wri", maxCount = 3)
        assertEquals(3, candidates.size)
        assertEquals("write", candidates[0].text)
        assertEquals("writing", candidates[1].text)
        assertEquals("written", candidates[2].text)

        val validWord = AutoCorrectManager.getRankedWordCandidates(null, "hello", maxCount = 3)
        assertEquals("hello", validWord[0].text)
        assertFalse(validWord[0].isCorrection)
    }

    @Test
    fun testGboardStyleTranspositionAndContractionsAndSlangSafety() {
        AutoCorrectManager.setTestWordsList(
            listOf(
                "the", "and", "that", "have", "with", "this", "from", "they", "what",
                "about", "which", "work", "just", "you", "know", "like", "time", "hello",
                "world", "message", "tomorrow", "alright", "allot", "favourite", "favorite",
                "wanna", "gonna", "congrats", "write", "writing", "written"
            )
        )

        // Adjacent transpositions (Damerau-Levenshtein)
        assertEquals("work", AutoCorrectManager.getCorrection(null, "wrok"))
        assertEquals("this", AutoCorrectManager.getCorrection(null, "tihs"))
        assertEquals("that", AutoCorrectManager.getCorrection(null, "taht"))
        assertEquals("just", AutoCorrectManager.getCorrection(null, "jsut"))
        assertEquals("have", AutoCorrectManager.getCorrection(null, "ahve"))
        assertEquals("with", AutoCorrectManager.getCorrection(null, "wiht"))
        assertEquals("and", AutoCorrectManager.getCorrection(null, "adn"))
        assertEquals("you", AutoCorrectManager.getCorrection(null, "yuo"))

        // Double-letter omission / accidental double-tap
        assertEquals("message", AutoCorrectManager.getCorrection(null, "mesage"))
        assertEquals("tomorrow", AutoCorrectManager.getCorrection(null, "tomorow"))
        assertEquals("hello", AutoCorrectManager.getCorrection(null, "helllo"))

        // Standalone lowercase 'i' and contractions
        assertEquals("I", AutoCorrectManager.getCorrection(null, "i"))
        assertEquals("I've", AutoCorrectManager.getCorrection(null, "ive"))
        assertEquals("shouldn't", AutoCorrectManager.getCorrection(null, "shouldnt"))
        assertEquals("what's", AutoCorrectManager.getCorrection(null, "whats"))
        assertEquals("that's", AutoCorrectManager.getCorrection(null, "thats"))

        // Valid words & casual chat words are NEVER hijacked on spacebar
        assertNull(AutoCorrectManager.getCorrection(null, "alright"))
        assertNull(AutoCorrectManager.getCorrection(null, "allot"))
        assertNull(AutoCorrectManager.getCorrection(null, "wanna"))
        assertNull(AutoCorrectManager.getCorrection(null, "gonna"))
        assertNull(AutoCorrectManager.getCorrection(null, "brb"))
        assertNull(AutoCorrectManager.getCorrection(null, "omw"))
        assertNull(AutoCorrectManager.getCorrection(null, "congrats"))

        // Incomplete prefix "wri" -> don't override with unrelated short word
        assertNull(AutoCorrectManager.getCorrection(null, "wri"))

        // Suggestion strip center item matches getCorrection() for fuzzy transposition typos
        val dynamic = AutoCorrectManager.getDynamicSuggestions(null, "wrok")
        assertEquals(5, dynamic.size)
        assertEquals("work", dynamic[2].text.lowercase())
        assertTrue(dynamic[2].isPrimary)
        assertTrue(dynamic[2].isCorrection)
    }
}
