package com.babymonitor.app.util

import com.babymonitor.app.model.SleepState

data class SleepSummary(
    val state: SleepState,
    val stateDurationSec: Long,
    val totalSleepSec: Long,
    val wakeupCount: Int
)

/**
 * Tracks baby's sleep state (ASLEEP / STIRRING / AWAKE) using hysteresis over
 * sound/cry detection and motion activity, providing session sleep analytics.
 */
class SleepTracker {

    private var state: SleepState = SleepState.ASLEEP
    private var stateEnteredAtMs: Long = System.currentTimeMillis()
    private var totalSleepSec: Long = 0L
    private var wakeupCount: Int = 0

    private var activeStreakSec: Int = 0
    private var calmStreakSec: Int = 0

    fun tickOneSecond(
        soundDb: Float,
        isCrying: Boolean,
        motionScore: Float,
        soundThresholdDb: Float,
        motionThreshold: Float
    ): SleepSummary {
        val now = System.currentTimeMillis()
        val isDisturbed = isCrying ||
            soundDb >= (soundThresholdDb - 3f) ||
            motionScore >= (motionThreshold * 0.85f)

        if (isDisturbed) {
            activeStreakSec++
            calmStreakSec = 0
        } else {
            calmStreakSec++
            if (activeStreakSec > 0) activeStreakSec--
        }

        val previousState = state
        when (state) {
            SleepState.ASLEEP -> {
                totalSleepSec++
                when {
                    isCrying || activeStreakSec >= 20 -> {
                        state = SleepState.AWAKE
                        stateEnteredAtMs = now
                        wakeupCount++
                    }
                    activeStreakSec >= 4 -> {
                        state = SleepState.STIRRING
                        stateEnteredAtMs = now
                    }
                }
            }
            SleepState.STIRRING -> {
                when {
                    isCrying || activeStreakSec >= 18 -> {
                        state = SleepState.AWAKE
                        stateEnteredAtMs = now
                        wakeupCount++
                    }
                    calmStreakSec >= 25 -> {
                        state = SleepState.ASLEEP
                        stateEnteredAtMs = now
                    }
                }
            }
            SleepState.AWAKE -> {
                if (calmStreakSec >= 90) {
                    state = SleepState.ASLEEP
                    stateEnteredAtMs = now
                }
            }
        }

        if (previousState != state) {
            stateEnteredAtMs = now
        }

        return SleepSummary(
            state = state,
            stateDurationSec = ((now - stateEnteredAtMs) / 1000L).coerceAtLeast(0L),
            totalSleepSec = totalSleepSec,
            wakeupCount = wakeupCount
        )
    }

    fun reset() {
        state = SleepState.ASLEEP
        stateEnteredAtMs = System.currentTimeMillis()
        totalSleepSec = 0L
        wakeupCount = 0
        activeStreakSec = 0
        calmStreakSec = 0
    }
}
