package com.netease.lite.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * 给下载下来的 FLAC 写 Vorbis 标签 + 封面（2026-12-12）。
 *
 * 原来无损档是不写标签的：MP3 那套 ID3 不能贴到 FLAC 头上（解码器只认 `fLaC`
 * 魔数），而 CDN 给的 FLAC 本身基本是白板 —— 文件能放，但拷进车机/随身听/
 * 别的播放器就是「未知歌手 / 未知专辑 / 没封面」，和 MP3 那边差一截。
 *
 * ## 做法：收尾时重写文件头，下载过程一根汗毛不动
 *
 * FLAC 的结构是 `fLaC` + 一串元数据块 + 音频帧。STREAMINFO 必须第一块，
 * 其余顺序自由；SEEKTABLE 里的偏移是相对**第一帧音频**的，不是相对文件头，
 * 所以头变长变短都不影响寻道。于是整件事可以在「下完、往公共目录搬」那一步
 * 做：解析 .part 的元数据块，丢掉旧的 VORBIS_COMMENT / PICTURE / PADDING，
 * 拼一个新头（STREAMINFO + 我们的标签 + 封面 + 其余原块），音频帧原样接在
 * 后面。断点续传的字节账目（tag/skip/received/total）完全不参与 —— 那套账
 * 是好几轮 bug 磨出来的，为个标签去动它不值当。
 *
 * 任何一步对不上（不是 fLaC、第一块不是 STREAMINFO、块长度离谱、文件截断）
 * 一律返回 null，调用方原样复制 —— 宁可没标签，不能把下好的歌写坏。
 *
 * 字节布局先拿真文件验过（ffmpeg 生成的 FLAC 重写后 ffprobe 标签/封面全认、
 * 解码无错、音频帧逐字节未动），这里是同一套逻辑：
 *  - 块头：1 字节（最高位 = 最后一块，低 7 位 = 类型）+ 3 字节大端长度
 *  - VORBIS_COMMENT(4)：长度全是**小端**（Vorbis 家族的规矩，和 FLAC 自己的
 *    大端正好相反，写反了播放器直接当没标签）
 *  - PICTURE(6)：长度全是**大端**，图片类型 3 = 正面封面
 */
object Flac {

    data class Tags(
        val title: String,
        /** 一位歌手一条 ARTIST —— Vorbis 本来就支持同名多条，比斜杠拼串更对。 */
        val artists: List<String>,
        val album: String,
        val albumArtist: String,
        val trackNo: Int = 0,
        val discNo: Int = 0,
        /** 网抑云歌曲 id，写成自定义字段。以后本地扫描想精确认回这首歌时用得上。 */
        val songId: Long = 0,
    )

    private const val BLOCK_STREAMINFO = 0
    private const val BLOCK_PADDING = 1
    private const val BLOCK_VORBIS = 4
    private const val BLOCK_PICTURE = 6

    /** 元数据区总长上限。正常几十 KB（带封面的几百 KB），超过这个数就是文件不对劲。 */
    private const val MAX_METADATA_BYTES = 32L * 1024 * 1024

