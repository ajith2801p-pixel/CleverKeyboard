package com.cleverkeyboard.app.keyboard

import android.view.inputmethod.EditorInfo

enum class EnterDecision {
    NEWLINE,
    EDITOR_ACTION,
    KEY_EVENT_ENTER
}

enum class EnterIconType {
    ENTER,
    SEND,
    SEARCH,
    DONE,
    NEXT
}

object EnterActionResolver {

    /**
     * Resolves what pressing the Enter key should do based on the host app's EditorInfo
     * and whether the user explicitly held Shift.
     *
     * Rules:
     * 1. Explicit user Shift + Enter -> always inserts newline.
     * 2. Host sets IME_FLAG_NO_ENTER_ACTION -> always inserts newline (e.g., WhatsApp with Enter=Send off, Notes, Gmail body).
     * 3. Host specifies an actionable IME action (SEND, SEARCH, GO, NEXT, PREVIOUS, DONE) without NO_ENTER_ACTION -> executes action.
     * 4. Multi-line fields with IME_ACTION_NONE/UNSPECIFIED -> inserts newline.
     * 5. Single-line fields without explicit action -> dispatches KEYCODE_ENTER.
     */
    fun resolveDecision(info: EditorInfo?, isExplicitShift: Boolean = false): EnterDecision {
        if (isExplicitShift) return EnterDecision.NEWLINE
        if (info == null) return EnterDecision.NEWLINE

        val imeOptions = info.imeOptions
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val inputType = info.inputType
        val isMultiLine = (inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0 ||
            (inputType and EditorInfo.TYPE_TEXT_FLAG_IME_MULTI_LINE) != 0

        if (noEnterAction) {
            return EnterDecision.NEWLINE
        }

        val hasAction = action == EditorInfo.IME_ACTION_SEND ||
            action == EditorInfo.IME_ACTION_SEARCH ||
            action == EditorInfo.IME_ACTION_GO ||
            action == EditorInfo.IME_ACTION_NEXT ||
            action == EditorInfo.IME_ACTION_PREVIOUS ||
            action == EditorInfo.IME_ACTION_DONE

        if (hasAction) {
            return EnterDecision.EDITOR_ACTION
        }

        return if (isMultiLine) EnterDecision.NEWLINE else EnterDecision.KEY_EVENT_ENTER
    }

    /**
     * Determines which icon should be displayed on the blue Enter key so the user sees
     * immediately whether tapping Enter sends, searches, advances, or adds a new line.
     */
    fun resolveIconType(info: EditorInfo?): EnterIconType {
        if (info == null) return EnterIconType.ENTER
        val decision = resolveDecision(info, isExplicitShift = false)
        if (decision != EnterDecision.EDITOR_ACTION) {
            return EnterIconType.ENTER
        }

        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEND -> EnterIconType.SEND
            EditorInfo.IME_ACTION_SEARCH -> EnterIconType.SEARCH
            EditorInfo.IME_ACTION_DONE -> EnterIconType.DONE
            EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT -> EnterIconType.NEXT
            else -> EnterIconType.ENTER
        }
    }
}
