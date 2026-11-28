package com.ivor.openstream.presentation.player

/** Time is monotonic. A progressing buffer gets more time, but a stalled start cannot spin forever. */
internal class PlaybackStartupWatchdog(
    private val stallMs: Long = 35_000L,
    private val maxStartupMs: Long = 90_000L
) {
    private var beganAt: Long? = null
    private var lastProgressAt = 0L
    private var lastBuffered = 0L
    private var fired = false

    fun sample(nowMs: Long, waiting: Boolean, bufferedMs: Long): Boolean {
        if (!waiting) {
            beganAt = null
            fired = false
            return false
        }
        if (beganAt == null) {
            beganAt = nowMs
            lastProgressAt = nowMs
            lastBuffered = bufferedMs
            fired = false
            return false
        }
        if (bufferedMs > lastBuffered + 500L) {
            lastProgressAt = nowMs
            lastBuffered = bufferedMs
        }
        if (fired) return false
        if (nowMs - lastProgressAt >= stallMs || nowMs - beganAt!! >= maxStartupMs) {
            fired = true
            return true
        }
        return false
    }
}
