package com.netease.lite

import com.netease.lite.play.Playback
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackTest {

    @Test
    fun repeatCycle_orderOneShuffleHeart() {
        assertEquals(Playback.REPEAT_ONE, Playback.nextRepeat(Playback.REPEAT_ORDER))
        assertEquals(Playback.SHUFFLE, Playback.nextRepeat(Playback.REPEAT_ONE))
        assertEquals(Playback.HEART, Playback.nextRepeat(Playback.SHUFFLE))
        assertEquals(Playback.REPEAT_ORDER, Playback.nextRepeat(Playback.HEART))
    }

    @Test
    fun normalize_unknownFallsBackToOrder() {
        assertEquals(Playback.REPEAT_ORDER, Playback.normalize("list"))
        assertEquals(Playback.REPEAT_ORDER, Playback.normalize(""))
        assertEquals(Playback.HEART, Playback.normalize(Playback.HEART))
    }
}
