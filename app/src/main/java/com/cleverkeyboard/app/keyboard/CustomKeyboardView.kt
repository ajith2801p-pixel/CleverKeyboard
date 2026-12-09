package com.cleverkeyboard.app.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.inputmethodservice.Keyboard
import android.inputmethodservice.KeyboardView
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import com.cleverkeyboard.app.R
import com.cleverkeyboard.app.data.KeyboardTheme

@Suppress("DEPRECATION")
class CustomKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : KeyboardView(context, attrs, defStyleAttr) {

    private var currentTheme: KeyboardTheme = KeyboardTheme.OBSIDIAN

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accentKeyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val functionKeyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val keyRect = RectF()
    private val keyShadowRect = RectF()
    private val textBounds = Rect()
    private val keyShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val secTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }

    private data class KeyboardBaseline(
        val baseTotalHeight: Int,
        val keyYs: IntArray,
        val keyHeights: IntArray
    )
    private val keyboardBaselines = java.util.WeakHashMap<Keyboard, KeyboardBaseline>()
    private var lastAppliedHeightPercent: Int = 100

    private val displayDensity = context.resources.displayMetrics.density
    private val regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val boldTypeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val secondaryStringCache = Array(128) { if (it in 32..126) it.toChar().toString() else "" }
    private var cachedGradientShader: Shader? = null
    private var cachedGradientStart: Int = 0
    private var cachedGradientEnd: Int = 0
    private var cachedGradientHeight: Int = -1

    // Multi-touch rollover tracking for rapid 2-thumb typing
    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var lastTouchX: Float = 0f
    private var lastTouchY: Float = 0f
    private var lastPreviewKeyCode: Int = Int.MIN_VALUE

    private var iconShift: Drawable? = null
    private var iconShiftLocked: Drawable? = null
    private var iconDelete: Drawable? = null
    private var iconEnter: Drawable? = null
    private var iconSend: Drawable? = null
    private var iconSearch: Drawable? = null
    private var iconDone: Drawable? = null
    private var iconNext: Drawable? = null
    private var iconGlobe: Drawable? = null

    var isShiftLocked: Boolean = false
    var isActionSearch: Boolean = false
    var enterIconType: EnterIconType = EnterIconType.ENTER
    var spaceLabel: String = "English"

    // Swipe / Glide Typing (Defaults to false so it never interferes with standard tapping)
    var isSwipeTypingEnabled: Boolean = false
    var onSwipeWordListener: ((List<Char>) -> Unit)? = null

    // Continuous Deletion & Long-Press Secondary Characters
    var onContinuousDeleteListener: (() -> Unit)? = null
    var onKeySecondaryCharacter: ((Char) -> Unit)? = null
    var onKeyModeChangeLongPress: (() -> Unit)? = null
    var onGlobeLongPressListener: (() -> Unit)? = null
    var onKeyPreviewListener: ((key: Keyboard.Key?, label: String?, isDown: Boolean) -> Unit)? = null

    private var isHoldingDelete = false
    private val deleteHandler = Handler(Looper.getMainLooper())
    private val deleteRepeatRunnable = object : Runnable {
        override fun run() {
            if (isHoldingDelete) {
                onContinuousDeleteListener?.invoke()
                try {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                } catch (_: Exception) {}
                deleteHandler.postDelayed(this, 50L)
            }
        }
    }

    private var longPressKey: Keyboard.Key? = null
    private var isKeyLongPressTriggered = false
    private val keyLongPressHandler = Handler(Looper.getMainLooper())
    private val keyLongPressRunnable = Runnable {
        val key = longPressKey
        if (key != null && !isSwiping && !isTrackingSpace) {
            val code = if (key.codes.isNotEmpty()) key.codes[0] else 0
            if (code == Keyboard.KEYCODE_MODE_CHANGE || code == -2) {
                isKeyLongPressTriggered = true
                try {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                } catch (_: Exception) {}
                key.pressed = false
                invalidate()
                onKeyModeChangeLongPress?.invoke()
                return@Runnable
            }
            if (code == -100) {
                isKeyLongPressTriggered = true
                try {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                } catch (_: Exception) {}
                key.pressed = false
                invalidate()
                onGlobeLongPressListener?.invoke()
                return@Runnable
            }
            val secondary = getSecondaryCharacterForKey(key)
            if (secondary != null) {
                isKeyLongPressTriggered = true
                try {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                } catch (_: Exception) {}
                key.pressed = false
                invalidate()
                onKeySecondaryCharacter?.invoke(secondary)
            }
        }
    }

    private var isSwiping: Boolean = false
    private var swipeStartX: Float = 0f
    private var swipeStartY: Float = 0f
    private val swipePath = Path()
    private val swipeVisitedKeys = mutableListOf<Char>()
    private val swipePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    // Spacebar Listeners & State (Cursor Control & Keyboard Switcher)
    var onSpaceLongPressListener: (() -> Unit)? = null
    var onCursorMoveListener: ((direction: Int) -> Unit)? = null
    var isCursorDragActive: Boolean = false
        private set

    private var isTrackingSpace: Boolean = false
    private var spaceDownX: Float = 0f
    private var spaceDownY: Float = 0f
    private var lastSlideX: Float = 0f
    private var spaceAccumulatedDrag: Float = 0f
    private var spaceLongPressTriggered: Boolean = false

    private val spaceHandler = Handler(Looper.getMainLooper())
    private val spaceLongPressRunnable = Runnable {
        if (isTrackingSpace && !isCursorDragActive) {
            spaceLongPressTriggered = true
            try {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            } catch (_: Exception) {}
            val spaceKey = getSpaceKey()
            if (spaceKey != null) {
                spaceKey.pressed = false
            }
            invalidate()
            onSpaceLongPressListener?.invoke()
        }
    }

    private fun getSpaceKey(): Keyboard.Key? {
        return keyboard?.keys?.firstOrNull { it.codes.isNotEmpty() && it.codes[0] == 32 }
    }

    private fun isPointInsideKey(key: Keyboard.Key, x: Float, y: Float): Boolean {
        val density = context.resources.displayMetrics.density
        val padding = 6f * density
        return x >= key.x - padding && x <= key.x + key.width + padding &&
               y >= key.y - padding && y <= key.y + key.height + padding
    }

    private fun findKeyAt(x: Float, y: Float): Keyboard.Key? {
        val keys = keyboard?.keys ?: return null
        val viewW = width.toFloat().coerceAtLeast(1f)
        val viewH = height.toFloat().coerceAtLeast(1f)
        val density = displayDensity
        // Clamp touch to view bounds so screen-edge taps ('q', 'p', 'a', 'l', Shift, Backspace) never miss
        val clampedTouchX = x.coerceIn(0f, viewW)
        val clampedTouchY = y.coerceIn(0f, viewH)

        // 1. Strict containment
        for (k in keys) {
            val isSpace = k.codes.isNotEmpty() && k.codes[0] == 32
            val padX = if (isSpace) 4f * density else 0f
            if (clampedTouchX >= (k.x - padX) && clampedTouchX <= (k.x + k.width + padX) &&
                clampedTouchY >= k.y && clampedTouchY <= (k.y + k.height)) {
                return k
            }
        }

        // 2. Nearest-neighbor snapping: zero dead-zone touch hit testing (36dp generous radius)
        val maxDistSq = (36f * density) * (36f * density)
        var bestKey: Keyboard.Key? = null
        var bestDistSq = Float.MAX_VALUE

        for (k in keys) {
            val clampedX = clampedTouchX.coerceIn(k.x.toFloat(), (k.x + k.width).toFloat())
            val clampedY = clampedTouchY.coerceIn(k.y.toFloat(), (k.y + k.height).toFloat())
            val dx = clampedTouchX - clampedX
            val dy = clampedTouchY - clampedY
            val distSq = dx * dx + dy * dy
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestKey = k
            }
        }

        return if (bestDistSq <= maxDistSq) bestKey else null
    }

    fun getSecondaryCharacterForKey(key: Keyboard.Key): Char? {
        if (key.codes.isEmpty()) return null
        val ch = key.codes[0].toChar().lowercaseChar()
        if (!currentTheme.showNumberRow) {
            when (ch) {
                'q' -> return '1'
                'w' -> return '2'
                'e' -> return '3'
                'r' -> return '4'
                't' -> return '5'
                'y' -> return '6'
                'u' -> return '7'
                'i' -> return '8'
                'o' -> return '9'
                'p' -> return '0'
            }
        }
        return when (ch) {
            'q' -> '%'
            'w' -> '~'
            'e' -> '|'
            'r' -> '='
            't' -> '['
            'y' -> ']'
            'u' -> '<'
            'i' -> '>'
            'o' -> '{'
            'p' -> '}'
            'a' -> '@'
            's' -> '#'
            'd' -> '₹'
            'f' -> '_'
            'g' -> '&'
            'h' -> '-'
            'j' -> '+'
            'k' -> '('
            'l' -> ')'
            'z' -> '*'
            'x' -> '"'
            'c' -> '\''
            'v' -> ':'
            'b' -> ';'
            'n' -> '!'
            'm' -> '?'
            ',' -> '?'
            '.' -> '!'
            else -> null
        }
    }

    private fun findLetterKeyAt(x: Float, y: Float): Keyboard.Key? {
        val key = findKeyAt(x, y) ?: return null
        if (key.codes.isNotEmpty()) {
            val code = key.codes[0]
            if ((code in 65..90) || (code in 97..122) || (code in 2947..3021)) {
                return key
            }
        }
        return null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val actionMasked = event.actionMasked
        when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastTouchX = event.x
                lastTouchY = event.y
                lastPreviewKeyCode = Int.MIN_VALUE

                // Ensure touch coordinates snap into the nearest key bounds if tapped in gap/padding
                val matchedKey = findKeyAt(event.x, event.y)
                if (matchedKey != null) {
                    val clampedX = event.x.coerceIn((matchedKey.x + 1).toFloat(), (matchedKey.x + matchedKey.width - 1).toFloat())
                    val clampedY = event.y.coerceIn((matchedKey.y + 1).toFloat(), (matchedKey.y + matchedKey.height - 1).toFloat())
                    event.setLocation(clampedX, clampedY)
                    lastTouchX = clampedX
                    lastTouchY = clampedY
                }

                val spaceKey = getSpaceKey()
                if (spaceKey != null && isPointInsideKey(spaceKey, event.x, event.y)) {
                    isTrackingSpace = true
                    spaceDownX = event.x
                    spaceDownY = event.y
                    lastSlideX = event.x
                    spaceAccumulatedDrag = 0f
                    spaceLongPressTriggered = false
                    isCursorDragActive = false

                    spaceHandler.removeCallbacks(spaceLongPressRunnable)
                    spaceHandler.postDelayed(spaceLongPressRunnable, 450L)

                    return super.onTouchEvent(event)
                }

                // Check for Delete key (continuous deletion) or character key (secondary character long-press)
                val touchedKey = matchedKey ?: findKeyAt(event.x, event.y)
                if (touchedKey != null && touchedKey.codes.isNotEmpty()) {
                    val code = touchedKey.codes[0]
                    if (code == -5 || code == Keyboard.KEYCODE_DELETE) {
                        isHoldingDelete = true
                        deleteHandler.removeCallbacks(deleteRepeatRunnable)
                        deleteHandler.postDelayed(deleteRepeatRunnable, 340L)
                    } else if (code == Keyboard.KEYCODE_MODE_CHANGE || code == -2 || code == -100) {
                        longPressKey = touchedKey
                        isKeyLongPressTriggered = false
                        keyLongPressHandler.removeCallbacks(keyLongPressRunnable)
                        keyLongPressHandler.postDelayed(keyLongPressRunnable, 400L)
                    } else if (code != 32 && getSecondaryCharacterForKey(touchedKey) != null) {
                        longPressKey = touchedKey
                        isKeyLongPressTriggered = false
                        keyLongPressHandler.removeCallbacks(keyLongPressRunnable)
                        keyLongPressHandler.postDelayed(keyLongPressRunnable, 450L)
                    }

                    // Key Press Popup / Bubble Preview (Shown immediately on touch down)
                    if (code > 0 && code != 32) {
                        lastPreviewKeyCode = code
                        val label = if (!touchedKey.label.isNullOrEmpty()) {
                            val rawLbl = touchedKey.label.toString()
                            if (rawLbl.length == 1 && rawLbl[0].isLetter()) {
                                if (isShifted) rawLbl.uppercase() else rawLbl.lowercase()
                            } else {
                                rawLbl
                            }
                        } else {
                            val ch = code.toChar()
                            if (isShifted) ch.uppercaseChar().toString() else ch.lowercaseChar().toString()
                        }
                        onKeyPreviewListener?.invoke(touchedKey, label, true)
                    }
                }

                if (isSwipeTypingEnabled) {
                    swipeStartX = event.x
                    swipeStartY = event.y
                    isSwiping = false
                    swipePath.reset()
                    swipeVisitedKeys.clear()
                    val startKey = findLetterKeyAt(event.x, event.y)
                    if (startKey != null && startKey.codes.isNotEmpty()) {
                        swipeVisitedKeys.add(startKey.codes[0].toChar())
                        swipePath.moveTo(event.x, event.y)
                    }
                }
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // True 2-thumb rollover: commit current finger's key before starting new finger's key
                // Keep Shift held if the first finger is holding Shift for chorded Shift+letter typing
                val prevKey = findKeyAt(lastTouchX, lastTouchY)
                val isHoldingShift = prevKey != null && prevKey.codes.isNotEmpty() &&
                    (prevKey.codes[0] == Keyboard.KEYCODE_SHIFT || prevKey.codes[0] == -1)

                if (!isTrackingSpace && !isSwiping && !isHoldingShift) {
                    val newIndex = event.actionIndex
                    val newPointerId = event.getPointerId(newIndex)
                    val newX = event.getX(newIndex)
                    val newY = event.getY(newIndex)

                    isHoldingDelete = false
                    deleteHandler.removeCallbacks(deleteRepeatRunnable)
                    keyLongPressHandler.removeCallbacks(keyLongPressRunnable)
                    longPressKey = null
                    isKeyLongPressTriggered = false

                    val synthUp = MotionEvent.obtain(
                        event.downTime, event.eventTime,
                        MotionEvent.ACTION_UP, lastTouchX, lastTouchY, event.metaState
                    )
                    super.onTouchEvent(synthUp)
                    synthUp.recycle()

                    activePointerId = newPointerId
                    lastPreviewKeyCode = Int.MIN_VALUE

                    val matchedNewKey = findKeyAt(newX, newY)
                    val snappedX = if (matchedNewKey != null) newX.coerceIn((matchedNewKey.x + 1).toFloat(), (matchedNewKey.x + matchedNewKey.width - 1).toFloat()) else newX
                    val snappedY = if (matchedNewKey != null) newY.coerceIn((matchedNewKey.y + 1).toFloat(), (matchedNewKey.y + matchedNewKey.height - 1).toFloat()) else newY
                    lastTouchX = snappedX
                    lastTouchY = snappedY

                    if (matchedNewKey != null && matchedNewKey.codes.isNotEmpty()) {
                        val code = matchedNewKey.codes[0]
                        if (code > 0 && code != 32) {
                            lastPreviewKeyCode = code
                            val label = if (matchedNewKey.label != null && matchedNewKey.label.length == 1) {
                                val lblChar = matchedNewKey.label[0]
                                if (isShifted) lblChar.uppercaseChar().toString() else lblChar.lowercaseChar().toString()
                            } else {
                                val ch = code.toChar()
                                if (isShifted) ch.uppercaseChar().toString() else ch.lowercaseChar().toString()
                            }
                            onKeyPreviewListener?.invoke(matchedNewKey, label, true)
                        }
                    }

                    val synthDown = MotionEvent.obtain(
                        event.eventTime, event.eventTime,
                        MotionEvent.ACTION_DOWN, snappedX, snappedY, event.metaState
                    )
                    super.onTouchEvent(synthDown)
                    synthDown.recycle()
                    return true
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val upPointerId = event.getPointerId(event.actionIndex)
                if (upPointerId != activePointerId) {
                    // Already committed during ACTION_POINTER_DOWN rollover; ignore release
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val ptrIndex = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    event.findPointerIndex(activePointerId).takeIf { it >= 0 } ?: 0
                } else 0
                val moveX = event.getX(ptrIndex)
                val moveY = event.getY(ptrIndex)
                lastTouchX = moveX
                lastTouchY = moveY

                if (isTrackingSpace) {
                    val deltaX = moveX - spaceDownX
                    val deltaY = moveY - spaceDownY
                    val density = displayDensity
                    val dragThreshold = 10f * density

                    // If dragged vertically far away, abort space tracking and let normal keyboard touch proceed
                    if (!isCursorDragActive && Math.abs(deltaY) > 35f * density) {
                        isTrackingSpace = false
                        spaceHandler.removeCallbacks(spaceLongPressRunnable)
                        return super.onTouchEvent(event)
                    }

                    if (!isCursorDragActive && Math.abs(deltaX) > dragThreshold) {
                        isCursorDragActive = true
                        spaceHandler.removeCallbacks(spaceLongPressRunnable)
                        try {
                            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        } catch (_: Exception) {}
                        // Cancel underlying KeyboardView key repeat/press
                        val cancelEvent = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                        super.onTouchEvent(cancelEvent)
                        cancelEvent.recycle()
                        invalidate()
                    }

                    if (isCursorDragActive) {
                        val moveDelta = moveX - lastSlideX
                        spaceAccumulatedDrag += moveDelta
                        lastSlideX = moveX

                        val stepThreshold = 12f * density
                        while (spaceAccumulatedDrag >= stepThreshold) {
                            onCursorMoveListener?.invoke(1) // Move Right
                            try {
                                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            } catch (_: Exception) {}
                            spaceAccumulatedDrag -= stepThreshold
                        }
                        while (spaceAccumulatedDrag <= -stepThreshold) {
                            onCursorMoveListener?.invoke(-1) // Move Left
                            try {
                                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            } catch (_: Exception) {}
                            spaceAccumulatedDrag += stepThreshold
                        }

                        return true
                    }
                } else if (isSwipeTypingEnabled && swipeVisitedKeys.isNotEmpty()) {
                    val dx = moveX - swipeStartX
                    val dy = moveY - swipeStartY
                    val density = displayDensity
                    val swipeThreshold = 50f * density

                    val currKey = findLetterKeyAt(moveX, moveY)
                    if (currKey != null && currKey.codes.isNotEmpty()) {
                        val ch = currKey.codes[0].toChar()
                        if (swipeVisitedKeys.last().lowercaseChar() != ch.lowercaseChar()) {
                            swipeVisitedKeys.add(ch)
                        }
                    }

                    // Only transition to swiping mode if the gesture deliberately moved across 3+ keys past 50dp!
                    if (!isSwiping && (dx * dx + dy * dy) > (swipeThreshold * swipeThreshold) && swipeVisitedKeys.size >= 3) {
                        isSwiping = true
                        keyLongPressHandler.removeCallbacks(keyLongPressRunnable)
                        longPressKey = null
                        onKeyPreviewListener?.invoke(null, null, false)
                        val cancelEvent = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                        super.onTouchEvent(cancelEvent)
                        cancelEvent.recycle()
                    }

                    if (isSwiping) {
                        swipePath.lineTo(moveX, moveY)
                        invalidate()
                        return true
                    }
                } else if (!isTrackingSpace && !isSwiping) {
                    val movingKey = findKeyAt(moveX, moveY)
                    if (movingKey != null && movingKey.codes.isNotEmpty()) {
                        val code = movingKey.codes[0]
                        if (code > 0 && code != 32 && code != lastPreviewKeyCode) {
                            lastPreviewKeyCode = code
                            val label = if (!movingKey.label.isNullOrEmpty()) {
                                val rawLbl = movingKey.label.toString()
                                if (rawLbl.length == 1 && rawLbl[0].isLetter()) {
                                    if (isShifted) rawLbl.uppercase() else rawLbl.lowercase()
                                } else {
                                    rawLbl
                                }
                            } else {
                                val ch = code.toChar()
                                if (isShifted) ch.uppercaseChar().toString() else ch.lowercaseChar().toString()
                            }
                            onKeyPreviewListener?.invoke(movingKey, label, true)
                        }
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val upX = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx >= 0) event.getX(idx) else event.x
                } else event.x
                val upY = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx >= 0) event.getY(idx) else event.y
                } else event.y

                activePointerId = MotionEvent.INVALID_POINTER_ID
                lastPreviewKeyCode = Int.MIN_VALUE

                spaceHandler.removeCallbacks(spaceLongPressRunnable)
                isHoldingDelete = false
                deleteHandler.removeCallbacks(deleteRepeatRunnable)
                keyLongPressHandler.removeCallbacks(keyLongPressRunnable)
                longPressKey = null

                // Notify preview dismiss
                onKeyPreviewListener?.invoke(null, null, false)

                if (isKeyLongPressTriggered) {
                    isKeyLongPressTriggered = false
                    val cancelEvent = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super.onTouchEvent(cancelEvent)
                    cancelEvent.recycle()
                    keyboard?.keys?.forEach { it.pressed = false }
                    invalidate()
                    return true
                }

                if (isTrackingSpace) {
                    val wasCursorDrag = isCursorDragActive
                    val wasLongPress = spaceLongPressTriggered

                    isTrackingSpace = false
                    isCursorDragActive = false
                    spaceLongPressTriggered = false
                    invalidate()

                    if (wasCursorDrag || wasLongPress) {
                        val spaceKey = getSpaceKey()
                        if (spaceKey != null) {
                            spaceKey.pressed = false
                        }
                        invalidate()
                        if (wasLongPress) {
                            val cancelEvent = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                            super.onTouchEvent(cancelEvent)
                            cancelEvent.recycle()
                        }
                        keyboard?.keys?.forEach { it.pressed = false }
                        return true
                    }
                } else if (isSwiping) {
                    isSwiping = false
                    val visited = swipeVisitedKeys.toList()
                    swipeVisitedKeys.clear()
                    swipePath.reset()
                    keyboard?.keys?.forEach { it.pressed = false }
                    invalidate()

                    if (visited.size >= 3) {
                        onSwipeWordListener?.invoke(visited)
                        return true
                    }
                }

                // Snap touch coordinates to matched key if in gap/border on release
                val upKey = findKeyAt(upX, upY)
                val finalX = if (upKey != null) upX.coerceIn((upKey.x + 1).toFloat(), (upKey.x + upKey.width - 1).toFloat()) else upX
                val finalY = if (upKey != null) upY.coerceIn((upKey.y + 1).toFloat(), (upKey.y + upKey.height - 1).toFloat()) else upY

                if (event.pointerCount > 1 || actionMasked == MotionEvent.ACTION_UP) {
                    val cleanUp = MotionEvent.obtain(
                        event.downTime, event.eventTime,
                        if (actionMasked == MotionEvent.ACTION_CANCEL) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP,
                        finalX, finalY, event.metaState
                    )
                    val handled = super.onTouchEvent(cleanUp)
                    cleanUp.recycle()
                    keyboard?.keys?.forEach { it.pressed = false }
                    invalidate()
                    return handled
                }

                event.setLocation(finalX, finalY)
                val handled = super.onTouchEvent(event)
                // Reset pressed state after super dispatch so keys never stay stuck
                keyboard?.keys?.forEach { it.pressed = false }
                invalidate()
                return handled
            }
        }

        return super.onTouchEvent(event)
    }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        isClickable = true
        isPreviewEnabled = false // Modern look: disable legacy popups

        iconShift = ContextCompat.getDrawable(context, R.drawable.ic_shift)
        iconShiftLocked = ContextCompat.getDrawable(context, R.drawable.ic_shift_locked)
        iconDelete = ContextCompat.getDrawable(context, R.drawable.ic_backspace)
        iconEnter = ContextCompat.getDrawable(context, R.drawable.ic_enter)
        iconSend = ContextCompat.getDrawable(context, R.drawable.ic_send)
        iconSearch = ContextCompat.getDrawable(context, R.drawable.ic_search)
        iconDone = ContextCompat.getDrawable(context, R.drawable.ic_check)
        iconNext = ContextCompat.getDrawable(context, R.drawable.ic_next)
        iconGlobe = ContextCompat.getDrawable(context, R.drawable.ic_globe)

        borderPaint.strokeWidth = 1f * context.resources.displayMetrics.density
        swipePaint.strokeWidth = 5f * context.resources.displayMetrics.density
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        applyTheme(KeyboardTheme.DARK_THEME)
    }

    private fun getOrCaptureBaseline(kb: Keyboard): KeyboardBaseline {
        return keyboardBaselines.getOrPut(kb) {
            val keys = kb.keys ?: emptyList()
            val ys = IntArray(keys.size)
            val heights = IntArray(keys.size)
            var bottomMax = kb.height
            for (i in keys.indices) {
                val k = keys[i]
                ys[i] = k.y
                heights[i] = k.height
                if (k.y + k.height > bottomMax) {
                    bottomMax = k.y + k.height
                }
            }
            KeyboardBaseline(baseTotalHeight = bottomMax, keyYs = ys, keyHeights = heights)
        }
    }

    private fun applyHeightScaleToKeyboard(kb: Keyboard?) {
        kb ?: return
        val baseline = getOrCaptureBaseline(kb)
        val scale = currentTheme.keyboardHeightPercent.coerceIn(75, 135) / 100f
        val keys = kb.keys ?: return
        val minKeyHeight = (24f * displayDensity).toInt()
        for (i in keys.indices) {
            if (i < baseline.keyYs.size) {
                keys[i].y = kotlin.math.round(baseline.keyYs[i] * scale).toInt()
                keys[i].height = kotlin.math.round(baseline.keyHeights[i] * scale).toInt().coerceAtLeast(minKeyHeight)
            }
        }
    }

    override fun setKeyboard(keyboard: Keyboard?) {
        applyHeightScaleToKeyboard(keyboard)
        super.setKeyboard(keyboard)
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val kb = keyboard ?: return
        val baseline = getOrCaptureBaseline(kb)
        val scale = currentTheme.keyboardHeightPercent.coerceIn(75, 135) / 100f
        val scaledHeight = kotlin.math.round(baseline.baseTotalHeight * scale).toInt()
            .coerceAtLeast((120f * displayDensity).toInt())
        setMeasuredDimension(measuredWidth, scaledHeight)
    }

    fun applyTheme(theme: KeyboardTheme) {
        val heightChanged = lastAppliedHeightPercent != theme.keyboardHeightPercent
        currentTheme = theme
        lastAppliedHeightPercent = theme.keyboardHeightPercent
        val isPhotoTheme = !theme.photoPath.isNullOrBlank()

        if (isPhotoTheme || theme.hasGradient) {
            setBackgroundColor(Color.TRANSPARENT)
            bgPaint.color = Color.TRANSPARENT
        } else {
            setBackgroundColor(theme.keyboardBgColor)
            bgPaint.color = theme.keyboardBgColor
        }

        keyPaint.color = theme.keyBgColor
        functionKeyPaint.color = adjustAlpha(theme.keyBgColor, 0.85f)
        textPaint.color = theme.keyTextColor
        textPaint.typeface = if (isPhotoTheme) boldTypeface else regularTypeface
        accentKeyPaint.color = theme.accentColor
        swipePaint.color = theme.swipeTrailColor ?: adjustAlpha(theme.accentColor, 0.70f)

        val kb = keyboard
        if (heightChanged && kb != null) {
            applyHeightScaleToKeyboard(kb)
            super.setKeyboard(kb)
            requestLayout()
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val isPhotoTheme = !currentTheme.photoPath.isNullOrBlank()
        val bordersActive = currentTheme.isBordersActive()
        val density = context.resources.displayMetrics.density
        val effectiveKeyOpacity = if (isPhotoTheme && currentTheme.keyOpacity >= 0.99f) 0.55f else currentTheme.keyOpacity

        // Draw overall keyboard background if not photo theme
        if (!isPhotoTheme) {
            val kbOpacity = currentTheme.keyboardOpacity.coerceIn(0.20f, 1.0f)
            if (currentTheme.hasGradient) {
                val start = adjustAlpha(currentTheme.gradientStartColor!!, kbOpacity)
                val end = adjustAlpha(currentTheme.gradientEndColor!!, kbOpacity)
                if (cachedGradientShader == null || cachedGradientStart != start || cachedGradientEnd != end || cachedGradientHeight != height) {
                    cachedGradientStart = start
                    cachedGradientEnd = end
                    cachedGradientHeight = height
                    cachedGradientShader = LinearGradient(
                        0f, 0f, 0f, height.toFloat(),
                        start, end, Shader.TileMode.CLAMP
                    )
                }
                bgPaint.shader = cachedGradientShader
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
                bgPaint.shader = null
            } else {
                canvas.drawColor(adjustAlpha(currentTheme.keyboardBgColor, kbOpacity))
            }
        }

        val keys = keyboard?.keys ?: return
        val isShifted = keyboard?.isShifted == true

        // Configurable key shape & corner radius (CleverKeyboard 2.0: 8dp default)
        val baseCornerRadius = when (currentTheme.keyShape) {
            KeyboardTheme.KEY_SHAPE_SQUARE -> 2f * density
            KeyboardTheme.KEY_SHAPE_SUPER_ROUNDED -> 13f * density
            KeyboardTheme.KEY_SHAPE_PILL -> 24f * density
            else -> currentTheme.keyCornerRadius * density
        }
        val cornerRadius = baseCornerRadius
        val paddingHorizontal = 2.5f * density
        val paddingVertical = 3.5f * density

        borderPaint.strokeWidth = currentTheme.borderThickness * density
        swipePaint.color = currentTheme.swipeTrailColor ?: currentTheme.accentColor
        val isLightBg = isColorLight(currentTheme.keyboardBgColor)

        for (key in keys) {
            val keyLeft = key.x + paddingHorizontal
            val keyTop = key.y + paddingVertical
            val keyRight = key.x + key.width - paddingHorizontal
            val keyBottom = key.y + key.height - paddingVertical
            keyRect.set(keyLeft, keyTop, keyRight, keyBottom)

            val primaryCode = if (key.codes.isNotEmpty()) key.codes[0] else 0
            val isEnter = primaryCode == Keyboard.KEYCODE_DONE || primaryCode == -4
            val isShift = primaryCode == Keyboard.KEYCODE_SHIFT || primaryCode == -1
            val isDelete = primaryCode == Keyboard.KEYCODE_DELETE || primaryCode == -5
            val isSymbols = primaryCode == Keyboard.KEYCODE_MODE_CHANGE || primaryCode == -2
            val isSymbolShift = primaryCode == -6
            val isNumPadKey = primaryCode == -200
            val isGlobe = primaryCode == -100
            val isEmojiKey = primaryCode == -101 || (key.label != null && key.label == "😃")
            val isSpace = primaryCode == 32
            val isFunctionKey = isShift || isDelete || isSymbols || isSymbolShift || isNumPadKey || isGlobe

            val drawRadius = cornerRadius

            // Subtle Key Drop Shadow for depth & tactile elevation (0.8dp offset)
            val showShadow = currentTheme.keyShadowEnabled
            if (showShadow) {
                val shadowColor = if (isLightBg) Color.argb(30, 0, 0, 0) else Color.argb(55, 0, 0, 0)
                keyShadowPaint.color = shadowColor
                keyShadowRect.set(keyRect.left, keyRect.top + 0.6f * density, keyRect.right, keyRect.bottom + 1.0f * density)
                canvas.drawRoundRect(keyShadowRect, drawRadius, drawRadius, keyShadowPaint)
            }

            // 1. Draw Key Background
            if (isEnter) {
                // Enter / Search Key: Restrained primary accent (#80BFFF / #0284C7)
                val enterBase = currentTheme.accentColor
                val enterFill = if (key.pressed) blendColors(enterBase, Color.BLACK, 0.15f) else enterBase
                keyPaint.color = if (effectiveKeyOpacity < 1.0f) adjustAlpha(enterFill, effectiveKeyOpacity) else enterFill
                canvas.drawRoundRect(keyRect, drawRadius, drawRadius, keyPaint)
            } else if (isSpace) {
                // Spacebar: Clean key surface (accent during cursor drag)
                val spaceColor = if (isCursorDragActive) {
                    currentTheme.accentColor
                } else if (key.pressed) {
                    currentTheme.keyPressedColor ?: blendColors(currentTheme.keyBgColor, Color.WHITE, 0.15f)
                } else {
                    currentTheme.keyBgColor
                }
                keyPaint.color = if (effectiveKeyOpacity < 1.0f) adjustAlpha(spaceColor, effectiveKeyOpacity) else spaceColor
                canvas.drawRoundRect(keyRect, drawRadius, drawRadius, keyPaint)
            } else if (isShift && (isShiftLocked || isShifted)) {
                // Active Shift Key highlight (refined, cohesive surface matching fnBase with subtle 12% accent lift)
                val fnBase = currentTheme.functionKeyColor ?: blendColors(currentTheme.keyboardBgColor, currentTheme.keyBgColor, 0.5f)
                val shiftHighlight = blendColors(fnBase, currentTheme.accentColor, 0.12f)
                val shiftFill = if (key.pressed) blendColors(shiftHighlight, Color.WHITE, 0.20f) else shiftHighlight
                keyPaint.color = if (effectiveKeyOpacity < 1.0f) adjustAlpha(shiftFill, effectiveKeyOpacity) else shiftFill
                canvas.drawRoundRect(keyRect, drawRadius, drawRadius, keyPaint)
            } else if (isFunctionKey) {
                // Function Keys (Shift, Backspace, ?123, 1234, =<, Globe): Refined dark surface (#222731 / #ECEEF2)
                val fnBase = currentTheme.functionKeyColor ?: blendColors(currentTheme.keyboardBgColor, currentTheme.keyBgColor, 0.5f)
                val fnFill = if (key.pressed) (currentTheme.keyPressedColor ?: blendColors(fnBase, Color.WHITE, 0.20f)) else fnBase
                keyPaint.color = if (effectiveKeyOpacity < 1.0f) adjustAlpha(fnFill, effectiveKeyOpacity) else fnFill
                canvas.drawRoundRect(keyRect, drawRadius, drawRadius, keyPaint)
            } else {
                // Alphabet Keys: Soft rounded rectangular surface (#292D36 / #FFFFFF)
                val letterBase = currentTheme.keyBgColor
                val letterFill = if (key.pressed) (currentTheme.keyPressedColor ?: blendColors(letterBase, Color.WHITE, 0.15f)) else letterBase
                keyPaint.color = if (effectiveKeyOpacity < 1.0f) adjustAlpha(letterFill, effectiveKeyOpacity) else letterFill
                canvas.drawRoundRect(keyRect, drawRadius, drawRadius, keyPaint)
            }

            // Subtle border outline only if explicitly enabled (Key borders: ON)
            if (bordersActive) {
                val borderColor = if (isLightBg) Color.argb(25, 0, 0, 0) else Color.argb(25, 255, 255, 255)
                borderPaint.color = borderColor
                canvas.drawRoundRect(keyRect, drawRadius, drawRadius, borderPaint)
            }

            // Text / Icon styling: San Francisco & Roboto style clean typography
            val primaryTextColor = currentTheme.keyTextColor
            val secondaryTextColor = currentTheme.toolbarTextColor
                ?: if (isPhotoTheme || isLightBg) adjustAlpha(primaryTextColor, 0.75f) else Color.parseColor("#929AA8")

            if (currentTheme.textShadowEnabled) {
                val shadowColor = if (isColorLight(primaryTextColor)) Color.argb(180, 0, 0, 0) else Color.argb(180, 255, 255, 255)
                textPaint.setShadowLayer(3f * density, 0f, 1.5f * density, shadowColor)
            } else {
                textPaint.clearShadowLayer()
            }
            textPaint.typeface = if (isPhotoTheme) boldTypeface else regularTypeface

            when {
                isShift -> {
                    val icon = if (isShiftLocked) iconShiftLocked else iconShift
                    val iconTint = if (isShiftLocked || isShifted) currentTheme.accentColor else primaryTextColor
                    drawTintedIcon(canvas, icon, keyRect, iconTint)
                }

                isDelete -> {
                    drawTintedIcon(canvas, iconDelete, keyRect, primaryTextColor)
                }

                isEnter -> {
                    val effectiveIconType = if (isActionSearch) EnterIconType.SEARCH else enterIconType
                    val icon = when (effectiveIconType) {
                        EnterIconType.SEND -> iconSend ?: iconEnter
                        EnterIconType.SEARCH -> iconSearch ?: iconEnter
                        EnterIconType.DONE -> iconDone ?: iconEnter
                        EnterIconType.NEXT -> iconNext ?: iconEnter
                        EnterIconType.ENTER -> iconEnter
                    }
                    val enterTint = if (isColorLight(currentTheme.accentColor)) Color.parseColor("#17191F") else Color.WHITE
                    drawTintedIcon(canvas, icon, keyRect, enterTint)
                }

                isGlobe -> {
                    drawTintedIcon(canvas, iconGlobe, keyRect, primaryTextColor)
                }

                isEmojiKey -> {
                    textPaint.color = primaryTextColor
                    textPaint.textSize = key.height * 0.38f
                    drawCenteredText(canvas, "😃", keyRect, textPaint)
                }

                isNumPadKey -> {
                    textPaint.color = primaryTextColor
                    textPaint.textSize = key.height * 0.28f
                    textPaint.typeface = boldTypeface
                    drawCenteredText(canvas, "1234", keyRect, textPaint)
                }

                isSpace -> {
                    if (isCursorDragActive) {
                        textPaint.color = Color.WHITE
                        textPaint.textSize = key.height * 0.30f
                        textPaint.typeface = boldTypeface
                        drawCenteredText(canvas, "◀   Cursor   ▶", keyRect, textPaint)
                    } else {
                        textPaint.color = secondaryTextColor
                        textPaint.textSize = key.height * 0.26f
                        val label = if (spaceLabel.isNotBlank()) spaceLabel else "English"
                        drawCenteredText(canvas, label, keyRect, textPaint)
                    }
                }

                key.label != null -> {
                    var label = key.label.toString()
                    if (isShifted && label.length == 1 && label[0].isLetter()) {
                        label = label.uppercase()
                    } else if (!isShifted && label.length == 1 && label[0].isLetter()) {
                        label = label.lowercase()
                    }

                    textPaint.color = primaryTextColor
                    val textSize = if (label.length > 1) key.height * 0.30f else key.height * 0.40f
                    textPaint.textSize = textSize
                    drawCenteredText(canvas, label, keyRect, textPaint)

                    // Secondary character hint at top right (subtle muted grey #929AA8)
                    val secondary = getSecondaryCharacterForKey(key)
                    if (secondary != null && !isShifted) {
                        secTextPaint.textSize = key.height * 0.20f
                        secTextPaint.color = adjustAlpha(secondaryTextColor, 0.65f)
                        val secCode = secondary.code
                        val secStr = if (secCode in 0..127) secondaryStringCache[secCode] else secondary.toString()
                        canvas.drawText(
                            secStr,
                            keyRect.right - 4f * density,
                            keyRect.top + key.height * 0.26f,
                            secTextPaint
                        )
                    }
                }

                key.icon != null -> {
                    drawTintedIcon(canvas, key.icon, keyRect, primaryTextColor)
                }
            }
        }

        // Draw glowing swipe gesture trail
        if (isSwiping && swipeVisitedKeys.isNotEmpty()) {
            canvas.drawPath(swipePath, swipePaint)
        }
    }

    private fun drawCenteredText(canvas: Canvas, text: String, rect: RectF, paint: Paint) {
        val x = rect.centerX()
        val y = if (text.length == 1 && text[0].isLetter()) {
            // Anchor all letters to a unified typographic baseline using reference character "x" / "X"
            // Prevents descenders (in g, y, j, p, q) from jumping above the row baseline!
            val refChar = if (text[0].isUpperCase()) "X" else "x"
            paint.getTextBounds(refChar, 0, 1, textBounds)
            rect.centerY() - textBounds.exactCenterY()
        } else {
            paint.getTextBounds(text, 0, text.length, textBounds)
            rect.centerY() - textBounds.exactCenterY()
        }
        canvas.drawText(text, x, y, paint)
    }

    private fun drawTintedIcon(canvas: Canvas, drawable: Drawable?, rect: RectF, tintColor: Int) {
        if (drawable == null) return
        val iconSize = (rect.height() * 0.42f).toInt()
        val left = (rect.centerX() - iconSize / 2).toInt()
        val top = (rect.centerY() - iconSize / 2).toInt()
        val right = left + iconSize
        val bottom = top + iconSize

        val d = drawable.mutate()
        d.setBounds(left, top, right, bottom)
        d.setTint(tintColor)
        d.draw(canvas)
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)
        return Color.argb(alpha, red, green, blue)
    }

    private fun blendColors(color1: Int, color2: Int, ratio: Float): Int {
        val inverseRatio = 1f - ratio
        val a = (Color.alpha(color1) * inverseRatio) + (Color.alpha(color2) * ratio)
        val r = (Color.red(color1) * inverseRatio) + (Color.red(color2) * ratio)
        val g = (Color.green(color1) * inverseRatio) + (Color.green(color2) * ratio)
        val b = (Color.blue(color1) * inverseRatio) + (Color.blue(color2) * ratio)
        return Color.argb(a.toInt(), r.toInt(), g.toInt(), b.toInt())
    }

    private fun isColorLight(color: Int): Boolean {
        val darkness = 1 - (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255
        return darkness < 0.5
    }
}
