package com.ivor.openstream.domain.model

import androidx.annotation.StringRes
import com.ivor.openstream.R

enum class SkipType(val label: String, @StringRes val labelRes: Int) {
    INTRO("Skip intro", R.string.player_skip_intro),
    RECAP("Skip recap", R.string.player_skip_recap),
    CREDITS("Skip credits", R.string.player_skip_credits),
    PREVIEW("Skip preview", R.string.player_skip_preview)
}

/** A window for the exact episode/cut. Unverified crowd markers must not auto-advance. */
data class SkipSegment(
    val type: SkipType,
    val startMs: Long,
    val endMs: Long,
    val episodeLengthMs: Long = 0L,
    val autoNextSafe: Boolean = false
)

private const val DURATION_TOLERANCE_MS = 2_000L

/** Keep all distinct windows, reject incompatible cuts, never extrapolate unknown duration. */
fun List<SkipSegment>.forDuration(durationMs: Long): List<SkipSegment> {
    if (durationMs <= 0L) return emptyList()
    return filter {
        it.startMs >= 0 && it.endMs > it.startMs && it.startMs < durationMs &&
            it.endMs <= durationMs + DURATION_TOLERANCE_MS &&
            (it.episodeLengthMs == 0L || kotlin.math.abs(it.episodeLengthMs - durationMs) <= DURATION_TOLERANCE_MS)
    }.map { it.copy(endMs = it.endMs.coerceAtMost(durationMs)) }
        .distinctBy { Triple(it.type, it.startMs, it.endMs) }.sortedBy { it.startMs }
}

/** Source-specific timestamps take precedence per type, not over the whole episode. */
fun combineSkipSegments(source: List<SkipSegment>, catalog: List<SkipSegment>, durationMs: Long): List<SkipSegment> {
    val native = source.forDuration(durationMs)
        .map { it.copy(autoNextSafe = it.type == SkipType.CREDITS) }
    return (native + catalog.forDuration(durationMs).filter { candidate ->
        native.none { it.type == candidate.type }
    }).sortedBy { it.startMs }
}

fun List<SkipSegment>.activeAt(positionMs: Long): SkipSegment? =
    firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }

/** No early next when credits end before the media ends or another known segment follows. */
fun SkipSegment.isTerminalCredits(durationMs: Long, segments: List<SkipSegment>): Boolean =
    type == SkipType.CREDITS && autoNextSafe && durationMs > 0 &&
        endMs in (durationMs - 1_000L).coerceAtLeast(0L)..durationMs &&
        segments.none { it != this && it.startMs >= startMs && it.type != SkipType.CREDITS }
