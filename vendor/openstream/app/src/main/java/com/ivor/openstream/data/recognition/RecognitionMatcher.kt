package com.ivor.openstream.data.recognition

import com.ivor.openstream.domain.model.SkipSegment
import com.ivor.openstream.domain.model.SkipType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI

internal const val SAMPLE_MS = 2_000L
internal const val SAMPLE_COUNT = 8
internal const val SCAN_LIMIT_MS = 360_000L
data class TimedHash(val positionMs: Long, val hash: Long)
data class IntroTemplate(val episode: Int, val lengthMs: Long, val hashes: List<Long>) {
    fun valid() = lengthMs in 16_000L..180_000L && hashes.size == SAMPLE_COUNT &&
        hashes.distinct().size >= 6 && hashes.none { it == 0L || it == -1L }
}

/** Small, bounded sequence matcher. Only learned intros are suggested; never auto-advance. */
class RecognitionMatcher(private val episode: Int, private val templates: List<IntroTemplate>) {
    private val samples = ArrayDeque<TimedHash>()
    private var learned = false

    fun reset() { samples.clear() }

    fun add(sample: TimedHash, knownIntro: SkipSegment?, durationMs: Long): Pair<IntroTemplate?, SkipSegment?> {
        if (sample.positionMs !in 0..SCAN_LIMIT_MS || durationMs <= 0) return null to null
        val last = samples.lastOrNull()
        if (last != null && sample.positionMs - last.positionMs !in 1_200L..2_800L) samples.clear()
        samples.addLast(sample)
        while (samples.size > SAMPLE_COUNT) samples.removeFirst()
        if (samples.size < SAMPLE_COUNT) return null to null
        val window = samples.toList()
        if (knownIntro != null) {
            val start = window.first().positionMs
            if (!learned && start in knownIntro.startMs..(knownIntro.startMs + 1_000) &&
                window.last().positionMs < knownIntro.endMs) {
                val reference = IntroTemplate(episode, knownIntro.endMs - knownIntro.startMs, window.map { it.hash })
                if (reference.valid()) {
                    learned = true
                    return reference to null
                }
            }
            return null to null
        }
        for (reference in templates.take(6)) {
            if (!reference.valid() || reference.episode == episode) continue
            if (window.map { it.hash }.distinct().size < 6) continue
            val distances = window.zip(reference.hashes) { value, ref -> java.lang.Long.bitCount(value.hash xor ref) }
            if (distances.count { it <= 8 } < 7 || distances.average() > 6.0) continue
            val start = window.first().positionMs
            val end = start + reference.lengthMs
            if (end > durationMs || end - sample.positionMs < 8_000L) continue
            // Conservative: leave 2s of margin rather than cutting the start of the story.
            return null to SkipSegment(SkipType.INTRO, start, end - 2_000L, durationMs, false)
        }
        return null to null
    }
}

/** 9x8 grayscale difference hash; low-contrast/black images are not useful fingerprints. */
fun imageHash(pixels: IntArray): Long? {
    if (pixels.size != 72) return null
    val luminance = pixels.map { ((it shr 16 and 255) * 3 + (it shr 8 and 255) * 6 + (it and 255)) / 10 }
    if ((luminance.maxOrNull() ?: 0) - (luminance.minOrNull() ?: 0) < 35) return null
    var hash = 0L
    for (y in 0..7) for (x in 0..7) {
        hash = (hash shl 1) or if (luminance[y * 9 + x] > luminance[y * 9 + x + 1]) 1L else 0L
    }
    return hash.takeUnless { it == 0L || it == -1L }
}

/** Lightweight, amplitude-independent spectral fingerprint of two seconds of mono PCM. */
fun audioHash(samples: ShortArray, rate: Int): Long? {
    if (rate !in 4_000..24_000 || samples.size < rate * 2) return null
    val mean = samples.take(rate * 2).sumOf { abs(it.toInt()).toLong() } / (rate * 2)
    if (mean < 60) return null
    val frequencies = intArrayOf(100, 200, 350, 550, 800, 1200, 1700, 2400, 3300)
    val coefficients = frequencies.map { 2.0 * cos(2.0 * PI * it.coerceAtMost(rate / 2 - 50) / rate) }
    var result = 0L
    val block = rate / 4
    for (i in 0 until 8) {
        val powers = coefficients.map { c ->
            var q1 = 0.0
            var q2 = 0.0
            for (j in 0 until block) {
                val q0 = samples[i * block + j].toDouble() + c * q1 - q2
                q2 = q1; q1 = q0
            }
            q1*q1 + q2*q2 - c*q1*q2
        }
        for (j in 0 until 8) result = (result shl 1) or if (powers[j] > powers[j+1]) 1L else 0L
    }
    return result.takeUnless { it == 0L || it == -1L }
}
