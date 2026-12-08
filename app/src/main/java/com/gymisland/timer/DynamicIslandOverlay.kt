package com.gymisland.timer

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
import android.provider.Settings
import android.text.TextUtils
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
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
    private var layoutParams: WindowManager.LayoutParams? = null

    // Compact row views
    private var compactRow: LinearLayout? = null
    private var statusDot: View? = null
    private var compactTitle: TextView? = null
    private var compactTimer: TextView? = null

    // Expanded / Alert panel views
    private var expandedPanel: LinearLayout? = null
    private var expandedSubtitle: TextView? = null
    private var expandedBigTimer: TextView? = null
    private var progressBar: ProgressBar? = null
    private var primaryBtn: TextView? = null
    private var secondaryBtn: TextView? = null
    private var collapseBtn: TextView? = null

    private var isShown = false
    private var userExpanded = false
    private var lastPhase: TimerPhase = TimerPhase.IDLE
    private var lastOffsetYDp: Int = -1
    private var pulseAnimator: AnimatorSet? = null

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    fun showOrUpdate(state: WorkoutState) {
        if (!state.islandEnabled || state.phase == TimerPhase.IDLE || !Settings.canDrawOverlays(context)) {
            hide()
            return
        }

        if (!isShown) {
            createAndAttachView(state.islandOffsetYDp)
        } else if (lastOffsetYDp != state.islandOffsetYDp && layoutParams != null && rootFrame != null) {
            lastOffsetYDp = state.islandOffsetYDp
            layoutParams!!.y = dp(state.islandOffsetYDp)
            try {
                windowManager.updateViewLayout(rootFrame, layoutParams)
            } catch (_: Exception) {
            }
        }

        renderState(state)
    }

    fun hide() {
        stopPulse()
        if (isShown && rootFrame != null) {
            try {
                windowManager.removeView(rootFrame)
            } catch (_: Exception) {
            }
        }
        rootFrame = null
        islandContainer = null
        layoutParams = null
        isShown = false
        userExpanded = false
        lastPhase = TimerPhase.IDLE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createAndAttachView(offsetYDp: Int) {
        lastOffsetYDp = offsetYDp

        val frame = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = createPillBackground(isAlert = false, isExpanded = false)
            elevation = dp(10).toFloat()
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }

        // === 1. 紧凑灵动岛行 ===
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
        cRow.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply {
            marginEnd = dp(8)
        })

        val cTitle = TextView(context).apply {
            setTextColor(Color.parseColor("#F1F5F9"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        cRow.addView(cTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(10)
        })

        val cTimer = TextView(context).apply {
            setTextColor(Color.parseColor("#B8FF3C"))
            textSize = 14f
            typeface = Typeface.MONOSPACE
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            maxLines = 1
        }
        cRow.addView(cTimer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        container.addView(cRow, LinearLayout.LayoutParams(dp(208), LinearLayout.LayoutParams.WRAP_CONTENT))

        // === 2. 展开 / 到点变大提醒区域 ===
        val expPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
            setPadding(0, dp(8), 0, dp(2))
        }

        val expSub = TextView(context).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            gravity = Gravity.CENTER
        }
        expPanel.addView(expSub, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val expBigTimer = TextView(context).apply {
            setTextColor(Color.parseColor("#FFFFFF"))
            textSize = 30f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(6))
        }
        expPanel.addView(expBigTimer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val pBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressDrawable = createProgressDrawable()
        }
        expPanel.addView(pBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(5)).apply {
            bottomMargin = dp(10)
        })

        // 按钮行
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val secBtn = createCapsuleButton(bgColor = "#1E2430", textColor = "#E2E8F0").apply {
            text = "+15秒"
        }
        val priBtn = createCapsuleButton(bgColor = "#B8FF3C", textColor = "#0B0E13").apply {
            text = "开始下组"
        }
        val colBtn = createCapsuleButton(bgColor = "#1E2430", textColor = "#94A3B8").apply {
            text = "收起"
        }

        btnRow.addView(secBtn, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(6) })
        btnRow.addView(priBtn, LinearLayout.LayoutParams(0, dp(36), 1.4f).apply { marginEnd = dp(6) })
        btnRow.addView(colBtn, LinearLayout.LayoutParams(0, dp(36), 0.8f))

        expPanel.addView(btnRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        container.addView(expPanel, LinearLayout.LayoutParams(dp(304), LinearLayout.LayoutParams.WRAP_CONTENT))

        frame.addView(
            container,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL)
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dp(offsetYDp)
        }

        // 支持轻点展开/收起 + 拖动微调避开 B站/抖音 顶部按钮
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var isDragging = false

        cRow.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        isDragging = true
                        params.x = startX + dx
                        params.y = (startY + dy).coerceIn(0, dp(320))
                        try {
                            windowManager.updateViewLayout(frame, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        userExpanded = !userExpanded
                        renderState(WorkoutStore.state.value)
                    }
                    true
                }
                else -> false
            }
        }

        colBtn.setOnClickListener {
            userExpanded = false
            if (WorkoutStore.state.value.phase == TimerPhase.ALERTING) {
                onNextSet()
            } else {
                renderState(WorkoutStore.state.value)
            }
        }

        expSub.setOnClickListener { onOpenApp() }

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
        primaryBtn = priBtn
        secondaryBtn = secBtn
        collapseBtn = colBtn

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
        val setLabel = if (ex != null) "${state.currentSet}/${ex.totalSets}组" else ""

        val isAlert = state.phase == TimerPhase.ALERTING
        val shouldExpand = isAlert || userExpanded

        // 状态切换时应用平滑缩放展开动画
        if (lastPhase != state.phase || (expandedPanel?.visibility == View.VISIBLE) != shouldExpand) {
            val transition = AutoTransition().apply { duration = 240L }
            TransitionManager.beginDelayedTransition(container, transition)
        }

        container.background = createPillBackground(isAlert = isAlert, isExpanded = shouldExpand)

        when (state.phase) {
            TimerPhase.RESTING -> {
                stopPulse()
                (statusDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#B8FF3C"))
                compactTitle?.text = "$exName · $setLabel"
                compactTimer?.setTextColor(Color.parseColor("#B8FF3C"))
                compactTimer?.text = formatCountdown(state.remainingMs)

                expandedSubtitle?.text = "$exName · 第 ${state.currentSet}/${ex?.totalSets ?: 4} 组间歇中"
                expandedBigTimer?.setTextColor(Color.parseColor("#FFFFFF"))
                expandedBigTimer?.text = formatCountdown(state.remainingMs)
                progressBar?.visibility = View.VISIBLE
                progressBar?.progress = (state.progressFraction * 100).toInt().coerceIn(0, 100)

                secondaryBtn?.text = "+15秒"
                secondaryBtn?.setOnClickListener { onAddSeconds(15) }
                primaryBtn?.text = "开始下组"
                primaryBtn?.setOnClickListener {
                    userExpanded = false
                    onNextSet()
                }
                collapseBtn?.visibility = View.VISIBLE
                collapseBtn?.text = "收起"
            }

            TimerPhase.ALERTING -> {
                // 倒计时结束：灵动岛自动变大 + 荧光绿脉冲提醒
                (statusDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#FF6B35"))
                compactTitle?.text = "休息结束！"
                compactTimer?.setTextColor(Color.parseColor("#FF6B35"))
                compactTimer?.text = "00:00"

                val nextSetNum = if (ex != null && state.currentSet < ex.totalSets) {
                    "准备第 ${state.currentSet + 1}/${ex.totalSets} 组"
                } else {
                    "本动作完成，准备下一动作"
                }
                expandedSubtitle?.text = "$exName · $nextSetNum"
                expandedBigTimer?.setTextColor(Color.parseColor("#B8FF3C"))
                expandedBigTimer?.text = "开始训练!"
                progressBar?.visibility = View.GONE

                secondaryBtn?.text = "+30秒"
                secondaryBtn?.setOnClickListener {
                    userExpanded = false
                    onAddSeconds(30)
                }
                primaryBtn?.text = "开始本组"
                primaryBtn?.setOnClickListener {
                    userExpanded = false
                    onNextSet()
                }
                collapseBtn?.visibility = View.GONE

                if (lastPhase != TimerPhase.ALERTING) {
                    startPulse(container)
                }
            }

            TimerPhase.WORKING -> {
                stopPulse()
                (statusDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#38BDF8"))
                compactTitle?.text = "$exName · $setLabel"
                compactTimer?.setTextColor(Color.parseColor("#38BDF8"))
                compactTimer?.text = "训练中"

                expandedSubtitle?.text = "$exName · 正在进行第 ${state.currentSet}/${ex?.totalSets ?: 4} 组"
                expandedBigTimer?.setTextColor(Color.parseColor("#38BDF8"))
                expandedBigTimer?.text = "第 ${state.currentSet} 组"
                progressBar?.visibility = View.GONE

                secondaryBtn?.text = "打开主页"
                secondaryBtn?.setOnClickListener {
                    userExpanded = false
                    onOpenApp()
                }
                primaryBtn?.text = "做完休息 ${ex?.restSeconds ?: 90}s"
                primaryBtn?.setOnClickListener {
                    userExpanded = false
                    onStartRest()
                }
                collapseBtn?.visibility = View.VISIBLE
                collapseBtn?.text = "收起"
            }

            TimerPhase.IDLE -> {
                stopPulse()
            }
        }

        // 调整紧凑行宽度以配合展开态
        val rowLp = compactRow?.layoutParams
        if (rowLp != null) {
            rowLp.width = if (shouldExpand) dp(304) else dp(208)
            compactRow?.layoutParams = rowLp
        }

        expandedPanel?.visibility = if (shouldExpand) View.VISIBLE else View.GONE
        lastPhase = state.phase
    }

    private fun startPulse(target: View) {
        stopPulse()
        val sx = ObjectAnimator.ofFloat(target, View.SCALE_X, 1f, 1.035f, 1f).apply {
            repeatCount = ValueAnimator.INFINITE
            duration = 900L
        }
        val sy = ObjectAnimator.ofFloat(target, View.SCALE_Y, 1f, 1.035f, 1f).apply {
            repeatCount = ValueAnimator.INFINITE
            duration = 900L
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

    private fun createPillBackground(isAlert: Boolean, isExpanded: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(if (isExpanded) 24 else 22).toFloat()
            setColor(Color.parseColor("#0A0C10"))
            val strokeColor = when {
                isAlert -> Color.parseColor("#B8FF3C")
                isExpanded -> Color.parseColor("#2E3748")
                else -> Color.parseColor("#1F2633")
            }
            setStroke(dp(if (isAlert) 2 else 1), strokeColor)
        }
    }

    private fun createProgressDrawable(): Drawable {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(4).toFloat()
            setColor(Color.parseColor("#1E2430"))
        }
        val fg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(4).toFloat()
            setColor(Color.parseColor("#B8FF3C"))
        }
        val clip = ClipDrawable(fg, Gravity.START, ClipDrawable.HORIZONTAL)
        return LayerDrawable(arrayOf(bg, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }

    private fun createCapsuleButton(bgColor: String, textColor: String): TextView {
        return TextView(context).apply {
            gravity = Gravity.CENTER
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(textColor))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor(bgColor))
            }
        }
    }
}
