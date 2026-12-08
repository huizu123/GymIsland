package com.gymisland.timer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kotlin.math.abs

class DynamicIslandOverlay(
    private val context: Context,
    private val onStartRest: () -> Unit,
    private val onAddSeconds: (Int) -> Unit,
    private val onNextSet: () -> Unit,
    private val onOpenApp: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootFrame: FrameLayout? = null
    private var islandContainer: LinearLayout? = null
    private var pillDrawable: GradientDrawable? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    // 紧凑态视图
    private var compactRow: LinearLayout? = null
    private var statusDot: View? = null
    private var compactTitle: TextView? = null
    private var compactTimer: TextView? = null

    // 展开态 / 到点提醒态视图（无底部三按钮，点击灵动岛本体直达主页，点外部自动收起）
    private var expandedPanel: LinearLayout? = null
    private var expandedSubtitle: TextView? = null
    private var expandedBigTimer: TextView? = null
    private var progressBar: ProgressBar? = null
    private var expandedHint: TextView? = null

    private var isShown = false
    private var isHiding = false
    private var userExpanded = false
    private var currentExpandedVisual = false
    private var lastPhase: TimerPhase = TimerPhase.IDLE
    private var lastOffsetYDp: Int = -1

    private var morphAnimator: ValueAnimator? = null
    private var pulseAnimator: AnimatorSet? = null
    private var visibilityAnimator: AnimatorSet? = null

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private fun dpF(value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        )
    }

    private val compactWidthPx get() = dp(146)
    private val compactHeightPx get() = dp(28)
    private val expandedWidthPx get() = dp(288)
    private val expandedHeightRestingPx get() = dp(114)
    private val expandedHeightOtherPx get() = dp(104)

    fun showOrUpdate(state: WorkoutState) {
        val shouldShow = state.islandEnabled &&
            state.phase != TimerPhase.IDLE &&
            !state.isAppInForeground &&
            Settings.canDrawOverlays(context)

        if (!shouldShow) {
            hideAnimated()
            return
        }

        if (!isShown || isHiding) {
            // 如果正在退出动画中又切回后台，立即取消退出并重新弹入
            if (isHiding) {
                visibilityAnimator?.cancel()
                visibilityAnimator = null
                isHiding = false
            }
            if (!isShown) {
                createAndAttachView(state)
                playPopInAnimation()
            } else {
                playPopInAnimation()
            }
        } else if (lastOffsetYDp != state.islandOffsetYDp && layoutParams != null && rootFrame != null) {
            lastOffsetYDp = state.islandOffsetYDp
            layoutParams!!.y = dp(state.islandOffsetYDp)
            safeUpdateWindowLayout()
        }

        renderState(state)
    }

    fun hide() {
        cancelAllAnimations()
        removeWindowImmediately()
    }

    private fun hideAnimated() {
        if (!isShown || isHiding) return
        val target = islandContainer ?: run {
            removeWindowImmediately()
            return
        }
        isHiding = true
        stopPulse()
        morphAnimator?.cancel()
        visibilityAnimator?.cancel()

        val sx = ObjectAnimator.ofFloat(target, View.SCALE_X, target.scaleX, 0.55f)
        val sy = ObjectAnimator.ofFloat(target, View.SCALE_Y, target.scaleY, 0.55f)
        val alpha = ObjectAnimator.ofFloat(target, View.ALPHA, target.alpha, 0f)
        val ty = ObjectAnimator.ofFloat(target, View.TRANSLATION_Y, target.translationY, -dpF(14f))

        visibilityAnimator = AnimatorSet().apply {
            duration = 200L
            interpolator = AccelerateInterpolator(1.3f)
            playTogether(sx, sy, alpha, ty)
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

    private fun playPopInAnimation() {
        val target = islandContainer ?: return
        visibilityAnimator?.cancel()
        target.scaleX = 0.62f
        target.scaleY = 0.62f
        target.alpha = 0f
        target.translationY = -dpF(16f)

        val sx = ObjectAnimator.ofFloat(target, View.SCALE_X, 0.62f, 1f)
        val sy = ObjectAnimator.ofFloat(target, View.SCALE_Y, 0.62f, 1f)
        val alpha = ObjectAnimator.ofFloat(target, View.ALPHA, 0f, 1f).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
        }
        val ty = ObjectAnimator.ofFloat(target, View.TRANSLATION_Y, -dpF(16f), 0f)

        visibilityAnimator = AnimatorSet().apply {
            duration = 340L
            interpolator = OvershootInterpolator(1.35f)
            playTogether(sx, sy, alpha, ty)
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
        islandContainer = null
        pillDrawable = null
        layoutParams = null
        isShown = false
        isHiding = false
        userExpanded = false
        currentExpandedVisual = false
        lastPhase = TimerPhase.IDLE
    }

    private fun cancelAllAnimations() {
        morphAnimator?.cancel()
        morphAnimator = null
        stopPulse()
        visibilityAnimator?.cancel()
        visibilityAnimator = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createAndAttachView(state: WorkoutState) {
        lastOffsetYDp = state.islandOffsetYDp
        val startExpanded = state.phase == TimerPhase.ALERTING
        currentExpandedVisual = startExpanded

        val frame = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            // 留出足够的阴影与 Q 弹过冲空间，彻底避免切边成方块
            setPadding(dp(12), dp(8), dp(12), dp(14))
        }

        val initHeight = if (startExpanded) expandedHeightOtherPx else compactHeightPx
        val initWidth = if (startExpanded) expandedWidthPx else compactWidthPx
        val initRadius = if (startExpanded) dpF(26f) else initHeight / 2f

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = initRadius
            setColor(Color.parseColor("#0A0C10"))
            setStroke(dp(1), Color.parseColor("#232B3A"))
        }
        pillDrawable = bg

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = bg
            elevation = dpF(8f)
            clipToOutline = true
            setPadding(dp(12), dp(5), dp(12), dp(5))
        }

        // === 1. 极简紧凑胶囊行 ===
        val cRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#B8FF3C"))
            }
        }
        cRow.addView(dot, LinearLayout.LayoutParams(dp(7), dp(7)).apply {
            marginEnd = dp(6)
        })

        val cTitle = TextView(context).apply {
            setTextColor(Color.parseColor("#F1F5F9"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        cRow.addView(cTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        })

        val cTimer = TextView(context).apply {
            setTextColor(Color.parseColor("#B8FF3C"))
            textSize = 12f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            maxLines = 1
        }
        cRow.addView(
            cTimer,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        container.addView(cRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(20)))

        // === 2. 展开态内容区（极简，无底部按钮；点击灵动岛本体打开主页，点击外部收起） ===
        val expPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = if (startExpanded) View.VISIBLE else View.GONE
            alpha = if (startExpanded) 1f else 0f
            setPadding(0, dp(4), 0, dp(4))
        }

        val expSub = TextView(context).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        expPanel.addView(expSub, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val expBigTimer = TextView(context).apply {
            setTextColor(Color.parseColor("#FFFFFF"))
            textSize = 28f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(4))
        }
        expPanel.addView(expBigTimer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val pBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressDrawable = createProgressDrawable()
        }
        expPanel.addView(pBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply {
            bottomMargin = dp(6)
        })

        val hint = TextView(context).apply {
            text = "轻点进入主页 · 点外部收起"
            setTextColor(Color.parseColor("#64748B"))
            textSize = 10.5f
            gravity = Gravity.CENTER
        }
        expPanel.addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        container.addView(expPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        frame.addView(
            container,
            FrameLayout.LayoutParams(initWidth, initHeight, Gravity.CENTER_HORIZONTAL)
        )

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
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dp(state.islandOffsetYDp)
            // 允许悬浮窗尽量贴近/进入顶部挖孔状态栏区域
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        // 监听点击灵动岛外部区域 -> 丝滑收起
        frame.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && (userExpanded || currentExpandedVisual)) {
                userExpanded = false
                if (WorkoutStore.state.value.phase == TimerPhase.ALERTING) {
                    // 提醒态下点外部先收起（仍保留提醒色）
                    animateMorph(expand = false, isResting = false)
                } else {
                    renderState(WorkoutStore.state.value)
                }
                true
            } else {
                false
            }
        }

        // 灵动岛本体触摸：支持拖动微调 + 收缩态轻点展开 + 展开态轻点进入主页
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var isDragging = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    isDragging = false
                    // 轻微按压回弹手感
                    container.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        isDragging = true
                        params.x = startX + dx
                        params.y = (startY + dy).coerceIn(0, dp(320))
                        safeUpdateWindowLayout()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    container.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                    if (!isDragging) {
                        if (currentExpandedVisual) {
                            // 展开态下点击灵动岛区域 -> 打开 App 主页
                            userExpanded = false
                            onOpenApp()
                        } else {
                            // 收缩态下轻点 -> Q 弹展开
                            userExpanded = true
                            renderState(WorkoutStore.state.value)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    container.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                    true
                }
                else -> false
            }
        }

        rootFrame = frame
        islandContainer = container
        layoutParams = params
        compactRow = cRow
        statusDot = dot
        compactTitle = cTitle
        compactTimer = cTimer
        expandedPanel = expPanel
        expandedSubtitle = expSub
        expandedBigTimer = expBigTimer
        progressBar = pBar
        expandedHint = hint

        try {
            windowManager.addView(frame, params)
            isShown = true
        } catch (_: Exception) {
            isShown = false
        }
    }

    private fun renderState(state: WorkoutState) {
        val container = islandContainer ?: return
        val ex = state.currentExercise
        val exName = ex?.name ?: "健身训练"
        val shortName = if (exName.length > 5) exName.take(5) else exName
        val setLabel = if (ex != null) "${state.currentSet}/${ex.totalSets}组" else ""

        val isAlert = state.phase == TimerPhase.ALERTING
        val isResting = state.phase == TimerPhase.RESTING

        // 进入到点提醒态时，强制自动变大提醒
        if (isAlert && lastPhase != TimerPhase.ALERTING) {
            userExpanded = true
        }

        val targetExpanded = userExpanded

        // 更新描边颜色
        val strokeColor = when {
            isAlert -> Color.parseColor("#B8FF3C")
            targetExpanded -> Color.parseColor("#2E3748")
            else -> Color.parseColor("#232B3A")
        }
        pillDrawable?.setStroke(dp(if (isAlert) 2 else 1), strokeColor)

        when (state.phase) {
            TimerPhase.RESTING -> {
                stopPulse()
                (statusDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#B8FF3C"))
                compactTitle?.text = shortName
                compactTimer?.setTextColor(Color.parseColor("#B8FF3C"))
                compactTimer?.text = formatCountdown(state.remainingMs)

                expandedSubtitle?.text = "$exName · 第 ${state.currentSet}/${ex?.totalSets ?: 4} 组间歇中"
                expandedBigTimer?.setTextColor(Color.parseColor("#FFFFFF"))
                expandedBigTimer?.text = formatCountdown(state.remainingMs)
                progressBar?.visibility = View.VISIBLE
                progressBar?.progress = (state.progressFraction * 100).toInt().coerceIn(0, 100)
                expandedHint?.text = "轻点进入主页 · 点外部收起"
            }

            TimerPhase.ALERTING -> {
                (statusDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#FF6B35"))
                compactTitle?.text = "休息结束"
                compactTimer?.setTextColor(Color.parseColor("#FF6B35"))
                compactTimer?.text = "00:00"

                val nextSetNum = if (ex != null && state.currentSet < ex.totalSets) {
                    "准备第 ${state.currentSet + 1}/${ex.totalSets} 组"
                } else {
                    "本动作完成 · 准备下一动作"
                }
                expandedSubtitle?.text = "$exName · $nextSetNum"
                expandedBigTimer?.setTextColor(Color.parseColor("#B8FF3C"))
                expandedBigTimer?.text = "休息结束!"
                progressBar?.visibility = View.GONE
                expandedHint?.text = "轻点进入主页开始下一组 · 点外部收起"

                if (lastPhase != TimerPhase.ALERTING) {
                    startPulse(container)
                }
            }

            TimerPhase.WORKING -> {
                stopPulse()
                (statusDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#38BDF8"))
                compactTitle?.text = shortName
                compactTimer?.setTextColor(Color.parseColor("#38BDF8"))
                compactTimer?.text = setLabel

                expandedSubtitle?.text = "$exName · 第 ${state.currentSet}/${ex?.totalSets ?: 4} 组"
                expandedBigTimer?.setTextColor(Color.parseColor("#38BDF8"))
                expandedBigTimer?.text = "训练中"
                progressBar?.visibility = View.GONE
                expandedHint?.text = "轻点进入主页 · 点外部收起"
            }

            TimerPhase.IDLE -> {
                stopPulse()
            }
        }

        if (currentExpandedVisual != targetExpanded) {
            animateMorph(expand = targetExpanded, isResting = isResting)
        } else {
            // 如果已经在展开态但从休息态切换到非休息态，平滑微调高度
            val desiredHeight = if (targetExpanded) {
                if (isResting) expandedHeightRestingPx else expandedHeightOtherPx
            } else {
                compactHeightPx
            }
            val lp = container.layoutParams
            if (lp != null && lp.height != desiredHeight && morphAnimator?.isRunning != true) {
                lp.height = desiredHeight
                container.layoutParams = lp
                pillDrawable?.cornerRadius = if (targetExpanded) dpF(26f) else desiredHeight / 2f
            }
        }

        lastPhase = state.phase
    }

    private fun animateMorph(expand: Boolean, isResting: Boolean) {
        val container = islandContainer ?: return
        val expPanel = expandedPanel ?: return
        val bg = pillDrawable ?: return

        currentExpandedVisual = expand
        morphAnimator?.cancel()

        val startW = container.layoutParams.width
        val startH = container.layoutParams.height
        val targetW = if (expand) expandedWidthPx else compactWidthPx
        val targetH = if (expand) {
            if (isResting) expandedHeightRestingPx else expandedHeightOtherPx
        } else {
            compactHeightPx
        }

        val startR = bg.cornerRadius
        val targetR = if (expand) dpF(26f) else (compactHeightPx / 2f)

        val startPadV = container.paddingTop
        val targetPadV = if (expand) dp(10) else dp(5)

        if (expand) {
            expPanel.visibility = View.VISIBLE
            expPanel.alpha = 0f
            expPanel.translationY = -dpF(6f)
        }

        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (expand) 380L else 300L
            // Q 弹果冻感缓动曲线
            interpolator = if (expand) OvershootInterpolator(1.22f) else OvershootInterpolator(0.75f)

            addUpdateListener { anim ->
                val rawT = anim.animatedValue as Float
                val clampedT = rawT.coerceIn(0f, 1f)

                val curW = (startW + (targetW - startW) * rawT).toInt().coerceAtLeast(compactWidthPx)
                val curH = (startH + (targetH - startH) * rawT).toInt().coerceAtLeast(compactHeightPx)
                val curR = (startR + (targetR - startR) * clampedT).coerceAtLeast(dpF(14f))
                val curPadV = (startPadV + (targetPadV - startPadV) * clampedT).toInt().coerceAtLeast(dp(4))

                val lp = container.layoutParams
                lp.width = curW
                lp.height = curH
                container.layoutParams = lp
                container.setPadding(dp(12), curPadV, dp(12), curPadV)
                bg.cornerRadius = curR

                if (expand) {
                    val fadeT = ((clampedT - 0.15f) / 0.85f).coerceIn(0f, 1f)
                    expPanel.alpha = fadeT
                    expPanel.translationY = -dpF(6f) * (1f - fadeT)
                } else {
                    val fadeT = (1f - clampedT * 2.2f).coerceIn(0f, 1f)
                    expPanel.alpha = fadeT
                }
            }

            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!expand) {
                        expPanel.visibility = View.GONE
                        expPanel.alpha = 0f
                        val lp = container.layoutParams
                        lp.width = compactWidthPx
                        lp.height = compactHeightPx
                        container.layoutParams = lp
                        bg.cornerRadius = compactHeightPx / 2f
                    }
                    // 动画结束后刷新一次 Window 布局，保持胶囊四周圆角完整不裁切
                    safeUpdateWindowLayout()
                }
            })
            start()
        }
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

    private fun startPulse(target: View) {
        stopPulse()
        val sx = ObjectAnimator.ofFloat(target, View.SCALE_X, 1f, 1.035f, 1f).apply {
            repeatCount = ValueAnimator.INFINITE
            duration = 880L
        }
        val sy = ObjectAnimator.ofFloat(target, View.SCALE_Y, 1f, 1.035f, 1f).apply {
            repeatCount = ValueAnimator.INFINITE
            duration = 880L
        }
        pulseAnimator = AnimatorSet().apply {
            playTogether(sx, sy)
            start()
        }
    }

    private fun stopPulse() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        islandContainer?.scaleX = 1f
        islandContainer?.scaleY = 1f
    }

    private fun createProgressDrawable(): Drawable {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(4f)
            setColor(Color.parseColor("#1E2430"))
        }
        val fg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(4f)
            setColor(Color.parseColor("#B8FF3C"))
        }
        val clip = ClipDrawable(fg, Gravity.START, ClipDrawable.HORIZONTAL)
        return LayerDrawable(arrayOf(bg, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }
}
