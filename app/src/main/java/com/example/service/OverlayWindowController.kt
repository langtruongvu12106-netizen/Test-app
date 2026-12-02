package com.example.service

import android.annotation.SuppressLint
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.BubbleDefaultPosition
import com.example.data.model.OverlayFontOption
import com.example.data.model.ThemeMode
import com.example.data.model.TranslatedBlock
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationSessionState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class OverlayWindowController(
    private val context: Context,
    private val onBubblePrimaryTap: () -> Unit,
    private val onModeSelected: (TranslationMode) -> Unit,
    private val onTogglePause: () -> Unit,
    private val onClearTranslations: () -> Unit,
    private val onOpenApp: () -> Unit,
    private val onRegionConfirmed: (Rect) -> Unit,
    private val onRegionCancelled: () -> Unit
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val clipboardManager = context.getSystemService(ClipboardManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val googleSansTypeface: Typeface? = runCatching {
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
            ?: ResourcesCompat.getFont(context, R.font.be_vietnam_pro)
    }.getOrNull()

    private val monoTypeface: Typeface? = runCatching {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono)
    }.getOrNull()

    private var translationOverlayView: TranslationOverlayContainer? = null
    private var regionSelectionView: RegionSelectionView? = null
    private var bubbleContainer: FloatingBubbleLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var currentSettings: AppSettings = AppSettings()
    private var lastBlocks: List<TranslatedBlock> = emptyList()
    private var lastState: TranslationSessionState = TranslationSessionState.IDLE
    private var lastIsPaused: Boolean = false

    private val autoHideRunnable = Runnable {
        if (currentSettings.bubbleAutoHide) {
            bubbleContainer?.setDimmed(true)
        }
    }

    fun isDarkThemeResolved(settings: AppSettings = currentSettings): Boolean {
        return when (settings.themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> {
                val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                mask == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun isEnglishUi(settings: AppSettings = currentSettings): Boolean {
        return when (settings.appLanguage) {
            AppLanguage.EN -> true
            AppLanguage.VI -> false
            AppLanguage.SYSTEM -> {
                val lang = context.resources.configuration.locales[0].language
                !lang.equals("vi", ignoreCase = true)
            }
        }
    }

    fun applySettings(settings: AppSettings) {
        val oldPos = currentSettings.bubbleDefaultPosition
        val oldSize = currentSettings.bubbleSize
        currentSettings = settings

        bubbleContainer?.let { bubble ->
            bubble.applyAppearance(
                settings = settings,
                isDark = isDarkThemeResolved(settings),
                isEnglish = isEnglishUi(settings)
            )
            val params = bubbleParams
            if (params != null && (oldPos != settings.bubbleDefaultPosition || oldSize != settings.bubbleSize)) {
                val (nx, ny) = computeDefaultBubblePosition(settings)
                params.x = nx
                params.y = ny
                runCatching { windowManager.updateViewLayout(bubble, params) }
            }
        }

        if (lastBlocks.isNotEmpty()) {
            translationOverlayView?.setData(
                blocks = lastBlocks,
                settings = settings,
                isDark = isDarkThemeResolved(settings),
                isEnglish = isEnglishUi(settings),
                typeface = resolveOverlayTypeface(settings.overlayFont)
            )
        }
        scheduleBubbleAutoHide()
    }

    fun showBubble() {
        if (bubbleContainer != null) return

        val (startX, startY) = computeDefaultBubblePosition(currentSettings)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        val view = FloatingBubbleLayout(context)
        view.applyAppearance(
            settings = currentSettings,
            isDark = isDarkThemeResolved(),
            isEnglish = isEnglishUi()
        )
        attachBubbleTouchAndActions(view, params)
        bubbleParams = params
        bubbleContainer = view
        runCatching { windowManager.addView(view, params) }
        scheduleBubbleAutoHide()
    }

    fun updateBubbleState(
        state: TranslationSessionState,
        mode: TranslationMode,
        blockCount: Int,
        isPaused: Boolean
    ) {
        lastState = state
        lastIsPaused = isPaused
        bubbleContainer?.updateVisualState(state, mode, blockCount, isPaused, isEnglishUi())
        scheduleBubbleAutoHide()
    }

    fun updateTranslations(blocks: List<TranslatedBlock>, settings: AppSettings) {
        currentSettings = settings
        lastBlocks = blocks
        if (blocks.isEmpty()) {
            removeTranslationOverlay()
            return
        }
        val view = translationOverlayView ?: createTranslationOverlay()
        view.setData(
            blocks = blocks,
            settings = settings,
            isDark = isDarkThemeResolved(settings),
            isEnglish = isEnglishUi(settings),
            typeface = resolveOverlayTypeface(settings.overlayFont)
        )
        view.visibility = View.VISIBLE
    }

    fun setTranslationOverlayTemporarilyHidden(hidden: Boolean) {
        translationOverlayView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    fun setBubbleTemporarilyHidden(hidden: Boolean) {
        bubbleContainer?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    fun removeTranslationOverlay() {
        lastBlocks = emptyList()
        translationOverlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        translationOverlayView = null
    }

    fun showRegionSelector() {
        if (regionSelectionView != null) return
        val params = createFullScreenOverlayParams()
        val view = RegionSelectionView(
            context = context,
            typeface = googleSansTypeface,
            isEnglish = isEnglishUi(),
            onConfirm = { rect ->
                hideRegionSelector()
                onRegionConfirmed(rect)
            },
            onCancel = {
                hideRegionSelector()
                onRegionCancelled()
            }
        )
        regionSelectionView = view
        runCatching { windowManager.addView(view, params) }
    }

    fun hideRegionSelector() {
        regionSelectionView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        regionSelectionView = null
    }

    fun destroyAll() {
        mainHandler.removeCallbacks(autoHideRunnable)
        hideRegionSelector()
        removeTranslationOverlay()
        bubbleContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        bubbleContainer = null
        bubbleParams = null
    }

    private fun createTranslationOverlay(): TranslationOverlayContainer {
        val params = createFullScreenOverlayParams()
        val view = TranslationOverlayContainer(context)
        translationOverlayView = view
        runCatching { windowManager.addView(view, params) }
        return view
    }

    private fun createFullScreenOverlayParams(): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun computeDefaultBubblePosition(settings: AppSettings): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        val bubblePx = dp(settings.bubbleSize.sizeDp + 18)
        val margin = dp(12)
        return when (settings.bubbleDefaultPosition) {
            BubbleDefaultPosition.RIGHT_MIDDLE ->
                (dm.widthPixels - bubblePx).coerceAtLeast(margin) to (dm.heightPixels * 0.42f).roundToInt()
            BubbleDefaultPosition.LEFT_MIDDLE ->
                margin to (dm.heightPixels * 0.42f).roundToInt()
            BubbleDefaultPosition.RIGHT_TOP ->
                (dm.widthPixels - bubblePx).coerceAtLeast(margin) to (dm.heightPixels * 0.16f).roundToInt()
            BubbleDefaultPosition.RIGHT_BOTTOM ->
                (dm.widthPixels - bubblePx).coerceAtLeast(margin) to (dm.heightPixels * 0.72f).roundToInt()
        }
    }

    private fun resolveOverlayTypeface(option: OverlayFontOption): Typeface? = when (option) {
        OverlayFontOption.GOOGLE_SANS -> googleSansTypeface
        OverlayFontOption.ROBOTO -> Typeface.SANS_SERIF
        OverlayFontOption.JETBRAINS_MONO -> monoTypeface ?: Typeface.MONOSPACE
    }

    private fun scheduleBubbleAutoHide() {
        mainHandler.removeCallbacks(autoHideRunnable)
        bubbleContainer?.setDimmed(false)
        if (currentSettings.bubbleAutoHide) {
            mainHandler.postDelayed(autoHideRunnable, 5000L)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubbleTouchAndActions(
        view: FloatingBubbleLayout,
        params: WindowManager.LayoutParams
    ) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        view.mainBubbleButton.setOnTouchListener { _, event ->
            scheduleBubbleAutoHide()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).roundToInt()
                    val dy = (event.rawY - initialTouchY).roundToInt()
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val metrics = context.resources.displayMetrics
                        params.x = (initialX + dx).coerceIn(0, (metrics.widthPixels - view.width).coerceAtLeast(0))
                        params.y = (initialY + dy).coerceIn(
                            dp(24),
                            (metrics.heightPixels - view.height - dp(24)).coerceAtLeast(dp(24))
                        )
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        onBubblePrimaryTap()
                    } else if (currentSettings.bubbleSnapToEdge) {
                        snapBubbleToEdge(view, params)
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun snapBubbleToEdge(view: View, params: WindowManager.LayoutParams) {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val margin = dp(10)
        val center = params.x + view.width / 2
        val targetX = if (center < screenWidth / 2) {
            margin
        } else {
            (screenWidth - view.width - margin).coerceAtLeast(margin)
        }
        ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 210L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun copyText(text: String, isEnglish: Boolean) {
        clipboardManager?.setPrimaryClip(ClipData.newPlainText("ScreenTrans", text))
        Toast.makeText(
            context,
            if (isEnglish) "Copied to clipboard" else "Đã sao chép vào khay nhớ tạm",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).roundToInt()

    private inner class FloatingBubbleLayout(context: Context) : LinearLayout(context) {
        val mainBubbleButton: LensBubbleView
        private val menuColumn: LinearLayout
        private val toggleMenuButton: TextView
        private val modeBadge: TextView
        private val bubbleStack: FrameLayout
        private var isExpanded = false

        private val chipFullScreen: TextView
        private val chipRegion: TextView
        private val chipPause: TextView
        private val chipClear: TextView
        private val chipOpenApp: TextView

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL

            menuColumn = LinearLayout(context).apply {
                orientation = VERTICAL
                visibility = View.GONE
                setPadding(dp(10), dp(10), dp(10), dp(10))
            }

            fun makeChip(onClick: () -> Unit): TextView = TextView(context).apply {
                textSize = 13f
                typeface = googleSansTypeface ?: Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(9), dp(14), dp(9))
                minHeight = dp(42)
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener {
                    isExpanded = false
                    menuColumn.visibility = View.GONE
                    onClick()
                }
            }

            chipFullScreen = makeChip { onModeSelected(TranslationMode.ONCE) }
            chipRegion = makeChip { onModeSelected(TranslationMode.REGION) }
            chipPause = makeChip { onTogglePause() }
            chipClear = makeChip { onClearTranslations() }
            chipOpenApp = makeChip { onOpenApp() }

            menuColumn.addView(chipFullScreen)
            menuColumn.addView(chipRegion)
            menuColumn.addView(chipPause)
            menuColumn.addView(chipClear)
            menuColumn.addView(chipOpenApp)

            bubbleStack = FrameLayout(context)
            mainBubbleButton = LensBubbleView(context)
            val initSize = dp(56)
            bubbleStack.addView(mainBubbleButton, FrameLayout.LayoutParams(initSize, initSize))

            modeBadge = TextView(context).apply {
                text = "1x"
                textSize = 9f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(5), dp(1), dp(5), dp(1))
            }
            bubbleStack.addView(
                modeBadge,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                )
            )

            toggleMenuButton = TextView(context).apply {
                text = "≡"
                textSize = 14f
                gravity = Gravity.CENTER
                setOnClickListener {
                    scheduleBubbleAutoHide()
                    isExpanded = !isExpanded
                    menuColumn.visibility = if (isExpanded) View.VISIBLE else View.GONE
                }
            }
            val menuBtnSize = dp(24)
            bubbleStack.addView(
                toggleMenuButton,
                FrameLayout.LayoutParams(menuBtnSize, menuBtnSize, Gravity.BOTTOM or Gravity.END)
            )

            addView(menuColumn)
            addView(View(context).apply { layoutParams = LayoutParams(dp(6), 1) })
            addView(bubbleStack)
        }

        fun setDimmed(dimmed: Boolean) {
            val targetAlpha = if (dimmed && !isExpanded) 0.42f else currentSettings.bubbleOpacity
            animate().alpha(targetAlpha).setDuration(220L).start()
        }

        fun applyAppearance(settings: AppSettings, isDark: Boolean, isEnglish: Boolean) {
            alpha = settings.bubbleOpacity
            val sizePx = dp(settings.bubbleSize.sizeDp)
            mainBubbleButton.layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
            mainBubbleButton.applyTheme(isDark, settings.amoledBlack)

            val menuBg = if (isDark) {
                if (settings.amoledBlack) Color.argb(245, 8, 8, 10) else Color.argb(242, 26, 29, 36)
            } else {
                Color.argb(246, 255, 255, 255)
            }
            val strokeColor = if (isDark) Color.argb(120, 138, 180, 248) else Color.argb(120, 26, 115, 232)
            menuColumn.background = GradientDrawable().apply {
                setColor(menuBg)
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), strokeColor)
            }

            val primaryText = if (isDark) Color.parseColor("#8AB4F8") else Color.parseColor("#1A73E8")
            val secondaryText = if (isDark) Color.parseColor("#81C995") else Color.parseColor("#0F9D58")
            val warnText = if (isDark) Color.parseColor("#FDD663") else Color.parseColor("#E37400")
            val neutralText = if (isDark) Color.parseColor("#E8EAED") else Color.parseColor("#202124")
            val mutedText = if (isDark) Color.parseColor("#9AA0A6") else Color.parseColor("#5F6368")

            chipFullScreen.apply {
                text = if (isEnglish) "Translate screen" else "Dịch toàn màn hình"
                setTextColor(primaryText)
            }
            chipRegion.apply {
                text = if (isEnglish) "Select region" else "Chọn vùng"
                setTextColor(secondaryText)
            }
            chipPause.apply {
                text = when {
                    lastIsPaused && isEnglish -> "Resume continuous"
                    lastIsPaused -> "Tiếp tục dịch"
                    isEnglish -> "Pause / Continuous"
                    else -> "Tạm dừng / Liên tục"
                }
                setTextColor(warnText)
            }
            chipClear.apply {
                text = if (isEnglish) "Hide overlay" else "Ẩn bản dịch"
                setTextColor(neutralText)
            }
            chipOpenApp.apply {
                text = if (isEnglish) "Open ScreenTrans" else "Mở ứng dụng"
                setTextColor(mutedText)
            }

            modeBadge.apply {
                setTextColor(if (isDark) Color.BLACK else Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(if (isDark) Color.parseColor("#8AB4F8") else Color.parseColor("#1A73E8"))
                    cornerRadius = dp(8).toFloat()
                }
            }

            toggleMenuButton.apply {
                setTextColor(if (isDark) Color.WHITE else Color.parseColor("#202124"))
                background = GradientDrawable().apply {
                    setColor(if (isDark) Color.argb(235, 32, 36, 44) else Color.argb(240, 241, 243, 244))
                    shape = GradientDrawable.OVAL
                    setStroke(dp(1), strokeColor)
                }
            }
        }

        fun updateVisualState(
            state: TranslationSessionState,
            mode: TranslationMode,
            blockCount: Int,
            isPaused: Boolean,
            isEnglish: Boolean
        ) {
            mainBubbleButton.setSessionState(state)
            modeBadge.text = when {
                isPaused -> "II"
                state == TranslationSessionState.SHOWING_OVERLAY && blockCount > 0 -> "$blockCount"
                mode == TranslationMode.ONCE -> "1x"
                mode == TranslationMode.REGION -> "✂"
                else -> "∞"
            }
            chipPause.text = when {
                isPaused && isEnglish -> "Resume continuous"
                isPaused -> "Tiếp tục dịch"
                mode == TranslationMode.CONTINUOUS && !isPaused ->
                    if (isEnglish) "Pause continuous" else "Tạm dừng dịch"
                else -> if (isEnglish) "Continuous mode" else "Dịch liên tục"
            }
        }
    }

    private class LensBubbleView(context: Context) : View(context) {
        private var isDark = true
        private var isAmoled = false
        private var ringColor = Color.parseColor("#1A73E8")
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 2.5f
        }
        private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 2.1f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        fun applyTheme(dark: Boolean, amoled: Boolean) {
            isDark = dark
            isAmoled = amoled
            bgPaint.color = when {
                dark && amoled -> Color.BLACK
                dark -> Color.rgb(30, 34, 43)
                else -> Color.WHITE
            }
            invalidate()
        }

        fun setSessionState(state: TranslationSessionState) {
            ringColor = when (state) {
                TranslationSessionState.CAPTURING,
                TranslationSessionState.TRANSLATING -> Color.parseColor("#F9AB00")
                TranslationSessionState.SHOWING_OVERLAY -> Color.parseColor("#34A853")
                TranslationSessionState.PAUSED -> Color.parseColor("#9AA0A6")
                TranslationSessionState.ERROR -> Color.parseColor("#EA4335")
                else -> if (isDark) Color.parseColor("#8AB4F8") else Color.parseColor("#1A73E8")
            }
            ringPaint.color = ringColor
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = (min(width, height) / 2f) - ringPaint.strokeWidth
            canvas.drawCircle(cx, cy, radius, bgPaint)
            canvas.drawCircle(cx, cy, radius, ringPaint)

            val s = radius * 0.42f
            val baseGlyph = if (isDark) Color.WHITE else Color.parseColor("#202124")
            glyphPaint.color = baseGlyph
            canvas.drawLine(cx - s, cy - s * 0.55f, cx - s, cy - s, glyphPaint)
            canvas.drawLine(cx - s, cy - s, cx - s * 0.55f, cy - s, glyphPaint)
            canvas.drawLine(cx + s, cy + s * 0.55f, cx + s, cy + s, glyphPaint)
            canvas.drawLine(cx + s, cy + s, cx + s * 0.55f, cy + s, glyphPaint)

            glyphPaint.color = ringColor
            canvas.drawLine(cx - s * 0.55f, cy, cx + s * 0.55f, cy, glyphPaint)
            glyphPaint.color = baseGlyph
            canvas.drawLine(cx - s * 0.35f, cy - s * 0.38f, cx + s * 0.35f, cy - s * 0.38f, glyphPaint)
            canvas.drawLine(cx - s * 0.35f, cy + s * 0.38f, cx + s * 0.20f, cy + s * 0.38f, glyphPaint)
        }
    }

    /**
     * Interactive translation overlay:
     * - Draws translated blocks at exact screen coordinates with tilt & scaled font.
     * - Tapping any block opens a Material-You inspection card to view Original Text & Copy.
     */
    @SuppressLint("ClickableViewAccessibility")
    private inner class TranslationOverlayContainer(context: Context) : FrameLayout(context) {
        private val canvasView = BlocksCanvasView(context)
        private val closeAllBar: TextView
        private val inspectCard: LinearLayout
        private val inspectLangLabel: TextView
        private val inspectOriginalText: TextView
        private val inspectTranslatedText: TextView
        private val btnCopyOriginal: TextView
        private val btnCopyTranslated: TextView
        private val btnCloseInspect: TextView

        private var blocks: List<TranslatedBlock> = emptyList()
        private var selectedBlock: TranslatedBlock? = null
        private var isEnglish: Boolean = false
        private val locOnScreen = IntArray(2)

        init {
            addView(
                canvasView,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            )

            closeAllBar = TextView(context).apply {
                textSize = 12f
                typeface = googleSansTypeface ?: Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener { onClearTranslations() }
            }
            addView(
                closeAllBar,
                LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                ).apply { topMargin = dp(40) }
            )

            inspectCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                setPadding(dp(16), dp(14), dp(16), dp(14))
            }

            inspectLangLabel = TextView(context).apply {
                textSize = 11f
                typeface = monoTypeface ?: Typeface.MONOSPACE
            }
            inspectOriginalText = TextView(context).apply {
                textSize = 13f
                setPadding(0, dp(4), 0, dp(8))
            }
            inspectTranslatedText = TextView(context).apply {
                textSize = 15f
                typeface = googleSansTypeface ?: Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(12))
            }

            val actionRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            btnCopyOriginal = TextView(context).apply {
                textSize = 12f
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener {
                    selectedBlock?.let { copyText(it.originalText, isEnglish) }
                }
            }
            btnCopyTranslated = TextView(context).apply {
                textSize = 12f
                typeface = googleSansTypeface ?: Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener {
                    selectedBlock?.let { copyText(it.translatedText, isEnglish) }
                }
            }
            btnCloseInspect = TextView(context).apply {
                textSize = 12f
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener {
                    selectedBlock = null
                    inspectCard.visibility = View.GONE
                    canvasView.setHighlightedId(null)
                }
            }

            actionRow.addView(btnCopyOriginal)
            actionRow.addView(btnCopyTranslated)
            actionRow.addView(btnCloseInspect)

            inspectCard.addView(inspectLangLabel)
            inspectCard.addView(inspectOriginalText)
            inspectCard.addView(inspectTranslatedText)
            inspectCard.addView(actionRow)

            addView(
                inspectCard,
                LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
                ).apply {
                    leftMargin = dp(16)
                    rightMargin = dp(16)
                    bottomMargin = dp(28)
                }
            )

            canvasView.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    getLocationOnScreen(locOnScreen)
                    val screenX = event.x.roundToInt() + locOnScreen[0]
                    val screenY = event.y.roundToInt() + locOnScreen[1]
                    val hit = blocks.firstOrNull { block ->
                        val pad = dp(8)
                        screenX in (block.boundingBox.left - pad)..(block.boundingBox.right + pad) &&
                            screenY in (block.boundingBox.top - pad)..(block.boundingBox.bottom + pad)
                    }
                    if (hit != null) {
                        showInspectCard(hit)
                    } else if (inspectCard.visibility == View.VISIBLE) {
                        selectedBlock = null
                        inspectCard.visibility = View.GONE
                        canvasView.setHighlightedId(null)
                    }
                }
                true
            }
        }

        fun setData(
            blocks: List<TranslatedBlock>,
            settings: AppSettings,
            isDark: Boolean,
            isEnglish: Boolean,
            typeface: Typeface?
        ) {
            this.blocks = blocks
            this.isEnglish = isEnglish
            selectedBlock = null
            inspectCard.visibility = View.GONE

            canvasView.setData(blocks, settings.overlayOpacity, isDark, typeface)

            val pillBg = if (isDark) Color.argb(235, 30, 34, 43) else Color.argb(242, 255, 255, 255)
            val accent = if (isDark) Color.parseColor("#8AB4F8") else Color.parseColor("#1A73E8")
            closeAllBar.apply {
                text = if (isEnglish) "✕ Close overlay (${blocks.size})" else "✕ Ẩn lớp dịch (${blocks.size})"
                setTextColor(if (isDark) Color.WHITE else Color.parseColor("#202124"))
                background = GradientDrawable().apply {
                    setColor(pillBg)
                    cornerRadius = dp(20).toFloat()
                    setStroke(dp(1), accent)
                }
            }

            val cardBg = when {
                isDark && settings.amoledBlack -> Color.argb(248, 8, 8, 10)
                isDark -> Color.argb(246, 26, 29, 36)
                else -> Color.argb(250, 255, 255, 255)
            }
            inspectCard.background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), accent)
            }
            inspectLangLabel.setTextColor(accent)
            inspectOriginalText.setTextColor(if (isDark) Color.parseColor("#BDC1C6") else Color.parseColor("#5F6368"))
            inspectTranslatedText.setTextColor(if (isDark) Color.WHITE else Color.parseColor("#202124"))

            btnCopyOriginal.apply {
                text = if (isEnglish) "Copy original" else "Chép bản gốc"
                setTextColor(if (isDark) Color.parseColor("#BDC1C6") else Color.parseColor("#5F6368"))
            }
            btnCopyTranslated.apply {
                text = if (isEnglish) "Copy" else "Sao chép"
                setTextColor(if (isDark) Color.BLACK else Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(accent)
                    cornerRadius = dp(14).toFloat()
                }
            }
            btnCloseInspect.apply {
                text = if (isEnglish) "Close" else "Đóng"
                setTextColor(if (isDark) Color.parseColor("#F28B82") else Color.parseColor("#D93025"))
            }
        }

        private fun showInspectCard(block: TranslatedBlock) {
            selectedBlock = block
            canvasView.setHighlightedId(block.id)
            inspectLangLabel.text = "${block.detectedLanguageCode.uppercase()} • ${block.engineUsed}"
            inspectOriginalText.text = if (isEnglish) {
                "Original: ${block.originalText}"
            } else {
                "Bản gốc: ${block.originalText}"
            }
            inspectTranslatedText.text = block.translatedText
            inspectCard.visibility = View.VISIBLE
        }
    }

    private inner class BlocksCanvasView(context: Context) : View(context) {
        private var blocks: List<TranslatedBlock> = emptyList()
        private var overlayOpacity: Float = 0.90f
        private var highlightedId: String? = null
        private var isDark: Boolean = true

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 1f
        }
        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        private val tempRectF = RectF()
        private val locOnScreen = IntArray(2)

        fun setData(
            newBlocks: List<TranslatedBlock>,
            opacity: Float,
            dark: Boolean,
            typeface: Typeface?
        ) {
            blocks = newBlocks
            overlayOpacity = opacity.coerceIn(0.35f, 0.98f)
            isDark = dark
            textPaint.typeface = typeface ?: Typeface.DEFAULT
            invalidate()
        }

        fun setHighlightedId(id: String?) {
            highlightedId = id
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (blocks.isEmpty()) return

            getLocationOnScreen(locOnScreen)
            canvas.save()
            canvas.translate(-locOnScreen[0].toFloat(), -locOnScreen[1].toFloat())

            val density = context.resources.displayMetrics.density
            val padH = 6f * density
            val padV = 3f * density
            val radius = 10f * density
            val alphaInt = (overlayOpacity * 255f).roundToInt().coerceIn(85, 252)

            for (block in blocks) {
                val box = block.boundingBox
                if (box.width() < 10 || box.height() < 10) continue

                canvas.save()
                if (abs(block.tiltDegrees) > 1.5f) {
                    canvas.rotate(block.tiltDegrees, box.exactCenterX(), box.exactCenterY())
                }

                tempRectF.set(
                    box.left - padH,
                    box.top - padV,
                    box.right + padH,
                    box.bottom + padV
                )

                val bgRed = Color.red(block.backgroundColorArgb)
                val bgGreen = Color.green(block.backgroundColorArgb)
                val bgBlue = Color.blue(block.backgroundColorArgb)
                bgPaint.color = Color.argb(alphaInt, bgRed, bgGreen, bgBlue)
                canvas.drawRoundRect(tempRectF, radius, radius, bgPaint)

                val isSelected = block.id == highlightedId
                borderPaint.strokeWidth = (if (isSelected) 2f else 1f) * density
                borderPaint.color = if (isSelected) {
                    Color.parseColor("#34A853")
                } else if (isDark) {
                    Color.argb((alphaInt * 0.45f).roundToInt(), 138, 180, 248)
                } else {
                    Color.argb((alphaInt * 0.45f).roundToInt(), 26, 115, 232)
                }
                canvas.drawRoundRect(tempRectF, radius, radius, borderPaint)

                textPaint.color = block.textColorArgb
                val availableW = max(24, (tempRectF.width() - padH * 1.4f).roundToInt())
                val availableH = max(16, (tempRectF.height() - padV * 1.2f).roundToInt())

                val layout = buildFittedStaticLayout(
                    text = block.translatedText,
                    maxWidth = availableW,
                    maxHeight = availableH,
                    initialSizePx = block.estimatedTextSizePx,
                    density = density
                )

                val textStartX = tempRectF.left + padH * 0.7f
                val verticalOffset = ((tempRectF.height() - layout.height) / 2f).coerceAtLeast(padV * 0.4f)
                canvas.translate(textStartX, tempRectF.top + verticalOffset)
                layout.draw(canvas)
                canvas.restore()
            }

            canvas.restore()
        }

        private fun buildFittedStaticLayout(
            text: String,
            maxWidth: Int,
            maxHeight: Int,
            initialSizePx: Float,
            density: Float
        ): StaticLayout {
            val minPx = 9.5f * density
            val maxPx = 36f * density
            var sizePx = initialSizePx.coerceIn(minPx, maxPx)

            while (sizePx > minPx) {
                textPaint.textSize = sizePx
                val layout = StaticLayout.Builder
                    .obtain(text, 0, text.length, textPaint, maxWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.04f)
                    .setIncludePad(false)
                    .build()

                if (layout.height <= maxHeight + (4f * density)) {
                    return layout
                }
                sizePx *= 0.86f
            }

            textPaint.textSize = minPx
            return StaticLayout.Builder
                .obtain(text, 0, text.length, textPaint, maxWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.02f)
                .setIncludePad(false)
                .build()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private inner class RegionSelectionView(
        context: Context,
        private val typeface: Typeface?,
        private val isEnglish: Boolean,
        private val onConfirm: (Rect) -> Unit,
        private val onCancel: () -> Unit
    ) : FrameLayout(context) {

        private val scrimPaint = Paint().apply {
            color = Color.argb(135, 10, 14, 22)
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8AB4F8")
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 2.5f
        }
        private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 4f
            strokeCap = Paint.Cap.ROUND
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = context.resources.displayMetrics.density * 12f
            this.typeface = typeface ?: Typeface.DEFAULT_BOLD
        }
        private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 20, 24, 34)
        }

        private val selectionRect = Rect()
        private var dragStartX = 0f
        private var dragStartY = 0f
        private val locOnScreen = IntArray(2)
        private val controlsBar: LinearLayout

        init {
            setWillNotDraw(false)
            val dm = context.resources.displayMetrics
            selectionRect.set(
                (dm.widthPixels * 0.14f).roundToInt(),
                (dm.heightPixels * 0.30f).roundToInt(),
                (dm.widthPixels * 0.86f).roundToInt(),
                (dm.heightPixels * 0.56f).roundToInt()
            )

            controlsBar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.argb(242, 24, 28, 36))
                    cornerRadius = dp(24).toFloat()
                    setStroke(dp(1), Color.argb(140, 138, 180, 248))
                }
            }

            val cancelBtn = TextView(context).apply {
                text = if (isEnglish) "Cancel" else "Hủy"
                setTextColor(Color.parseColor("#F28B82"))
                textSize = 14f
                this.typeface = this@RegionSelectionView.typeface ?: Typeface.DEFAULT_BOLD
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener { onCancel() }
            }

            val confirmBtn = TextView(context).apply {
                text = if (isEnglish) "Translate region" else "Dịch vùng này"
                setTextColor(Color.WHITE)
                textSize = 14f
                this.typeface = this@RegionSelectionView.typeface ?: Typeface.DEFAULT_BOLD
                setPadding(dp(18), dp(10), dp(18), dp(10))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1A73E8"))
                    cornerRadius = dp(18).toFloat()
                }
                setOnClickListener {
                    getLocationOnScreen(locOnScreen)
                    val screenRect = Rect(
                        selectionRect.left + locOnScreen[0],
                        selectionRect.top + locOnScreen[1],
                        selectionRect.right + locOnScreen[0],
                        selectionRect.bottom + locOnScreen[1]
                    )
                    onConfirm(screenRect)
                }
            }

            controlsBar.addView(cancelBtn)
            controlsBar.addView(confirmBtn)

            addView(
                controlsBar,
                LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                ).apply { bottomMargin = dp(48) }
            )
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = event.x
                    dragStartY = event.y
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    val left = min(dragStartX, event.x).roundToInt().coerceIn(0, width)
                    val top = min(dragStartY, event.y).roundToInt().coerceIn(0, height)
                    val right = max(dragStartX, event.x).roundToInt().coerceIn(0, width)
                    val bottom = max(dragStartY, event.y).roundToInt().coerceIn(0, height)
                    if (right - left >= dp(24) && bottom - top >= dp(24)) {
                        selectionRect.set(left, top, right, bottom)
                        invalidate()
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val r = selectionRect

            canvas.drawRect(0f, 0f, w, r.top.toFloat(), scrimPaint)
            canvas.drawRect(0f, r.bottom.toFloat(), w, h, scrimPaint)
            canvas.drawRect(0f, r.top.toFloat(), r.left.toFloat(), r.bottom.toFloat(), scrimPaint)
            canvas.drawRect(r.right.toFloat(), r.top.toFloat(), w, r.bottom.toFloat(), scrimPaint)

            val rf = RectF(r)
            canvas.drawRect(rf, borderPaint)

            val cornerLen = dp(18).toFloat()
            canvas.drawLine(rf.left, rf.top, rf.left + cornerLen, rf.top, handlePaint)
            canvas.drawLine(rf.left, rf.top, rf.left, rf.top + cornerLen, handlePaint)
            canvas.drawLine(rf.right - cornerLen, rf.top, rf.right, rf.top, handlePaint)
            canvas.drawLine(rf.right, rf.top, rf.right, rf.top + cornerLen, handlePaint)
            canvas.drawLine(rf.left, rf.bottom - cornerLen, rf.left, rf.bottom, handlePaint)
            canvas.drawLine(rf.left, rf.bottom, rf.left + cornerLen, rf.bottom, handlePaint)
            canvas.drawLine(rf.right - cornerLen, rf.bottom, rf.right, rf.bottom, handlePaint)
            canvas.drawLine(rf.right, rf.bottom - cornerLen, rf.right, rf.bottom, handlePaint)

            val infoText = if (isEnglish) {
                "Drag to select • ${r.width()}×${r.height()} px"
            } else {
                "Kéo để chọn vùng • ${r.width()}×${r.height()} px"
            }
            val textW = labelPaint.measureText(infoText)
            val badgeTop = (rf.top - dp(34)).coerceAtLeast(dp(36).toFloat())
            val badgeRect = RectF(rf.left, badgeTop, rf.left + textW + dp(20), badgeTop + dp(26))
            canvas.drawRoundRect(badgeRect, dp(10).toFloat(), dp(10).toFloat(), labelBgPaint)
            canvas.drawText(infoText, badgeRect.left + dp(10), badgeRect.bottom - dp(8), labelPaint)
        }
    }
}
