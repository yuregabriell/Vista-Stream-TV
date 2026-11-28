package com.ivor.openstream.presentation.player
import org.junit.Assert.*
import org.junit.Test
class PlaybackStartupWatchdogTest {
    @Test fun stalledConnectionFailsOnce() {
        val w = PlaybackStartupWatchdog()
        assertFalse(w.sample(0,true,0))
        assertFalse(w.sample(34_999,true,0))
        assertTrue(w.sample(35_000,true,0))
        assertFalse(w.sample(36_000,true,0))
    }
    @Test fun progressingBufferGetsMoreTimeButIsBounded() {
        val w = PlaybackStartupWatchdog()
        assertFalse(w.sample(0,true,0))
        assertFalse(w.sample(30_000,true,1000))
        assertFalse(w.sample(60_000,true,2000))
        assertTrue(w.sample(90_000,true,3000))
    }
    @Test fun pauseResetsTimer() {
        val w = PlaybackStartupWatchdog()
        w.sample(0,true,0)
        w.sample(30_000,false,0)
        assertFalse(w.sample(100_000,true,0))
        assertTrue(w.sample(135_000,true,0))
    }
}
