package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.LiveSessionState
import com.example.data.LiveStatus
import com.example.data.VoiceSettings
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "OverlayController"

class OverlayController(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onToggleMute: () -> Unit,
    private val onToggleCaptions: () -> Unit,
    private val onStopSession: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density

    private var pillView: View? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var captionView: View? = null
    private var captionParams: WindowManager.LayoutParams? = null

    private var statusDot: View? = null
    private var statusLabel: TextView? = null
    private var pauseBtn: ImageButton? = null
    private var muteBtn: ImageButton? = null
    private var captionBtn: ImageButton? = null

    private var captionCardBg: GradientDrawable? = null
    private var langBadge: TextView? = null
    private var originalTextView: TextView? = null
    private var hindiTextView: TextView? = null
    private var captionStatusHint: TextView? = null

    private var devanagariTypeface: Typeface? = null
    private var uiTypeface: Typeface? = null
    private var monoTypeface: Typeface? = null

    private var currentSettings = VoiceSettings()
    private var currentState = LiveSessionState()

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private fun loadTypefaces() {
        if (devanagariTypeface == null) {
            devanagariTypeface = ResourcesCompat.getFont(context, R.font.noto_sans_devanagari)
        }
        if (uiTypeface == null) {
            uiTypeface = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
        }
        if (monoTypeface == null) {
            monoTypeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono)
        }
    }

    fun canShowOverlay(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    fun show() {
        if (!canShowOverlay()) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW not granted; skipping floating overlay.")
            return
        }
        loadTypefaces()
        if (pillView == null) {
            createPillOverlay()
        }
        if (captionView == null) {
            createCaptionOverlay()
        }
        render(currentState, currentSettings)
    }

    fun hide() {
        removeViewSafe(pillView)
        removeViewSafe(captionView)
        pillView = null
        captionView = null
        pillParams = null
        captionParams = null
    }

    private fun removeViewSafe(view: View?) {
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {
                Log.w(TAG, "Error removing overlay view", e)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createPillOverlay() {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(Color.parseColor("#E6141821"))
            setStroke(dp(1), Color.parseColor("#44FF8F33"))
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            elevation = dp(10).toFloat()
            setPadding(dp(12), dp(2), dp(6), dp(2))
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF8F33"))
            }
        }
        statusDot = dot

        val statusTv = TextView(context).apply {
            text = "LIVE"
            setTextColor(Color.parseColor("#F7F5F2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoTypeface ?: Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
        }
        statusLabel = statusTv

        fun makeIconButton(iconRes: Int, desc: String, tintHex: String, onClick: () -> Unit): ImageButton {
            return ImageButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
                setImageResource(iconRes)
                setColorFilter(Color.parseColor(tintHex))
                background = null
                contentDescription = desc
                setOnClickListener { onClick() }
            }
        }

        val pauseButton = makeIconButton(
            android.R.drawable.ic_media_pause,
            "Pause live dubbing",
            "#F7F5F2",
            onTogglePause
        )
        pauseBtn = pauseButton

        val muteButton = makeIconButton(
            android.R.drawable.ic_lock_silent_mode_off,
            "Toggle Hindi dubbing voice",
            "#2DD4BF",
            onToggleMute
        )
        muteBtn = muteButton

        val captionsButton = makeIconButton(
            android.R.drawable.ic_menu_info_details,
            "Toggle floating Hindi captions",
            "#FF8F33",
            onToggleCaptions
        )
        captionBtn = captionsButton

        val stopButton = makeIconButton(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Stop live dubbing session",
            "#EF4444",
            onStopSession
        )

        root.addView(dot)
        root.addView(statusTv)
        root.addView(pauseButton)
        root.addView(muteButton)
        root.addView(captionsButton)
        root.addView(stopButton)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(96)
        }

        // Smooth drag anywhere on the pill container (without swallowing button taps)
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).roundToInt()
                    val dy = (event.rawY - touchY).roundToInt()
                    if (abs(dx) > 4 || abs(dy) > 4) {
                        params.x = (initialX + dx).coerceAtLeast(0)
                        params.y = (initialY + dy).coerceAtLeast(0)
                        try {
                            windowManager.updateViewLayout(root, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(root, params)
            pillView = root
            pillParams = params
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add floating pill overlay", e)
        }
    }

    private fun createCaptionOverlay() {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(Color.argb((0.88f * 255).toInt(), 11, 13, 18))
            setStroke(dp(1), Color.parseColor("#44FF8F33"))
        }
        captionCardBg = bg

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            elevation = dp(12).toFloat()
            setPadding(dp(16), dp(12), dp(16), dp(14))
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }

        val badge = TextView(context).apply {
            text = "AUTO → HI"
            setTextColor(Color.parseColor("#1D0D00"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = monoTypeface ?: Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#FF8F33"))
            }
            setPadding(dp(8), dp(3), dp(8), dp(3))
        }
        langBadge = badge

        val hint = TextView(context).apply {
            text = "Listening…"
            setTextColor(Color.parseColor("#2DD4BF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoTypeface ?: Typeface.DEFAULT
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(10)
            }
        }
        captionStatusHint = hint

        headerRow.addView(badge)
        headerRow.addView(hint)

        val origTv = TextView(context).apply {
            text = ""
            setTextColor(Color.parseColor("#B5BECE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = uiTypeface ?: Typeface.DEFAULT
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(4)
            }
        }
        originalTextView = origTv

        val hindiTv = TextView(context).apply {
            text = "ऑडियो सुन रहे हैं… हिंदी कैप्शन यहाँ दिखेंगे।"
            setTextColor(Color.parseColor("#F7F5F2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = devanagariTypeface ?: Typeface.DEFAULT
            setLineSpacing(dp(4).toFloat(), 1.1f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
        }
        hindiTextView = hindiTv

        card.addView(headerRow)
        card.addView(origTv)
        card.addView(hindiTv)

        val screenWidth = context.resources.displayMetrics.widthPixels
        val cardWidth = (screenWidth - dp(32)).coerceAtMost(dp(520))

        val params = WindowManager.LayoutParams(
            cardWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(76)
        }

        try {
            windowManager.addView(card, params)
            captionView = card
            captionParams = params
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add floating caption overlay", e)
        }
    }

    fun render(state: LiveSessionState, settings: VoiceSettings) {
        currentState = state
        currentSettings = settings

        val dotBg = statusDot?.background as? GradientDrawable
        when (state.status) {
            LiveStatus.SPEAKING -> {
                dotBg?.setColor(Color.parseColor("#FF8F33"))
                statusLabel?.text = "DUB"
                captionStatusHint?.text = "Speaking Hindi"
                captionStatusHint?.setTextColor(Color.parseColor("#FF8F33"))
            }
            LiveStatus.TRANSLATING -> {
                dotBg?.setColor(Color.parseColor("#FFB454"))
                statusLabel?.text = "AI"
                captionStatusHint?.text = "Translating…"
                captionStatusHint?.setTextColor(Color.parseColor("#FFB454"))
            }
            LiveStatus.LISTENING -> {
                dotBg?.setColor(Color.parseColor("#2DD4BF"))
                statusLabel?.text = "LIVE"
                captionStatusHint?.text = "Listening…"
                captionStatusHint?.setTextColor(Color.parseColor("#2DD4BF"))
            }
            LiveStatus.PAUSED -> {
                dotBg?.setColor(Color.parseColor("#A1AABC"))
                statusLabel?.text = "HOLD"
                captionStatusHint?.text = "Paused"
                captionStatusHint?.setTextColor(Color.parseColor("#A1AABC"))
            }
            LiveStatus.BLOCKED_OR_SILENT -> {
                dotBg?.setColor(Color.parseColor("#F59E0B"))
                statusLabel?.text = "MUTE"
                captionStatusHint?.text = "Silent / DRM app"
                captionStatusHint?.setTextColor(Color.parseColor("#F59E0B"))
            }
            LiveStatus.ERROR -> {
                dotBg?.setColor(Color.parseColor("#EF4444"))
                statusLabel?.text = "ERR"
                captionStatusHint?.text = state.errorMessage ?: "Error"
                captionStatusHint?.setTextColor(Color.parseColor("#EF4444"))
            }
            else -> {
                dotBg?.setColor(Color.parseColor("#2DD4BF"))
                statusLabel?.text = "LIVE"
                captionStatusHint?.text = "Starting…"
            }
        }

        pauseBtn?.setImageResource(
            if (state.isPaused) android.R.drawable.ic_media_play
            else android.R.drawable.ic_media_pause
        )
        muteBtn?.setColorFilter(
            Color.parseColor(if (settings.muteDubbingVoice) "#6F7A8F" else "#2DD4BF")
        )
        captionBtn?.setColorFilter(
            Color.parseColor(if (settings.showFloatingCaptions) "#FF8F33" else "#6F7A8F")
        )

        captionView?.visibility = if (settings.showFloatingCaptions) View.VISIBLE else View.GONE
        val alphaInt = (settings.captionOpacity.coerceIn(0.45f, 1.0f) * 255).roundToInt()
        captionCardBg?.setColor(Color.argb(alphaInt, 11, 13, 18))

        val code = state.detectedLanguageCode.ifBlank { "AUTO" }
        langBadge?.text = "$code → HI"

        if (state.latestOriginal.isNotBlank()) {
            originalTextView?.text = state.latestOriginal
            originalTextView?.visibility = View.VISIBLE
        } else {
            originalTextView?.visibility = View.GONE
        }

        hindiTextView?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * settings.captionFontScale)
        hindiTextView?.text = when {
            state.latestHindi.isNotBlank() -> state.latestHindi
            state.status == LiveStatus.BLOCKED_OR_SILENT ->
                "ऑडियो शांत है या इस ऐप द्वारा सुरक्षित (DRM) है।"
            state.status == LiveStatus.ERROR && !state.errorMessage.isNullOrBlank() ->
                state.errorMessage
            else -> "ऑडियो सुन रहे हैं… हिंदी कैप्शन यहाँ दिखेंगे।"
        }
    }
}
