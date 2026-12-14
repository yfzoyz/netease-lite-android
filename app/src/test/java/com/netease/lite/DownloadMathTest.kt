package com.netease.lite

import com.netease.lite.data.downloadComplete
import com.netease.lite.data.downloadNeedBytes
import com.netease.lite.data.normalizeStoredTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadMathTest {

    @Test
    fun cdnId3Offset45() {
        // 真实样本: 源流 12326445, CDN ID3 45, 音频 12326400
        assertEquals(12326400L, normalizeStoredTotal(45, 12326445, 12326400))
        assertEquals(12326400L, downloadNeedBytes(12326445, 45, 12326445))
        assertTrue(downloadComplete(12326400, downloadNeedBytes(12326445, 45, 12326445)))
    }
}
