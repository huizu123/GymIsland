package com.gymisland.timer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kotlin.math.abs

class EdgeDockOverlay(
    private val context: Context,
    private val onOpenApp: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootFrame: FrameLayout? = null
    private var cardContainer: LinearLayout? = null
    private var cardBg: GradientDrawable? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    // 贴边极简态视图
    private var compactRow: LinearLayout? = null
    private var statusDot: View? = null
    private var compactTimeText: TextView? = null

    // 展开态视图
    private var expandedPanel: LinearLayout? = null
    private var expandedHeader: TextView? = null
    private var expandedBigText: TextView? = null
    private var expandedSubText: TextView? = null
    private var progressBar: ProgressBar? = null
    private var progressBg: GradientDrawable? = null
    private var progressFg: GradientDrawable? = null

    private var isShown = false
    private var isHiding = false
    private var isExpanded = false
    private var dockRight = true
    private var lastPhase = TimerPhase.IDLE

    private var snapAnimator: ValueAnimator? = null
    private var morphAnimator: ValueAnimator? = null
    private var slideAnimator: ObjectAnimator? = null
    private var alertPulseAnimator: ObjectAnimator? = null

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics
    ).toInt()

    private fun dpF(value: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value,
        context.resources.displayMetrics
    )

    private val screenWidthPx get() = context.resources.displayMetrics.widthPixels
    private val screenHeightPx get() = context.resources.displayMetrics.heightPixels

    private val compactWidthPx get() = dp(76)
    private val compactHeightPx get() = dp(34)
    private val expandedWidthPx get() = dp(248)
    private val expandedHeightRestingPx get() = dp(116)
    private val expandedHeightOtherPx get() = dp(104)
    private val expandedEdgeMarginPx get() = dp(12)

    private fun isDarkMode(settings: AppSettings): Boolean {
        return when (settings.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> {
                val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                mask == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun effectiveAccentColor(settings: AppSettings, dark: Boolean): Int {
        return if (!dark && settings.accentTheme == AccentTheme.LIME) {
            Color.parseColor("#4D7C0F")
        } else {
            settings.accentTheme.primaryHex.toInt()
        }
    }

    fun showOrUpdate(state: WorkoutState) {
        val shouldShow = state.settings.edgeOverlayEnabled &&
            state.phase != TimerPhase.IDLE &&
            state.phase != TimerPhase.COMPLETED &&
            !state.isAppInForeground &&
            Settings.canDrawOverlays(context)

        if (!shouldShow) {
            hideAnimated()
            return
        }

        if (!isShown || isHiding) {
            if (isHiding) {
                slideAnimator?.cancel()
                slideAnimator = null
                isHiding = false
            }
            if (!isShown) {
                dockRight = state.settings.edgeDockRight
                createAndAttachView(state)
                playSlideInAnimation()
            } else {
                playSlideInAnimation()
            }
        }

        renderState(state)
    }

    fun resetPosition(dockRight: Boolean, yFraction: Float) {
        this.dockRight = dockRight
        val params = layoutParams ?: return
        params.gravity = Gravity.TOP or (if (dockRight) Gravity.END else Gravity.START)
        params.x = if (isExpanded) expandedEdgeMarginPx else 0
        params.y = (screenHeightPx * yFraction).toInt().coerceIn(dp(60), screenHeightPx - dp(160))
        applyCornerRadii(isExpanded, dockRight)
        safeUpdateWindowLayout()
    }

    fun hide() {
        cancelAllAnimations()
        removeWindowImmediately()
    }

    private fun hideAnimated() {
        if (!isShown || isHiding) return
        val target = cardContainer ?: run {
            removeWindowImmediately()
            return
        }
        isHiding = true
        stopAlertPulse()
        snapAnimator?.cancel()
        morphAnimator?.cancel()
        slideAnimator?.cancel()

        val exitOffset = if (dockRight) dpF(110f) else -dpF(110f)
        slideAnimator = ObjectAnimator.ofFloat(target, View.TRANSLATION_X, target.translationX, exitOffset).apply {
            duration = 200L
            interpolator = DecelerateInterpolator(1.5f)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (isHiding) {
                        removeWindowImmediately()
                    }
                }
            })
            start()
        }
    }

    private fun playSlideInAnimation() {
        val target = cardContainer ?: return
        slideAnimator?.cancel()
        val startOffset = if (dockRight) dpF(90f) else -dpF(90f)
        target.translationX = startOffset
        target.alpha = 0.2f
        target.animate().alpha(1f).setDuration(180L).start()
        slideAnimator = ObjectAnimator.ofFloat(target, View.TRANSLATION_X, startOffset, 0f).apply {
            duration = 250L
            interpolator = DecelerateInterpolator(2.0f)
            start()
        }
    }

    private fun removeWindowImmediately() {
        if (isShown && rootFrame != null) {
            try {
                windowManager.removeView(rootFrame)
            } catch (_: Exception) {
            }
        }
        rootFrame = null
        cardContainer = null
        cardBg = null
        layoutParams = null
        isShown = false
        isHiding = false
        isExpanded = false
        lastPhase = TimerPhase.IDLE
    }

    private fun cancelAllAnimations() {
        snapAnimator?.cancel()
        snapAnimator = null
        morphAnimator?.cancel()
        morphAnimator = null
        slideAnimator?.cancel()
        slideAnimator = null
        stopAlertPulse()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createAndAttachView(state: WorkoutState) {
        val startExpanded = state.phase == TimerPhase.ALERTING
        isExpanded = startExpanded
        val dark = isDarkMode(state.settings)
        val accentInt = effectiveAccentColor(state.settings, dark)

        val frame = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }

        val initW = if (startExpanded) expandedWidthPx else compactWidthPx
        val initH = if (startExpanded) expandedHeightOtherPx else compactHeightPx

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (dark) Color.parseColor("#EE10141C") else Color.parseColor("#F5FFFFFF"))
            setStroke(dp(1), if (dark) Color.parseColor("#2A3344") else Color.parseColor("#CBD5E1"))
        }
        cardBg = bg
        applyCornerRadii(startExpanded, dockRight)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = bg
            elevation = dpF(8f)
            clipToOutline = true
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

        // === 1. 贴边极简倒计时条 ===
        val cRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = if (startExpanded) View.GONE else View.VISIBLE
        }

        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentInt)
            }
        }
        cRow.addView(dot, LinearLayout.LayoutParams(dp(6), dp(6)).apply {
            marginEnd = dp(5)
        })

        val cTime = TextView(context).apply {
            setTextColor(accentInt)
            textSize = 13f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            maxLines = 1
        }
        cRow.addView(cTime, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        container.addView(cRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // === 2. 展开态信息卡 ===
        val expPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = if (startExpanded) View.VISIBLE else View.GONE
            alpha = if (startExpanded) 1f else 0f
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }

        val expHeader = TextView(context).apply {
            setTextColor(if (dark) Color.parseColor("#CBD5E1") else Color.parseColor("#334155"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        expPanel.addView(expHeader, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val expBig = TextView(context).apply {
            setTextColor(if (dark) Color.parseColor("#FFFFFF") else Color.parseColor("#0F172A"))
            textSize = 28f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(4))
        }
        expPanel.addView(expBig, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val pBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressDrawable = createProgressDrawable(accentInt, dark)
        }
        expPanel.addView(pBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply {
            bottomMargin = dp(6)
        })

        val expSub = TextView(context).apply {
            setTextColor(Color.parseColor("#64748B"))
            textSize = 10.5f
            gravity = Gravity.CENTER
            text = "轻点进入主页 · 点外部收起"
        }
        expPanel.addView(expSub, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        container.addView(expPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        frame.addView(container, FrameLayout.LayoutParams(initW, initH, Gravity.CENTER))

        val initY = (screenHeightPx * state.settings.edgeDockYFraction)
            .toInt()
            .coerceIn(dp(64), screenHeightPx - dp(160))

        // 核心修复：右侧贴边时直接用 Gravity.END 锚定右边缘，展开/收缩宽度变化时绝对不抽动！
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or (if (dockRight) Gravity.END else Gravity.START)
            x = if (startExpanded) expandedEdgeMarginPx else 0
            y = initY
        }

        // 点击外部区域 -> 平滑缩回贴边小条
        frame.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && isExpanded) {
                animateMorph(expand = false, isResting = WorkoutStore.state.value.phase == TimerPhase.RESTING)
                true
            } else {
                false
            }
        }

        // 拖动贴边 + 点击交互
        var downRawX = 0f
        var downRawY = 0f
        var startLeftX = 0
        var startY = 0
        var isDragging = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    val currentWindowW = frame.width.coerceAtLeast(container.layoutParams.width + dp(8))
                    startLeftX = if (dockRight) {
                        screenWidthPx - currentWindowW - params.x
                    } else {
                        params.x
                    }
                    startY = params.y
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        if (!isDragging) {
                            isDragging = true
                            // 拖动期间临时切回 Gravity.START 方便自由跟手移动
                            params.gravity = Gravity.TOP or Gravity.START
                        }
                        val currentWindowW = frame.width.coerceAtLeast(container.layoutParams.width + dp(8))
                        params.x = (startLeftX + dx).coerceIn(0, (screenWidthPx - currentWindowW).coerceAtLeast(0))
                        params.y = (startY + dy).coerceIn(dp(48), screenHeightPx - dp(140))
                        safeUpdateWindowLayout()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        val currentWindowW = frame.width.coerceAtLeast(container.layoutParams.width + dp(8))
                        val centerX = params.x + currentWindowW / 2
                        dockRight = centerX >= screenWidthPx / 2
                        val yFrac = (params.y.toFloat() / screenHeightPx.toFloat()).coerceIn(0.08f, 0.82f)
                        WorkoutStore.saveEdgePosition(dockRight, yFrac)
                        snapToNearestEdge(currentWindowW)
                    } else {
                        if (isExpanded) {
                            onOpenApp()
                        } else {
                            animateMorph(
                                expand = true,
                                isResting = WorkoutStore.state.value.phase == TimerPhase.RESTING
                            )
                        }
                    }
                    true
                }
                else -> false
            }
        }

        rootFrame = frame
        cardContainer = container
        layoutParams = params
        compactRow = cRow
        statusDot = dot
        compactTimeText = cTime
        expandedPanel = expPanel
        expandedHeader = expHeader
        expandedBigText = expBig
        expandedSubText = expSub
        progressBar = pBar

        try {
            windowManager.addView(frame, params)
            isShown = true
        } catch (_: Exception) {
            isShown = false
        }
    }

    private fun snapToNearestEdge(windowW: Int) {
        val params = layoutParams ?: return
        val margin = if (isExpanded) expandedEdgeMarginPx else 0
        val startX = params.x
        val targetLeftX = if (dockRight) {
            (screenWidthPx - windowW - margin).coerceAtLeast(0)
        } else {
            margin
        }

        applyCornerRadii(isExpanded, dockRight)
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(startX, targetLeftX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                safeUpdateWindowLayout()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    // 吸附结束后锁定对应侧的 Gravity（START 或 END），确保后续展开动画左右对称丝滑
                    params.gravity = Gravity.TOP or (if (dockRight) Gravity.END else Gravity.START)
                    params.x = margin
                    safeUpdateWindowLayout()
                }
            })
            start()
        }
    }

    private fun renderState(state: WorkoutState) {
        val dark = isDarkMode(state.settings)
        val accentInt = effectiveAccentColor(state.settings, dark)
        val bgColor = if (dark) Color.parseColor("#EE10141C") else Color.parseColor("#F5FFFFFF")
        val titleTextColor = if (dark) Color.parseColor("#CBD5E1") else Color.parseColor("#334155")
        val bigTextColor = if (dark) Color.parseColor("#FFFFFF") else Color.parseColor("#0F172A")
        val trackColor = if (dark) Color.parseColor("#1E2430") else Color.parseColor("#E2E8F0")
        val defaultStroke = if (dark) Color.parseColor("#2A3344") else Color.parseColor("#CBD5E1")

        cardBg?.setColor(bgColor)
        progressBg?.setColor(trackColor)
        progressFg?.setColor(accentInt)
        expandedHeader?.setTextColor(titleTextColor)

        val ex = state.currentExercise
        val exName = ex?.name ?: "健身训练"
        val setText = if (ex != null) "第 ${state.currentSet}/${ex.totalSets} 组" else ""
        val isAlert = state.phase == TimerPhase.ALERTING

        if (isAlert && lastPhase != TimerPhase.ALERTING && !isExpanded) {
            animateMorph(expand = true, isResting = false)
        }

        val strokeColor = when {
            isAlert -> accentInt
            !isExpanded -> accentInt
            else -> defaultStroke
        }
        cardBg?.setStroke(dp(if (isAlert) 2 else 1), strokeColor)

        when (state.phase) {
            TimerPhase.RESTING -> {
                stopAlertPulse()
                (statusDot?.background as? GradientDrawable)?.setColor(accentInt)
                compactTimeText?.setTextColor(accentInt)
                compactTimeText?.text = formatCountdown(state.remainingMs)

                expandedHeader?.text = "$exName · $setText"
                expandedBigText?.setTextColor(bigTextColor)
                expandedBigText?.text = formatCountdown(state.remainingMs)
                progressBar?.visibility = View.VISIBLE
                progressBar?.progress = (state.restProgressFraction * 100).toInt().coerceIn(0, 100)
                expandedSubText?.text = "组间歇中 · 轻点进主页 / 点外部收起"
            }

            TimerPhase.ALERTING -> {
                val alertColor = Color.parseColor("#FF6B35")
                (statusDot?.background as? GradientDrawable)?.setColor(alertColor)
                compactTimeText?.setTextColor(alertColor)
                compactTimeText?.text = "00:00"

                expandedHeader?.text = "$exName · 准备下一组"
                expandedBigText?.setTextColor(accentInt)
                expandedBigText?.text = "休息结束"
                progressBar?.visibility = View.GONE
                expandedSubText?.text = "轻点进入主页 · 点外部收起"

                if (lastPhase != TimerPhase.ALERTING) {
                    startAlertPulse()
                }
            }

            TimerPhase.WORKING -> {
                stopAlertPulse()
                // 缩小态颜色完全跟随软件设置的主题配色！
                (statusDot?.background as? GradientDrawable)?.setColor(accentInt)
                compactTimeText?.setTextColor(accentInt)
                compactTimeText?.text = if (ex != null) "${state.currentSet}/${ex.totalSets}" else "训练"

                expandedHeader?.text = "$exName · ${ex?.muscleGroup?.label ?: ""}"
                expandedBigText?.setTextColor(accentInt)
                expandedBigText?.text = "第 ${state.currentSet} 组"
                progressBar?.visibility = View.GONE
                expandedSubText?.text = "训练中 · 轻点进主页 / 点外部收起"
            }

            TimerPhase.IDLE, TimerPhase.COMPLETED -> {
                stopAlertPulse()
            }
        }

        lastPhase = state.phase
    }

    private fun animateMorph(expand: Boolean, isResting: Boolean) {
        val container = cardContainer ?: return
        val params = layoutParams ?: return
        val cRow = compactRow ?: return
        val expPanel = expandedPanel ?: return

        isExpanded = expand
        morphAnimator?.cancel()
        snapAnimator?.cancel()

        // 确保锚定在对应侧边（左=START，右=END），彻底消除右侧抽动
        params.gravity = Gravity.TOP or (if (dockRight) Gravity.END else Gravity.START)

        val startW = container.layoutParams.width
        val startH = container.layoutParams.height
        val targetW = if (expand) expandedWidthPx else compactWidthPx
        val targetH = if (expand) {
            if (isResting) expandedHeightRestingPx else expandedHeightOtherPx
        } else {
            compactHeightPx
        }

        val startMargin = params.x
        val targetMargin = if (expand) expandedEdgeMarginPx else 0

        applyCornerRadii(expand, dockRight)

        if (expand) {
            cRow.visibility = View.GONE
            expPanel.visibility = View.VISIBLE
            expPanel.alpha = 0f
        } else {
            expPanel.visibility = View.GONE
            cRow.visibility = View.VISIBLE
            cRow.alpha = 0f
        }

        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220L
            interpolator = DecelerateInterpolator(2.0f)

            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                val curW = (startW + (targetW - startW) * t).toInt()
                val curH = (startH + (targetH - startH) * t).toInt()
                val curMargin = (startMargin + (targetMargin - startMargin) * t).toInt()

                val lp = container.layoutParams
                lp.width = curW
                lp.height = curH
                container.layoutParams = lp

                params.x = curMargin
                safeUpdateWindowLayout()

                if (expand) {
                    expPanel.alpha = ((t - 0.2f) / 0.8f).coerceIn(0f, 1f)
                } else {
                    cRow.alpha = ((t - 0.2f) / 0.8f).coerceIn(0f, 1f)
                }
            }

            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    val lp = container.layoutParams
                    lp.width = targetW
                    lp.height = targetH
                    container.layoutParams = lp
                    params.x = targetMargin
                    if (expand) expPanel.alpha = 1f else cRow.alpha = 1f
                    safeUpdateWindowLayout()
                }
            })
            start()
        }
    }

    private fun applyCornerRadii(expanded: Boolean, rightSide: Boolean) {
        val bg = cardBg ?: return
        if (expanded) {
            val r = dpF(20f)
            bg.cornerRadii = floatArrayOf(r, r, r, r, r, r, r, r)
        } else {
            val inner = dpF(17f)
            val edge = dpF(5f)
            bg.cornerRadii = if (rightSide) {
                floatArrayOf(inner, inner, edge, edge, edge, edge, inner, inner)
            } else {
                floatArrayOf(edge, edge, inner, inner, inner, inner, edge, edge)
            }
        }
    }

    private fun startAlertPulse() {
        stopAlertPulse()
        val target = cardContainer ?: return
        alertPulseAnimator = ObjectAnimator.ofFloat(target, View.ALPHA, 1f, 0.76f, 1f).apply {
            repeatCount = ValueAnimator.INFINITE
            duration = 950L
            start()
        }
    }

    private fun stopAlertPulse() {
        alertPulseAnimator?.cancel()
        alertPulseAnimator = null
        cardContainer?.alpha = 1f
    }

    private fun safeUpdateWindowLayout() {
        val frame = rootFrame ?: return
        val params = layoutParams ?: return
        if (!isShown) return
        try {
            windowManager.updateViewLayout(frame, params)
        } catch (_: Exception) {
        }
    }

    private fun createProgressDrawable(accentColor: Int, dark: Boolean): Drawable {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(4f)
            setColor(if (dark) Color.parseColor("#1E2430") else Color.parseColor("#E2E8F0"))
        }
        val fg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(4f)
            setColor(accentColor)
        }
        progressBg = bg
        progressFg = fg
        val clip = ClipDrawable(fg, Gravity.START, ClipDrawable.HORIZONTAL)
        return LayerDrawable(arrayOf(bg, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }
}
