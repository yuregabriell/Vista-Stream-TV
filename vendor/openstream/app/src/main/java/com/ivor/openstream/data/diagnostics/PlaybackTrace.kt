package com.ivor.openstream.data.diagnostics

import android.os.SystemClock

/** Small in-process trace, independent of the noisy Android logcat buffer.
 * Only fixed event names, numeric counters and exception class names. Never URLs,
 * request headers, email addresses, subtitles, media titles or tokens.
 */
internal object PlaybackTrace {
    private const val LIMIT = 240
    private val entries = ArrayDeque<String>(LIMIT)
    @Synchronized fun add(event: String) {
        if (entries.size >= LIMIT) entries.removeFirst()
        entries.addLast("+${SystemClock.elapsedRealtime()}ms ${event.take(240)}")
    }
    @Synchronized fun snapshot(): String = entries.joinToString("\n").ifEmpty { "(no playback events recorded)" }
}
