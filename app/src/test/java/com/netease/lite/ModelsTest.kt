package com.netease.lite

import com.netease.lite.model.parseLyrics
import com.netease.lite.model.parseSong
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {

    @Test
    fun parseSong_v3Shape() {
        val s = parseSong(
            JSONObject(
                """
                {"id":123,"name":"歌","alia":["别名"],"dt":213000,"fee":1,"st":0,"mv":9,"no":3,"cd":"01",
                 "al":{"id":7,"name":"专辑","picUrl":"http://p1.music.126.net/x.jpg"},
                 "ar":[{"id":1,"name":"甲"},{"id":2,"name":"乙"}]}
                """.trimIndent(),
            ),
        )!!
        assertEquals(123L, s.id)
        assertEquals("歌", s.name)
        assertEquals(listOf("别名"), s.alias)
        assertEquals("https://p1.music.126.net/x.jpg", s.cover)
        assertEquals(7L, s.albumId)
        assertEquals(213000L, s.duration)
        assertEquals(2, s.artists.size)
        assertEquals(3, s.trackNo)
        assertEquals(1, s.discNo)
        assertEquals("", s.discText)
    }

    @Test
    fun parseSong_oldShapeAndDiscName() {
        val s = parseSong(
            JSONObject(
                """
                {"id":5,"name":"旧","duration":1000,"disc":"disc1 万籁拂旧尘","st":-200,
                 "album":{"id":8,"name":"旧专","picUrl":"https://p2.music.126.net/y.jpg"},
                 "artists":[{"id":3,"name":"丙"}]}
                """.trimIndent(),
            ),
        )!!
        assertEquals(1000L, s.duration)
        assertEquals(1, s.discNo)
        assertEquals("disc1 万籁拂旧尘", s.discText)
        assertTrue(s.unavailable)
    }

    @Test
    fun parseSong_null() {
        assertNull(parseSong(null))
    }

    @Test
    fun parseLyrics_timesSortDedup() {
        val l = parseLyrics(
            "[00:10.50]第二句\n[00:05.123]第一句\n[00:05.123]重复\n[01:00]第三句",
            "",
        )
        assertEquals(3, l.lines.size)
        assertEquals(5123L, l.lines[0].timeMs)
        assertEquals("第一句", l.lines[0].text)
        assertEquals(10500L, l.lines[1].timeMs)
        assertEquals(60000L, l.lines[2].timeMs)
    }

    @Test
    fun parseLyrics_translationAlignByIndex() {
        val l = parseLyrics(
            "[00:01]a\n[00:02]b",
            "[00:01]甲\n[00:02]乙",
            "[00:01]ka\n[00:02]ki",
        )
        assertEquals(listOf("甲", "乙"), l.translated)
        assertEquals(listOf("ka", "ki"), l.roma)
    }

    @Test
    fun parseLyrics_translationAlignByTimeWhenCountDiffers() {
        val l = parseLyrics("[00:01]a\n[00:02]b\n[00:03]c", "[00:02]乙")
        assertEquals(listOf("", "乙", ""), l.translated)
    }

    @Test
    fun parseLyrics_empty() {
        assertTrue(parseLyrics("", "").lines.isEmpty())
        assertTrue(parseLyrics("没有时间标签", "").lines.isEmpty())
    }

    @Test
    fun parseLyrics_yrcWordTiming() {
        val l = parseLyrics(
            "[00:13.01]从不主动示弱",
            "",
            "",
            "[13010,4780](13010,660,0)从(13670,670,0)不(14370,480,0)主(14850,610,0)动(15490,330,0)示(15820,1070,0)弱",
        )
        assertEquals(1, l.lines.size)
        assertEquals(6, l.lines[0].words.size)
        assertEquals("从", l.lines[0].words[0].text)
        assertEquals(13010L, l.lines[0].words[0].startMs)
        assertEquals("弱", l.lines[0].words[5].text)
    }
}
