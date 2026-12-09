package com.cleverkeyboard.app.security

import android.content.ClipDescription
import android.os.Build
import android.view.inputmethod.EditorInfo

/**
 * Dedicated Security & Privacy Guard for Sensitive Input Fields.
 * Prevents AI processing, suggestions persistence, clipboard harvesting,
 * and dictionary learning during password, PIN, OTP, and confidential entry.
 */
object SensitiveFieldGuard {

    private const val EXTRA_IS_SENSITIVE_COMPAT = "android.content.extra.IS_SENSITIVE"

    /**
     * Determines whether the given editor represents a sensitive field (Password, PIN, OTP).
     */
    fun isSensitiveField(info: EditorInfo?): Boolean {
        if (info == null) return false
        val inputType = info.inputType
        val classType = inputType and EditorInfo.TYPE_MASK_CLASS
        val variation = inputType and EditorInfo.TYPE_MASK_VARIATION

        // Password variations (scoped strictly to TYPE_CLASS_TEXT)
        if (classType == EditorInfo.TYPE_CLASS_TEXT &&
            (variation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD)
        ) {
            return true
        }

        // Numeric password or PIN
        if (classType == EditorInfo.TYPE_CLASS_NUMBER &&
            variation == EditorInfo.TYPE_NUMBER_VARIATION_PASSWORD
        ) {
            return true
        }

        // Explicit no-suggestions or private fields with sensitive hints/packages
        if ((inputType and EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) {
            val fieldName = (info.fieldName ?: "").lowercase()
            val packageName = (info.packageName ?: "").lowercase()
            if (fieldName.contains("pass") || fieldName.contains("pin") || fieldName.contains("otp") ||
                fieldName.contains("cvv") || fieldName.contains("card") || fieldName.contains("secret") ||
                packageName.contains("banking") || packageName.contains("authenticator")
            ) {
                return true
            }
        }

        return false
    }

    /**
     * Checks whether the system clipboard item is explicitly marked sensitive (Android 13+).
     */
    fun isClipSensitive(description: ClipDescription?): Boolean {
        if (description == null) return false
        val extras = description.extras ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)
        } else {
            extras.getBoolean(EXTRA_IS_SENSITIVE_COMPAT, false)
        }
    }

    /**
     * Checks if AI writing or grammar fixing is permitted on this field.
     * Strictly blocked on passwords, PINs, and banking credentials.
     */
    fun isAiAllowed(info: EditorInfo?): Boolean {
        return !isSensitiveField(info)
    }

    /**
     * Checks if words typed in this field can be recorded in personal dictionary.
     */
    fun isLearningAllowed(info: EditorInfo?): Boolean {
        if (isSensitiveField(info)) return false
        if (info != null && (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) {
            return false
        }
        val inputType = info?.inputType ?: 0
        val classType = inputType and EditorInfo.TYPE_MASK_CLASS
        val variation = inputType and EditorInfo.TYPE_MASK_VARIATION
        if (classType == EditorInfo.TYPE_CLASS_TEXT &&
            (variation == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == EditorInfo.TYPE_TEXT_VARIATION_URI)
        ) {
            return false
        }
        return true
    }

    /**
     * Checks if predictive suggestions bar should be displayed.
     */
    fun isSuggestionsAllowed(info: EditorInfo?): Boolean {
        return !isSensitiveField(info)
    }
}
