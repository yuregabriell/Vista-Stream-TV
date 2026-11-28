package com.ivor.openstream.data.recognition

import com.ivor.openstream.domain.model.SkipSegment
import com.ivor.openstream.domain.model.SkipType
import org.junit.Assert.*
import org.junit.Test

class RecognitionMatcherTest {
    private val hashes = List(8) { i -> java.util.Random(23L+i*7997L).nextLong() }
    private val reference = IntroTemplate(1, 90_000, hashes)

    @Test fun matchingIntroCanStartAtDifferentTime() {
        val matcher = RecognitionMatcher(2, listOf(reference))
        var match: SkipSegment? = null
        for ((i, hash) in hashes.withIndex()) match = matcher.add(TimedHash(42_000+i*2_000L, hash), null, 1_440_000).second
        assertNotNull(match)
        assertEquals(42_000L, match!!.startMs)
        assertEquals(130_000L, match.endMs)
        assertFalse(match.autoNextSafe)
    }
    @Test fun seekBreaksSequence() {
        val matcher = RecognitionMatcher(2, listOf(reference))
        hashes.forEachIndexed { i, h ->
            assertNull(matcher.add(TimedHash(i*2_000L + if(i>=4) 25_000 else 0, h), null, 1_440_000).second)
        }
    }
    @Test fun unrelatedOrSameEpisodeRejected() {
        val matcher = RecognitionMatcher(1, listOf(reference))
        hashes.forEachIndexed { i, h -> assertNull(matcher.add(TimedHash(i*2_000L,h),null,1_440_000).second) }
        val other = RecognitionMatcher(2,listOf(reference))
        hashes.forEachIndexed { i,h -> assertNull(other.add(TimedHash(i*2_000L,h.inv()),null,1_440_000).second) }
    }
    @Test fun learnsKnownIntroOnlyNearStart() {
        val matcher = RecognitionMatcher(1, emptyList())
        val intro = SkipSegment(SkipType.INTRO,30_000,120_000,1_440_000)
        var learned: IntroTemplate? = null
        hashes.forEachIndexed { i,h -> learned=matcher.add(TimedHash(30_500+i*2_000L,h),intro,1_440_000).first }
        assertEquals(reference,learned)
    }
    @Test fun blackFramesAndSilentAudioIgnored() {
        assertNull(imageHash(IntArray(72)))
        assertNull(audioHash(ShortArray(16_000),8_000))
    }
    @Test fun manualMarkersOverrideOnlyTheirType() {
        val base=listOf(SkipSegment(SkipType.INTRO,0,90_000,1_440_000),SkipSegment(SkipType.CREDITS,1_380_000,1_440_000,1_440_000,true))
        val markers=listOf(SavedMarker(SkipType.INTRO,"manual",20_000,110_000,1))
        assertEquals(20_000L,applyMarkers(base,markers,1_440_000).first().startMs)
        assertEquals(1,applyMarkers(base,listOf(SavedMarker(SkipType.INTRO,"hide",0,0,2)),1_440_000).size)
    }
}
