package com.example.phoneapp.ui

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import com.example.phoneapp.R

/**
 * Shared Blink motion & micro-interaction helpers for tactile button feedback,
 * staggered card entrances, ambient hero pulses, and validation shakes.
 */
object UiAnimations {

    private val overshoot = OvershootInterpolator(2.1f)
    private val decelerate = DecelerateInterpolator(1.6f)
    private val smoothWave = AccelerateDecelerateInterpolator()

    /**
     * Applies springy button press animations, input focus lift, staggered entrance,
     * and subtle floating pulse on hero artwork within a screen or fragment root.
     */
    fun enhanceScreen(root: View, animateEntrance: Boolean = true) {
        attachInteractiveControls(root)

        if (animateEntrance) {
            animateStaggeredEntrance(root)
        }

        // Gentle breathing pulse on app logo if present
        root.findViewById<View?>(R.id.ivAppLogo)?.let { logo ->
            startFloatingPulse(logo, scalePeak = 1.06f, floatDp = 5f, durationMs = 2200L)
        }

        // Subtle ambient sway on auth wave artwork if present
        root.findViewById<View?>(R.id.ivAuthWave)?.let { wave ->
            startAmbientWaveDrift(wave)
        }

        // Pulse hero illustrations inside blue hero banners
        pulseHeroIllustrations(root)
    }

    /**
     * Recursively wires springy touch-down / overshoot-release scale + haptic feedback
     * onto every Button and focus-lift onto every EditText in [root].
     */
    fun attachInteractiveControls(root: View) {
        when (root) {
            is Button -> attachButtonBounce(root)
            is EditText -> attachInputFocusLift(root)
            is ViewGroup -> {
                for (i in 0 until root.childCount) {
                    attachInteractiveControls(root.getChildAt(i))
                }
            }
        }
    }