    /**
     * 读 [file] 的 FLAC 头，返回「新头字节 + 音频帧在原文件里的起始偏移」。
     *
     * 调用方把新头写进目标文件，再把原文件从偏移处原样复制过去即可。
     * 返回 null = 这份文件不适合改头，原样复制。
     */
    fun taggedHeader(file: File, tags: Tags, cover: ByteArray?): Pair<ByteArray, Long>? {
        return try {
            FileInputStream(file).buffered(64 * 1024).use { input ->
                val magic = readFully(input, 4) ?: return null
                if (!magic.contentEquals("fLaC".toByteArray(Charsets.ISO_8859_1))) return null

                val blocks = ArrayList<Pair<Int, ByteArray>>()
                var offset = 4L
                while (true) {
                    val head = readFully(input, 4) ?: return null
                    val last = (head[0].toInt() and 0x80) != 0
                    val type = head[0].toInt() and 0x7F
                    val len = ((head[1].toInt() and 0xFF) shl 16) or
                        ((head[2].toInt() and 0xFF) shl 8) or
                        (head[3].toInt() and 0xFF)
                    // 类型 127 是规范里明说「无效」的；长度把元数据区顶爆也一样不认。
                    if (type == 127 || offset + 4 + len > MAX_METADATA_BYTES) return null
                    val body = readFully(input, len) ?: return null
                    blocks.add(type to body)
                    offset += 4L + len
                    if (last) break
                }
                // STREAMINFO 必须第一块且恒为 34 字节 —— 对不上就不是我们以为的文件。
                val streamInfo = blocks.firstOrNull() ?: return null
                if (streamInfo.first != BLOCK_STREAMINFO || streamInfo.second.size != 34) return null
                // 音频帧不能是空的：头后面没东西说明文件本来就坏了，别再加工。
                if (file.length() <= offset) return null

                val kept = blocks.drop(1).filter {
                    it.first != BLOCK_PADDING && it.first != BLOCK_VORBIS && it.first != BLOCK_PICTURE
                }
                val out = ArrayList<Pair<Int, ByteArray>>()
                out.add(streamInfo)
                out.add(BLOCK_VORBIS to vorbisComment(tags))
                if (cover != null && cover.isNotEmpty()) out.add(BLOCK_PICTURE to picture(cover))
                out.addAll(kept)

                val buf = ByteArrayOutputStream()
                buf.write("fLaC".toByteArray(Charsets.ISO_8859_1))
                out.forEachIndexed { i, (type, body) ->
                    buf.write((if (i == out.lastIndex) 0x80 else 0) or type)
                    buf.write((body.size shr 16) and 0xFF)
                    buf.write((body.size shr 8) and 0xFF)
                    buf.write(body.size and 0xFF)
                    buf.write(body)
                }
                buf.toByteArray() to offset
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** VORBIS_COMMENT 块体。长度一律小端，字段是 `键=值` 的 UTF-8。 */
    private fun vorbisComment(tags: Tags): ByteArray {
        val fields = ArrayList<Pair<String, String>>()
        if (tags.title.isNotBlank()) fields.add("TITLE" to tags.title)
        tags.artists.filter { it.isNotBlank() }.forEach { fields.add("ARTIST" to it) }
        if (tags.album.isNotBlank()) fields.add("ALBUM" to tags.album)
        if (tags.albumArtist.isNotBlank()) fields.add("ALBUMARTIST" to tags.albumArtist)
        // 0 = 未知，不写 —— 写个「第 0 首」比不写更糟，和 ID3 那边同一口径。
        if (tags.trackNo > 0) fields.add("TRACKNUMBER" to tags.trackNo.toString())
        if (tags.discNo > 0) fields.add("DISCNUMBER" to tags.discNo.toString())
        if (tags.songId > 0) fields.add("NETEASE_SONG_ID" to tags.songId.toString())

        val out = ByteArrayOutputStream()
        val vendor = "netease-lite-android".toByteArray(Charsets.UTF_8)
        writeLe32(out, vendor.size)
        out.write(vendor)
        writeLe32(out, fields.size)
        for ((key, value) in fields) {
            val entry = "$key=$value".toByteArray(Charsets.UTF_8)
            writeLe32(out, entry.size)
            out.write(entry)
        }
        return out.toByteArray()
    }

    /** PICTURE 块体。长度一律大端；宽高抠不出来就写 0（规范允许，播放器自己会量）。 */
    private fun picture(cover: ByteArray): ByteArray {
        val (mime, width, height) = imageInfo(cover)
        val out = ByteArrayOutputStream()
        writeBe32(out, 3) // 3 = 正面封面
        val mimeBytes = mime.toByteArray(Charsets.ISO_8859_1)
        writeBe32(out, mimeBytes.size)
        out.write(mimeBytes)
        writeBe32(out, 0) // 描述：空
        writeBe32(out, width)
        writeBe32(out, height)
        writeBe32(out, 24) // 色深
        writeBe32(out, 0) // 索引色数：真彩色写 0
        writeBe32(out, cover.size)
        out.write(cover)
        return out.toByteArray()
    }

    /** 按魔数认格式并抠宽高。封面走 [Id3.coverUrl] 强制出 JPEG，PNG 只是兜底。 */
    private fun imageInfo(b: ByteArray): Triple<String, Int, Int> {
        fun at(i: Int) = if (i in b.indices) b[i].toInt() and 0xFF else 0
        // PNG：IHDR 里宽高是固定偏移的大端 32 位。
        if (b.size >= 24 && at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47) {
            val w = (at(16) shl 24) or (at(17) shl 16) or (at(18) shl 8) or at(19)
            val h = (at(20) shl 24) or (at(21) shl 16) or (at(22) shl 8) or at(23)
            return Triple("image/png", w, h)
        }
        // JPEG：顺着段走，SOF0/SOF2 里有高和宽（注意顺序是先高后宽）。
        if (b.size >= 4 && at(0) == 0xFF && at(1) == 0xD8) {
            var i = 2
            while (i + 9 < b.size) {
                if (at(i) != 0xFF) { i++; continue }
                val marker = at(i + 1)
                if (marker == 0xC0 || marker == 0xC2) {
                    val h = (at(i + 5) shl 8) or at(i + 6)
                    val w = (at(i + 7) shl 8) or at(i + 8)
                    return Triple("image/jpeg", w, h)
                }
                // 无长度的标记（填充、RST、SOI/EOI）只占 2 字节。
                i += if (marker == 0x01 || marker in 0xD0..0xD9) 2
                else 2 + ((at(i + 2) shl 8) or at(i + 3))
            }
        }
        return Triple("image/jpeg", 0, 0)
    }

    private fun readFully(input: InputStream, n: Int): ByteArray? {
        if (n < 0) return null
        val buf = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = input.read(buf, read, n - read)
            if (r <= 0) return null
            read += r
        }
        return buf
    }

    private fun writeLe32(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 24) and 0xFF)
    }

    private fun writeBe32(out: ByteArrayOutputStream, v: Int) {
        out.write((v shr 24) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write(v and 0xFF)
    }
}
