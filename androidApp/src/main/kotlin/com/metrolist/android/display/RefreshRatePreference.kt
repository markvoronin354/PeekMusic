/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.display

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.metrolist.shared.settings.AndroidRefreshRateMode
import kotlin.math.abs

private const val IDLE_DELAY_MILLIS = 3_000L
private const val IDLE_REFRESH_RATE = 60f

/**
 * Requests the selected refresh rate for the activity window.
 * System default also lowers the rate while nobody is interacting, because Android otherwise keeps
 * a fast panel at its peak rate for something as small as a progress bar redraw.
 */
internal class RefreshRateController(
    private val activity: Activity,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val enterIdle =
        Runnable {
            idle = true
            apply()
        }
    private var mode: AndroidRefreshRateMode? = null
    private var idle = false

    fun setMode(mode: AndroidRefreshRateMode) {
        this.mode = mode
        onInteraction()
    }

    /** [ongoing] keeps the limit lifted until the next call, such as while a finger is down. */
    fun onInteraction(ongoing: Boolean = false) {
        lift()
        if (!ongoing) handler.postDelayed(enterIdle, IDLE_DELAY_MILLIS)
    }

    // Dialogs and sheets are separate windows whose touches never reach the activity.
    fun onFocusChanged(hasFocus: Boolean) {
        if (hasFocus) onInteraction() else lift()
    }

    fun release() = handler.removeCallbacks(enterIdle)

    private fun lift() {
        handler.removeCallbacks(enterIdle)
        idle = false
        apply()
    }

    private fun apply() {
        val mode = mode ?: return
        val display = activity.window.decorView.display ?: return
        val supportedRates = display.supportedModes.map { it.refreshRate }
        // Panels that only do 60 Hz are left alone, so a TV does not switch modes on every key press.
        val lowersRate = mode == AndroidRefreshRateMode.SYSTEM && idle && supportedRates.any { it > IDLE_REFRESH_RATE }
        val requestedRate =
            when (mode) {
                AndroidRefreshRateMode.SYSTEM -> if (lowersRate) resolveRate(IDLE_REFRESH_RATE, supportedRates) else 0f
                AndroidRefreshRateMode.MAXIMUM -> supportedRates.maxOrNull() ?: 0f
                AndroidRefreshRateMode.HZ_60 -> resolveRate(60f, supportedRates)
                AndroidRefreshRateMode.HZ_90 -> resolveRate(90f, supportedRates)
                AndroidRefreshRateMode.HZ_120 -> resolveRate(120f, supportedRates)
                AndroidRefreshRateMode.HZ_144 -> resolveRate(144f, supportedRates)
                AndroidRefreshRateMode.HZ_165 -> resolveRate(165f, supportedRates)
                AndroidRefreshRateMode.HZ_185 -> resolveRate(185f, supportedRates)
            }

        val windowAttributes = activity.window.attributes
        if (windowAttributes.preferredRefreshRate == requestedRate) return
        windowAttributes.preferredRefreshRate = requestedRate
        activity.window.attributes = windowAttributes
    }
}

private fun resolveRate(
    requestedRate: Float,
    supportedRates: List<Float>,
): Float =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        requestedRate
    } else {
        supportedRates.minByOrNull { abs(it - requestedRate) } ?: 0f
    }
