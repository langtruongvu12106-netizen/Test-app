package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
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
import androidx.core.content.res.ResourcesCompat
import com.example.R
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
    private val onClearTranslations: () -> Unit,
    private val onOpenApp: () -> Unit,
    private val onRegionConfirmed: (Rect) -> Unit,
    private val onRegionCancelled: () -> Unit
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val customTypeface: Typeface? = runCatching {
        ResourcesCompat.getFont(context, R.font.be_vietnam_pro)
    }.getOrNull()

    private var translationOverlayView: TranslationOverlayView? = null
    private var regionSelectionView: RegionSelectionView? = null
    private var bubbleContainer: FloatingBubbleLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var currentOpacity: Float = 0.88f

    fun showBubble() {
        if (bubbleContainer != null) return

        val metrics = context.resources.displayMetrics
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (metrics.widthPixels - dp(72)).coerceAtLeast(0)
            y = (metrics.heightPixels * 0.38f).roundToInt()
        }

        val view = FloatingBubbleLayout(context)
        attachBubbleTouchAndActions(view, params)
        bubbleParams = params
        bubbleContainer = view
        runCatching { windowManager.addView(view, params) }
    }

    fun updateBubbleState(
        state: TranslationSessionState,
        mode: TranslationMode,
        blockCount: Int
    ) {
        bubbleContainer?.updateVisualState(state, mode, blockCount)
    }

    fun updateTranslations(blocks: List<TranslatedBlock>, opacity: Float) {
        currentOpacity = opacity
        if (blocks.isEmpty()) {
            removeTranslationOverlay()
            return
        }
        val view = translationOverlayView ?: createTranslationOverlay()
        view.setData(blocks, opacity)
        view.visibility = View.VISIBLE
    }

    fun setTranslationOverlayTemporarilyHidden(hidden: Boolean) {
        translationOverlayView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    fun setBubbleTemporarilyHidden(hidden: Boolean) {
        bubbleContainer?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    fun removeTranslationOverlay() {
        translationOverlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        translationOverlayView = null
    }

    fun showRegionSelector() {
        if (regionSelectionView != null) return
        val params = createFullScreenOverlayParams(touchable = true)
        val view = RegionSelectionView(
            context = context,
            typeface = customTypeface,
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
        hideRegionSelector()
        removeTranslationOverlay()
        bubbleContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        bubbleContainer = null
        bubbleParams = null
    }

    private fun createTranslationOverlay(): TranslationOverlayView {
        val params = createFullScreenOverlayParams(touchable = false)
        val view = TranslationOverlayView(context, customTypeface)
        translationOverlayView = view
        runCatching { windowManager.addView(view, params) }
        return view
    }

    private fun createFullScreenOverlayParams(touchable: Boolean): WindowManager.LayoutParams {
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val flags = if (touchable) {
            baseFlags
        } else {
            baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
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
                        params.y = (initialY + dy).coerceIn(dp(24), (metrics.heightPixels - view.height - dp(24)).coerceAtLeast(dp(24)))
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        onBubblePrimaryTap()
                    } else {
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
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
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
        private var isExpanded = false

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL

            menuColumn = LinearLayout(context).apply {
                orientation = VERTICAL
                visibility = View.GONE
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.argb(238, 15, 23, 42))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), Color.argb(120, 34, 211, 238))
                }
            }

            fun addMenuChip(label: String, accent: Int, onClick: () -> Unit) {
                val chip = TextView(context).apply {
                    text = label
                    setTextColor(accent)
                    textSize = 12f
                    typeface = customTypeface ?: Typeface.DEFAULT_BOLD
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    minHeight = dp(40)
                    gravity = Gravity.CENTER_VERTICAL
                    setOnClickListener {
                        isExpanded = false
                        menuColumn.visibility = View.GONE
                        onClick()
                    }
                }
                menuColumn.addView(chip)
            }

            addMenuChip("Dịch toàn màn", Color.parseColor("#22D3EE")) {
                onModeSelected(TranslationMode.ONCE)
            }
            addMenuChip("Chọn vùng", Color.parseColor("#34D399")) {
                onModeSelected(TranslationMode.REGION)
            }
            addMenuChip("Dịch liên tục", Color.parseColor("#FBBF24")) {
                onModeSelected(TranslationMode.CONTINUOUS)
            }
            addMenuChip("Ẩn bản dịch", Color.parseColor("#E2E8F0")) {
                onClearTranslations()
            }
            addMenuChip("Mở cài đặt", Color.parseColor("#94A3B8")) {
                onOpenApp()
            }

            val bubbleStack = FrameLayout(context)
            mainBubbleButton = LensBubbleView(context)
            val bubbleSize = dp(56)
            bubbleStack.addView(mainBubbleButton, FrameLayout.LayoutParams(bubbleSize, bubbleSize))

            modeBadge = TextView(context).apply {
                text = "1x"
                setTextColor(Color.parseColor("#070D19"))
                textSize = 9f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(5), dp(1), dp(5), dp(1))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.parseColor("#22D3EE"))
                    cornerRadius = dp(8).toFloat()
                }
            }
            val badgeLp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            )
            bubbleStack.addView(modeBadge, badgeLp)

            toggleMenuButton = TextView(context).apply {
                text = "≡"
                setTextColor(Color.WHITE)
                textSize = 14f
                gravity = Gravity.CENTER
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.argb(230, 30, 41, 59))
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setStroke(dp(1), Color.argb(140, 148, 163, 184))
                }
                setOnClickListener {
                    isExpanded = !isExpanded
                    menuColumn.visibility = if (isExpanded) View.VISIBLE else View.GONE
                }
            }
            val menuBtnSize = dp(24)
            val toggleLp = FrameLayout.LayoutParams(menuBtnSize, menuBtnSize, Gravity.BOTTOM or Gravity.END)
            bubbleStack.addView(toggleMenuButton, toggleLp)

            addView(menuColumn)
            val spacer = View(context).apply {
                layoutParams = LayoutParams(dp(6), 1)
            }
            addView(spacer)
            addView(bubbleStack)
        }

        fun updateVisualState(
            state: TranslationSessionState,
            mode: TranslationMode,
            blockCount: Int
        ) {
            mainBubbleButton.setSessionState(state)
            modeBadge.text = when {
                state == TranslationSessionState.SHOWING_OVERLAY && blockCount > 0 -> "$blockCount"
                mode == TranslationMode.ONCE -> "1x"
                mode == TranslationMode.REGION -> "✂"
                else -> "∞"
            }
        }
    }

    private class LensBubbleView(context: Context) : View(context) {
        private var ringColor = Color.parseColor("#22D3EE")
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 15, 23, 42)
            style = Paint.Style.FILL
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ringColor
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 2.5f
        }
        private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 2.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        fun setSessionState(state: TranslationSessionState) {
            ringColor = when (state) {
                TranslationSessionState.CAPTURING,
                TranslationSessionState.TRANSLATING -> Color.parseColor("#FBBF24")
                TranslationSessionState.SHOWING_OVERLAY -> Color.parseColor("#34D399")
                TranslationSessionState.ERROR -> Color.parseColor("#FB7185")
                else -> Color.parseColor("#22D3EE")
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

            // Draw minimalist optical scan frame + "A/文" glyph lines
            val s = radius * 0.42f
            glyphPaint.color = Color.WHITE
            // Top-left & bottom-right viewfinders
            canvas.drawLine(cx - s, cy - s * 0.55f, cx - s, cy - s, glyphPaint)
            canvas.drawLine(cx - s, cy - s, cx - s * 0.55f, cy - s, glyphPaint)
            canvas.drawLine(cx + s, cy + s * 0.55f, cx + s, cy + s, glyphPaint)
            canvas.drawLine(cx + s, cy + s, cx + s * 0.55f, cy + s, glyphPaint)

            // Central translation scan bar
            glyphPaint.color = ringColor
            canvas.drawLine(cx - s * 0.55f, cy, cx + s * 0.55f, cy, glyphPaint)
            glyphPaint.color = Color.WHITE
            canvas.drawLine(cx - s * 0.35f, cy - s * 0.38f, cx + s * 0.35f, cy - s * 0.38f, glyphPaint)
            canvas.drawLine(cx - s * 0.35f, cy + s * 0.38f, cx + s * 0.20f, cy + s * 0.38f, glyphPaint)
        }
    }

    private inner class TranslationOverlayView(
        context: Context,
        private val customTypeface: Typeface?
    ) : View(context) {

        private var blocks: List<TranslatedBlock> = emptyList()
        private var overlayOpacity: Float = 0.88f

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 1f
        }
        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = customTypeface ?: Typeface.DEFAULT
        }
        private val tempRectF = RectF()
        private val locOnScreen = IntArray(2)

        fun setData(newBlocks: List<TranslatedBlock>, opacity: Float) {
            blocks = newBlocks
            overlayOpacity = opacity.coerceIn(0.35f, 0.98f)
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
            val radius = 7f * density
            val alphaInt = (overlayOpacity * 255f).roundToInt().coerceIn(80, 252)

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

                borderPaint.color = Color.argb((alphaInt * 0.45f).roundToInt(), 34, 211, 238)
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
                val verticalOffset = ((tempRectF.height() - layout.height) / 2f).coerceAtLeast(padV * 0.5f)
                val textStartY = tempRectF.top + verticalOffset

                canvas.translate(textStartX, textStartY)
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
            val minPx = 10f * density
            val maxPx = 32f * density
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
        private val onConfirm: (Rect) -> Unit,
        private val onCancel: () -> Unit
    ) : FrameLayout(context) {

        private val scrimPaint = Paint().apply {
            color = Color.argb(135, 7, 13, 25)
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22D3EE")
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
            color = Color.argb(220, 15, 23, 42)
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
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.argb(240, 15, 23, 42))
                    cornerRadius = dp(24).toFloat()
                    setStroke(dp(1), Color.argb(130, 34, 211, 238))
                }
            }

            val cancelBtn = TextView(context).apply {
                text = "Hủy"
                setTextColor(Color.parseColor("#FDA4AF"))
                textSize = 14f
                this.typeface = this@RegionSelectionView.typeface ?: Typeface.DEFAULT_BOLD
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener { onCancel() }
            }

            val confirmBtn = TextView(context).apply {
                text = "Dịch vùng này"
                setTextColor(Color.parseColor("#070D19"))
                textSize = 14f
                this.typeface = this@RegionSelectionView.typeface ?: Typeface.DEFAULT_BOLD
                setPadding(dp(18), dp(10), dp(18), dp(10))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.parseColor("#22D3EE"))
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

            val barLp = LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = dp(48)
            }
            addView(controlsBar, barLp)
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

            // Draw 4 scrim bands around the clear selection box
            canvas.drawRect(0f, 0f, w, r.top.toFloat(), scrimPaint)
            canvas.drawRect(0f, r.bottom.toFloat(), w, h, scrimPaint)
            canvas.drawRect(0f, r.top.toFloat(), r.left.toFloat(), r.bottom.toFloat(), scrimPaint)
            canvas.drawRect(r.right.toFloat(), r.top.toFloat(), w, r.bottom.toFloat(), scrimPaint)

            val rf = RectF(r)
            canvas.drawRect(rf, borderPaint)

            // Corner handles
            val cornerLen = dp(18).toFloat()
            // Top-left
            canvas.drawLine(rf.left, rf.top, rf.left + cornerLen, rf.top, handlePaint)
            canvas.drawLine(rf.left, rf.top, rf.left, rf.top + cornerLen, handlePaint)
            // Top-right
            canvas.drawLine(rf.right - cornerLen, rf.top, rf.right, rf.top, handlePaint)
            canvas.drawLine(rf.right, rf.top, rf.right, rf.top + cornerLen, handlePaint)
            // Bottom-left
            canvas.drawLine(rf.left, rf.bottom - cornerLen, rf.left, rf.bottom, handlePaint)
            canvas.drawLine(rf.left, rf.bottom, rf.left + cornerLen, rf.bottom, handlePaint)
            // Bottom-right
            canvas.drawLine(rf.right - cornerLen, rf.bottom, rf.right, rf.bottom, handlePaint)
            canvas.drawLine(rf.right, rf.bottom - cornerLen, rf.right, rf.bottom, handlePaint)

            // Instruction + dimension badge above selection
            val infoText = "Kéo để chọn vùng • ${r.width()}×${r.height()} px"
            val textW = labelPaint.measureText(infoText)
            val badgeTop = (rf.top - dp(34)).coerceAtLeast(dp(36).toFloat())
            val badgeRect = RectF(
                rf.left,
                badgeTop,
                rf.left + textW + dp(20),
                badgeTop + dp(26)
            )
            canvas.drawRoundRect(badgeRect, dp(10).toFloat(), dp(10).toFloat(), labelBgPaint)
            canvas.drawText(infoText, badgeRect.left + dp(10), badgeRect.bottom - dp(8), labelPaint)
        }
    }
}