    /**
     * Enhances a ListView item card with subtle press scale and button bounce on nested buttons.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun attachInteractiveRow(rowView: View) {
        rowView.animate().cancel()
        rowView.scaleX = 1f
        rowView.scaleY = 1f
        attachInteractiveControls(rowView)
        if (rowView.getTag(R.id.tag_blink_row_animated) == true) return
        rowView.setTag(R.id.tag_blink_row_animated, true)

        rowView.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(0.975f)
                        .scaleY(0.975f)
                        .setDuration(100L)
                        .setInterpolator(decelerate)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(200L)
                        .setInterpolator(overshoot)
                        .start()
                }
            }
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachButtonBounce(button: View) {
        if (button.getTag(R.id.tag_blink_button_animated) == true) return
        button.setTag(R.id.tag_blink_button_animated, true)

        button.setOnTouchListener { v, event ->
            if (!v.isEnabled) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(0.93f)
                        .scaleY(0.93f)
                        .alpha(0.92f)
                        .setDuration(95L)
                        .setInterpolator(decelerate)
                        .start()
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(240L)
                        .setInterpolator(overshoot)
                        .start()
                }
            }
            false
        }
    }

    private fun attachInputFocusLift(editText: EditText) {
        if (editText.getTag(R.id.tag_blink_input_animated) == true) return
        editText.setTag(R.id.tag_blink_input_animated, true)

        val existingListener = editText.onFocusChangeListener
        editText.setOnFocusChangeListener { v, hasFocus ->
            existingListener?.onFocusChange(v, hasFocus)
            v.animate().cancel()
            v.animate()
                .scaleX(if (hasFocus) 1.015f else 1f)
                .scaleY(if (hasFocus) 1.015f else 1f)
                .translationZ(if (hasFocus) dp(v, 3f) else 0f)
                .setDuration(180L)
                .setInterpolator(decelerate)
                .start()
        }
    }

    /**
     * Plays a crisp celebratory scale pop on a view when an action succeeds or toggles.
     */
    fun animatePulseTap(view: View) {
        view.animate().cancel()
        val popX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.08f, 0.96f, 1f)
        val popY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 1.08f, 0.96f, 1f)
        AnimatorSet().apply {
            playTogether(popX, popY)
            duration = 300L
            interpolator = decelerate
            start()
        }
    }

    /**
     * Plays a horizontal shake on error messages or invalid inputs.
     */
    fun animateErrorShake(view: View) {
        val d = dp(view, 8f)
        ObjectAnimator.ofFloat(
            view,
            View.TRANSLATION_X,
            0f, -d, d, -d * 0.7f, d * 0.7f, -d * 0.35f, d * 0.35f, 0f,
        ).apply {
            duration = 380L
            start()
        }
    }

    /**
     * Staggers the entrance of direct child cards/sections in a container.
     */
    fun animateStaggeredEntrance(root: View) {
        val container = findPrimaryContentColumn(root) ?: return
        val offset = dp(container, 18f)
        var step = 0
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            if (child.visibility != View.VISIBLE) continue
            child.alpha = 0f
            child.translationY = offset
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay((step * 55L).coerceAtMost(320L))
                .setDuration(300L)
                .setInterpolator(decelerate)
                .start()
            step++
        }
    }

    /**
     * Starts a gentle continuous float & scale pulse on a logo or hero illustration,
     * automatically cancelled when the view detaches from its window.
     */
    fun startFloatingPulse(
        view: View,
        scalePeak: Float = 1.05f,
        floatDp: Float = 4f,
        durationMs: Long = 2100L,
    ) {
        if (view.getTag(R.id.tag_blink_pulse_animator) is Animator) return

        val scaleX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, scalePeak).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val scaleY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, scalePeak).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val floatY = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 0f, -dp(view, floatDp)).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }

        val set = AnimatorSet().apply {
            playTogether(scaleX, scaleY, floatY)
            duration = durationMs
            interpolator = smoothWave
            start()
        }
        view.setTag(R.id.tag_blink_pulse_animator, set)
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    if (!set.isStarted) set.start()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    set.cancel()
                }
            },
        )
    }

    private fun startAmbientWaveDrift(wave: View) {
        if (wave.getTag(R.id.tag_blink_pulse_animator) is Animator) return

        val scaleY = ObjectAnimator.ofFloat(wave, View.SCALE_Y, 1f, 1.035f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val alpha = ObjectAnimator.ofFloat(wave, View.ALPHA, 0.94f, 1f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val set = AnimatorSet().apply {
            playTogether(scaleY, alpha)
            duration = 3200L
            interpolator = smoothWave
            start()
        }
        wave.setTag(R.id.tag_blink_pulse_animator, set)
        wave.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    if (!set.isStarted) set.start()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    set.cancel()
                }
            },
        )
    }

    private fun pulseHeroIllustrations(root: View) {
        if ((root is ImageView) && (root.id != R.id.ivAppLogo) && (root.id != R.id.ivAuthWave)) {
            val lp = root.layoutParams
            val minHeroPx = dp(root, 48f).toInt()
            if (lp != null && lp.width >= minHeroPx && lp.height >= minHeroPx) {
                startFloatingPulse(root, scalePeak = 1.07f, floatDp = 3f, durationMs = 2400L)
            }
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                pulseHeroIllustrations(root.getChildAt(i))
            }
        }
    }

    private fun findPrimaryContentColumn(root: View): ViewGroup? {
        if (root !is ViewGroup) return null
        if (root.childCount == 1) {
            val onlyChild = root.getChildAt(0)
            if (onlyChild is ViewGroup) {
                // Handle ScrollView -> FrameLayout (ivAuthWave + content LinearLayout) in Login/Register
                if (onlyChild is FrameLayout && onlyChild.childCount == 2 && onlyChild.getChildAt(1) is ViewGroup) {
                    return onlyChild.getChildAt(1) as ViewGroup
                }
                return onlyChild
            }
        }
        return root
    }

    private fun dp(view: View, value: Float): Float =
        value * view.resources.displayMetrics.density
}
