package com.cleverkeyboard.app.keyboard

import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class EnterActionResolverTest {

    @Test
    fun testWhatsAppMultiLineNoEnterActionInsertsNewline() {
        val info = EditorInfo().apply {
            inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        }
        assertEquals(EnterDecision.NEWLINE, EnterActionResolver.resolveDecision(info))
        assertEquals(EnterIconType.ENTER, EnterActionResolver.resolveIconType(info))
    }

    @Test
    fun testChatAppWithSendActionSendsMessage() {
        val info = EditorInfo().apply {
            inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        assertEquals(EnterDecision.EDITOR_ACTION, EnterActionResolver.resolveDecision(info))
        assertEquals(EnterIconType.SEND, EnterActionResolver.resolveIconType(info))
    }

    @Test
    fun testExplicitShiftForcesNewlineOnSendField() {
        val info = EditorInfo().apply {
            inputType = EditorInfo.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        assertEquals(EnterDecision.NEWLINE, EnterActionResolver.resolveDecision(info, isExplicitShift = true))
        // Auto-caps (isExplicitShift = false) should still execute SEND
        assertEquals(EnterDecision.EDITOR_ACTION, EnterActionResolver.resolveDecision(info, isExplicitShift = false))
    }

    @Test
    fun testNotesOrEmailBodyInsertsNewline() {
        val info = EditorInfo().apply {
            inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_ACTION_NONE
        }
        assertEquals(EnterDecision.NEWLINE, EnterActionResolver.resolveDecision(info))
        assertEquals(EnterIconType.ENTER, EnterActionResolver.resolveIconType(info))
    }

    @Test
    fun testBrowserAndSearchFieldsShowSearchOrNext() {
        val searchInfo = EditorInfo().apply {
            inputType = EditorInfo.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        assertEquals(EnterDecision.EDITOR_ACTION, EnterActionResolver.resolveDecision(searchInfo))
        assertEquals(EnterIconType.SEARCH, EnterActionResolver.resolveIconType(searchInfo))

        val nextInfo = EditorInfo().apply {
            inputType = EditorInfo.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_NEXT
        }
        assertEquals(EnterDecision.EDITOR_ACTION, EnterActionResolver.resolveDecision(nextInfo))
        assertEquals(EnterIconType.NEXT, EnterActionResolver.resolveIconType(nextInfo))

        val doneInfo = EditorInfo().apply {
            inputType = EditorInfo.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        assertEquals(EnterDecision.EDITOR_ACTION, EnterActionResolver.resolveDecision(doneInfo))
        assertEquals(EnterIconType.DONE, EnterActionResolver.resolveIconType(doneInfo))
    }

    @Test
    fun testSingleLineWithoutActionDispatchesKeyEventEnter() {
        val info = EditorInfo().apply {
            inputType = EditorInfo.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_NONE
        }
        assertEquals(EnterDecision.KEY_EVENT_ENTER, EnterActionResolver.resolveDecision(info))
    }
}
