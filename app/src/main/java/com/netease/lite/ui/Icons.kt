package com.netease.lite.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * 图标表。
 *
 * 桌面版用内联 SVG（`renderer/js/views.js:7-41` 的 `ICON`）；Compose 用
 * [ImageVector]。这里不是「照着重画一遍」而是**逐个把原 path 抄过来**：
 * 两端的图标形状必须一模一样，否则同一个「红心」在桌面和手机上长得不同，
 * 用户会以为点错了地方。
 *
 * 颜色一律留空（`SolidColor(Color.Black)` 填充 + 由 `Icon(tint=)` 上色），
 * 这样五款皮肤只需要在调用点给 tint，不必为每款皮肤再建一套图标。
 *
 * 描边类图标（[HeartOutline] / [Eye]）在 SVG 里写的是 `fill="none"
 * stroke="currentColor"`，Compsoe 里对应 `stroke = SolidColor(...)`。
 */
object Icons {

    private fun icon(
        name: String,
        pathData: String,
        stroke: Boolean = false,
        strokeWidth: Float = 1.7f,
    ): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        val nodes = PathParser().parsePathString(pathData).toNodes()
        builder.addPath(
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
            pathData = nodes,
            fill = if (stroke) null else SolidColor(Color.Black),
            stroke = if (stroke) SolidColor(Color.Black) else null,
            strokeLineWidth = strokeWidth,
        )
        return builder.build()
    }

    /**
     * 心动模式：空心心 + 正中一颗瘦四角星（2026-12-12 Tanaka 对着官方截图定的版）。
     *
     * 官方那颗是空心心带小星星，这里按本应用的画法重画：24 网格、单色 tint。
     * 心是描边（1.9，比「喜欢」那颗 1.7 略粗，贴合旁边实心图标的重量）、
     * 星是实心，所以是表里唯一一颗双路径图标。星心对准心的**视觉**重心
     * 而不是几何中心 —— 心尖在下，按几何中心放看起来偏上（样板上验过一轮）。
     * 和正下方「喜欢」的空心心靠这颗星 + 强调色区分。
     */
    val HeartMode: ImageVector = ImageVector.Builder(
        name = "heartMode",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(
                "M13.9 5.5c-.8.2-1.5.7-1.9 1.5C10.8 5.2 8.5 4.8 6.8 6 4.9 7.4 4.4 10 5.4 12.3c1.1 2.7 3.9 5.2 6.6 7.2 2.7-2 5.5-4.5 6.6-7.2.4-1 .4-2.1.1-3",
            ).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.6f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
        addPath(
            pathData = PathParser().parsePathString(
                "M12 9.2c.25 1.9.85 2.75 2.7 3.1-1.85.35-2.45 1.2-2.7 3.1-.25-1.9-.85-2.75-2.7-3.1 1.85-.35 2.45-1.2 2.7-3.1z",
            ).toNodes(),
            fill = SolidColor(Color.Black),
            stroke = null,
        )
        addPath(
            pathData = PathParser().parsePathString(
                "M17.2 4.9c.14 1 .44 1.44 1.43 1.64-.99.2-1.29.64-1.43 1.64-.14-1-.44-1.44-1.43-1.64.99-.2 1.29-.64 1.43-1.64z",
            ).toNodes(),
            fill = SolidColor(Color.Black),
            stroke = null,
        )
    }.build()

    /** 播放页下载：描边圆角箭头 + 托盘（2026-12-12 Tanaka：「下载按钮好丑」，
     *  原来那颗实心粗箭头压在壁纸上像个路标。列表里的实心版不动）。 */
    val DownloadLine: ImageVector = ImageVector.Builder(
        name = "downloadLine",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(
                "M12 3.5v10M7.5 9.5l4.5 4.5 4.5-4.5M4.5 16.5v2A2.5 2.5 0 007 21h10a2.5 2.5 0 002.5-2.5v-2",
            ).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
    }.build()

    val Play = icon("play", "M7 4l13 8-13 8z")
    val Add = icon("add", "M11 5h2v6h6v2h-6v6h-2v-6H5v-2h6z")

    /** 取消收藏用减号，跟收藏的加号成对。 */
    val Minus = icon("minus", "M5 11h14v2H5z")

    // 收藏前后同一颗心同一个大小（2026-12-12 Tanaka）：实心和空心
    // 共用同一条路径，只差填充/描边，点下去不许变大变小。
    val HeartFilled = icon("heart", "M15.612,3C18.937,3 21.6,6.021 21.6,9.72C21.6,12.776 20.155,15.386 17.164,18.003C16.139,18.9 15.035,19.752 13.891,20.538C13.522,20.791 13.168,21.024 12.836,21.233C12.665,21.341 12.52,21.43 12.428,21.484C12.164,21.639 11.837,21.639 11.573,21.484C11.481,21.43 11.336,21.341 11.164,21.233C10.833,21.024 10.478,20.791 10.11,20.538C8.966,19.752 7.862,18.9 6.836,18.003C3.845,15.386 2.4,12.776 2.4,9.72C2.4,6.021 5.063,3 8.388,3C9.707,3 10.968,3.481 12,4.358C13.033,3.481 14.294,3 15.612,3Z")
    /** 喜欢（空心）：官方那颗更圆更宽的心形，描边 1.6（参考仓库细线比例）。 */
    val HeartOutline = icon("heartOutline", "M7.2,17.6C4.3,15 2.9,12.6 2.9,9.7C2.9,6.2 5.4,3.5 8.4,3.5C9.6,3.5 10.7,3.9 11.7,4.7L12,5L12.3,4.7C13.2,3.9 14.4,3.5 15.6,3.5C18.6,3.5 21.1,6.2 21.1,9.7C21.1,12.6 19.8,15 16.8,17.6C15.8,18.5 14.7,19.3 13.6,20.1C13.2,20.3 12.3,21 12.2,21C12.1,21.1 12,21.1 11.9,21C11.8,20.9 10.8,20.3 10.5,20.1C9.3,19.4 8.2,18.5 7.2,17.6Z", stroke = true, strokeWidth = 1.5f)

    val Download = icon("download", "M11 3h2v9h3l-4 4-4-4h3zM5 18h14v2H5z")
    val Next = icon("next", "M15 6h2v12h-2zM5 18V6l9 6z")
    /** 评论：圆形描边气泡 + 左下小尾巴 + 两行（2026-12-12 参考
     *  flutter_cloud_music 的 detail_icn_cmt 比例自己重画，线宽 1.5）。 */
    val Comment = playerIcon("comment", "M3.581,20.185L3.59,20.166L3.598,20.146C3.676,19.938 3.882,19.495 4.239,18.775C4.442,18.365 4.56,17.983 4.528,17.571C4.497,17.169 4.329,16.806 4.105,16.427C3.318,15.095 2.9,13.538 2.9,11.899C2.9,6.873 6.974,2.799 12,2.799C17.026,2.799 21.1,6.873 21.1,11.899C21.1,16.82 17.188,20.846 12.268,20.995L4.138,20.999C4.138,20.999 4.138,20.999 4.137,20.999C3.807,20.999 3.54,20.731 3.54,20.402C3.54,20.305 3.563,20.222 3.581,20.185Z" to true, "M7.5,14.296H14.707" to true, "M7.5,9.499L16.497,9.509" to true)
    /** 心动推荐双星标：一大一小瘦四角星，小的在右上角（官方同款）。 */
    val SparklePair = icon(
        "sparklePair",
        "M9 3c.35 3.9 1.05 5.65 4.4 6.6-3.35.95-4.05 2.7-4.4 6.6-.35-3.9-1.05-5.65-4.4-6.6C7.95 8.65 8.65 6.9 9 3zM17.5 1.5c.2 2.2.6 3.15 2.5 3.7-1.9.55-2.3 1.5-2.5 3.7-.2-2.2-.6-3.15-2.5-3.7 1.9-.55 2.3-1.5 2.5-3.7z",
    )
    // ------------------------------------------------ 播放页图标（参考项目风格）
    // 2026-12-12 Tanaka：播放页所有图标参考 AIYO77/flutter_cloud_music
    // （高度还原官方）。只照它的形状/线宽/比例自己画矢量，不拷素材：
    // 播放/暂停是细圈 + 小三角/双竖条，上下首是空心三角 + 竖线，
    // 循环是圆角 C 形箭头，随机是双曲线交叉。
    private fun playerIcon(
        name: String,
        vararg paths: Pair<String, Boolean>, // 路径 to 是否描边（false=填充）
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        for ((d, stroke) in paths) {
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = if (stroke) null else SolidColor(Color.Black),
                stroke = if (stroke) SolidColor(Color.Black) else null,
                strokeLineWidth = 1.5f,
                strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
                strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
            )
        }
    }.build()

    val PlayerPlay = playerIcon("playerPlay", "M17.443,13.776C18.749,12.953 18.749,11.048 17.443,10.224L9.042,4.925C7.643,4.043 5.821,5.048 5.821,6.701L5.821,17.3C5.821,18.953 7.643,19.958 9.042,19.076L17.443,13.776Z" to false)
    val PlayerPause = playerIcon("playerPause", "M15.555,4.8C14.627,4.8 13.875,5.445 13.875,6.24V17.76C13.875,18.555 14.627,19.2 15.555,19.2H16.32C17.248,19.2 18,18.555 18,17.76V6.24C18,5.445 17.248,4.8 16.32,4.8H15.555Z" to false, "M7.68,4.8C6.752,4.8 6,5.445 6,6.24V17.76C6,18.555 6.752,19.2 7.68,19.2H8.445C9.373,19.2 10.125,18.555 10.125,17.76V6.24C10.125,5.445 9.373,4.8 8.445,4.8H7.68Z" to false)
    val PlayerNext = playerIcon("playerNext", "M18.345,20.4C17.873,20.4 17.49,20.017 17.49,19.545V12.803L8.02,18.776C6.622,19.658 4.8,18.653 4.8,17V6.994C4.8,5.341 6.622,4.336 8.02,5.218L17.49,11.191V4.455C17.49,3.983 17.873,3.6 18.345,3.6C18.818,3.6 19.201,3.983 19.201,4.455L19.201,19.545C19.201,20.017 18.818,20.4 18.345,20.4Z" to false)
    val PlayerPrev = playerIcon("playerPrev", "M5.655,20.4C6.128,20.4 6.511,20.017 6.511,19.545V12.803L15.981,18.776C17.379,19.658 19.201,18.653 19.201,17V6.994C19.201,5.341 17.379,4.336 15.981,5.218L6.511,11.191V4.455C6.511,3.983 6.128,3.6 5.655,3.6C5.183,3.6 4.8,3.983 4.8,4.455L4.8,19.545C4.8,20.017 5.183,20.4 5.655,20.4Z" to false)
    // 循环：圆角方框 C 形箭头，右上开口带小三角（官方截图 + 参考仓库同形）。
    val PlayerLoop = playerIcon("playerLoop", "M18.441,5.157C18.796,5.382 18.796,5.899 18.441,6.123L16.478,7.364C16.098,7.605 15.602,7.331 15.602,6.881V4.399C15.602,3.949 16.098,3.676 16.478,3.916L18.441,5.157Z" to false, "M21.9,12.564C21.9,16.375 18.811,19.464 15,19.464H9C5.189,19.464 2.1,16.375 2.1,12.564C2.1,8.753 5.189,5.664 9,5.664L15.78,5.647" to true)
    val PlayerLoopOne = playerIcon("playerLoopOne", "M10.8,11.184L12.429,9.6V15" to true, "M18.441,5.157C18.796,5.382 18.796,5.899 18.441,6.123L16.478,7.364C16.098,7.605 15.602,7.331 15.602,6.881V4.399C15.602,3.949 16.098,3.676 16.478,3.916L18.441,5.157Z" to false, "M21.9,12.564C21.9,16.375 18.811,19.464 15,19.464H9C5.189,19.464 2.1,16.375 2.1,12.564C2.1,8.753 5.189,5.664 9,5.664L15.78,5.647" to true)
    val PlayerShuffle = playerIcon("playerShuffle", "M18.432,18.371C18.266,18.371 17.467,18.371 16.035,18.371C13.688,18.371 12.495,16.651 11.552,14.477M9.532,9.479C8.487,7.349 7.042,5.677 4.333,5.677C3.822,5.677 3.378,5.677 3,5.677" to true, "M21.398,18.022C21.666,18.193 21.669,18.469 21.398,18.642L18.769,20.322C18.501,20.494 18.284,20.372 18.284,20.05V16.615C18.284,16.293 18.498,16.169 18.769,16.342L21.398,18.022Z" to true, "M21.398,5.358C21.666,5.53 21.669,5.805 21.398,5.979L18.769,7.658C18.501,7.83 18.284,7.708 18.284,7.386V3.951C18.284,3.629 18.498,3.505 18.769,3.678L21.398,5.358Z" to false, "M3,18.371C3.166,18.371 3.965,18.371 5.397,18.371C11.773,18.371 9.632,5.677 17.1,5.677C17.61,5.677 18.054,5.677 18.432,5.677" to false)

    val Album = icon("album", "M12 2a10 10 0 100 20 10 10 0 000-20zm0 13a3 3 0 110-6 3 3 0 010 6z")
    val Artist = icon("artist", "M12 12a5 5 0 100-10 5 5 0 000 10zm0 2c-5 0-9 2.7-9 6v2h18v-2c0-3.3-4-6-9-6z")
    val Copy = icon("copy", "M8 3h9v2H8zm-3 3h12v15H5zm2 2v11h8V8z")
    val Trash = icon("trash", "M9 3h6v2H9zM4 6h16v2H4zm2 3h12v12H6zm3 2v8h2V11zm4 0v8h2V11z")
    val Radio = icon("radio", "M3 6h18v3H3zm0 5h18v9H3zm3 3v3h5v-3z")

    /** 与底栏随机播放按钮同一套双箭头交叉图形，保证两处图标一致。 */
    val Shuffle = icon(
        "shuffle",
        "M17 3l4 4-4 4V8h-2.2l-2.3 3-1.3-1.7L13.4 6H17V3zM3 6h4.3l2.5 3.3-1.3 1.7L6.6 8H3V6zm14 8v-3l4 4-4 4v-3h-3.6l-2.2-3 1.3-1.7L14.8 14H17zM3 16h3.6l2.2-3 1.3 1.7-2.5 3.3H3v-2z",
    )

    val Chart = icon("chart", "M4 20h3V10H4zm6.5 0h3V4h-3zM17 20h3v-6h-3z")
    val Podcast = icon(
        "podcast",
        "M12 2a10 10 0 00-4 19.2V19a8 8 0 1110 0v2.2A10 10 0 0012 2zm0 5a5 5 0 00-2 9.6V21a1 1 0 002 0v-4.4A5 5 0 0012 7zm0 3a2 2 0 100 4 2 2 0 000-4z",
    )
    val Palette = icon(
        "palette",
        "M12 3a9 9 0 000 18c1.1 0 2-.9 2-2 0-.5-.2-1-.5-1.3-.3-.4-.5-.8-.5-1.2 0-1.1.9-2 2-2h2.3A4.7 4.7 0 0022 9.8C22 6 17.5 3 12 3zM7.5 12a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm3-4a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm5 0a1.5 1.5 0 110-3 1.5 1.5 0 010 3zm3 4a1.5 1.5 0 110-3 1.5 1.5 0 010 3z",
    )
    val Gear = icon(
        "gear",
        "M12 8a4 4 0 100 8 4 4 0 000-8zm0 6a2 2 0 110-4 2 2 0 010 4zm8.9-2c0-.5-.05-1-.14-1.47l2.02-1.5-2-3.46-2.35.94a7.9 7.9 0 00-2.55-1.48L15.5 2h-4l-.38 2.53a7.9 7.9 0 00-2.55 1.48l-2.35-.94-2 3.46 2.02 1.5a7.9 7.9 0 000 2.94l-2.02 1.5 2 3.46 2.35-.94a7.9 7.9 0 002.55 1.48L11.5 22h4l.38-2.53a7.9 7.9 0 002.55-1.48l2.35.94 2-3.46-2.02-1.5c.09-.47.14-.97.14-1.47z",
    )
    val MiniV = icon(
        "miniV",
        "M7 3h10a4 4 0 014 4v10a4 4 0 01-4 4H7a4 4 0 01-4-4V7a4 4 0 014-4zm0 2a2 2 0 00-2 2v10a2 2 0 002 2h10a2 2 0 002-2V7a2 2 0 00-2-2H7zm3 3h4a2 2 0 012 2v3a2 2 0 01-2 2h-4a2 2 0 01-2-2V10a2 2 0 012-2z",
    )
    val MiniH = icon(
        "miniH",
        "M3 7a4 4 0 014-4h10a4 4 0 014 4v10a4 4 0 01-4 4H7a4 4 0 01-4-4V7zm2 0v10a2 2 0 002 2h10a2 2 0 002-2V7a2 2 0 00-2-2H7a2 2 0 00-2 2zm3 3h4a2 2 0 012 2v1a2 2 0 01-2 2H8a2 2 0 01-2-2v-1a2 2 0 012-2z",
    )
    val Check = icon("check", "M9.6 16.2L5.4 12l-1.4 1.4 5.6 5.6L20.4 8.2 19 6.8z")
    val Slider = icon(
        "slider",
        "M4 11h9v2H4zm13-6h3v2h-3zM4 5h9v2H4zm13 12h3v2h-3zM4 17h9v2H4zm11-8a2 2 0 11-4 0 2 2 0 014 0zm0 12a2 2 0 11-4 0 2 2 0 014 0z",
    )
    val Layers = icon("layers", "M12 3l9 5-9 5-9-5zm0 2.3L6.4 8 12 10.7 17.6 8zM3 13l9 5 9-5-1.8-1-7.2 4-7.2-4z")
    val Info = icon("info", "M12 2a10 10 0 100 20 10 10 0 000-20zm1 15h-2v-6h2zm0-8h-2V7h2z")
    val Eye = icon(
        "eye",
        "M2.5 12S6 6.5 12 6.5 21.5 12 21.5 12 18 17.5 12 17.5 2.5 12 2.5 12zm9.5 3a3 3 0 110-6 3 3 0 010 6z",
        stroke = true,
        strokeWidth = 1.8f,
    )
    val Grip = icon("grip", "M9 6h2v2H9zm4 0h2v2h-2zM9 11h2v2H9zm4 0h2v2h-2zM9 16h2v2H9zm4 0h2v2h-2z")
    val Folder = icon("folder", "M3 5h6l2 2h10v12H3zm2 4v8h14V9z")
    val CheckAll = icon("checkAll", "M3 5h6l2 2h10v12H3zm2 4v8h14V9zM5.5 12l1.4-1.4 2.1 2.1 4.6-4.6L15 9.5l-6 6z")

    // ---------------------------------------------------- 系统常见的那些
    // 这几个在 Material 官方图标集里都有，但引 material-icons-core 要多一个依赖，
    // 而我们本来就有一张 SV G 表要维护 —— 顺手抄进来，省得为了五个图标多一个包。
    // （路径取自 Google Material Icons 的标准 24dp 网格，Apache-2.0。）
    val More = icon("more", "M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z")
    val Search = playerIcon("search", "M10.894,10.894m-7.994,0a7.994,7.994 0,1 1,15.988 0a7.994,7.994 0,1 1,-15.988 0" to true, "M16.74,16.708L21.276,21.276" to true)
    val Close = icon("close", "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z")
    val ArrowBack = icon("arrowBack", "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z")
    // 「正在播放」页用它收起：那是从下往上升起来的一页，向下的箭头比向左的返回箭头
    // 更贴切（路径是 Material 的 expand_more）。
    val ChevronDown = icon("chevronDown", "M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z")

    // 汉堡：桌面版没有这个图标（它的侧栏永远摊在左边），手机端要靠它把抽屉叫出来。
    val Menu = icon("menu", "M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z")
    /** 队列：官方摆法，左上小三角 + 右边横线 + 下面两条长线。 */
    val Queue = playerIcon("queue", "M3.377,8.363L7.073,5.934C7.154,5.884 7.2,5.8 7.2,5.7C7.2,5.6 7.154,5.516 7.073,5.466L3.377,3.037C3.296,2.988 3.205,2.988 3.125,3.037C3.046,3.087 3,3.171 3,3.27V8.13C3,8.229 3.046,8.313 3.125,8.363C3.205,8.412 3.296,8.412 3.377,8.363Z" to true)
    // 「最近播放」原来错用了 Comment（对话气泡）—— 侧栏里那个气泡图标怎么看都是
    // 「评论」，与桌面版的时钟箭头不是一回事。路径是 Material 的 history。
    val History = icon("history", "M13 3a9 9 0 00-9 9H1l3.89 3.89.07.14L9 12H6a7 7 0 117 7 6.9 6.9 0 01-4.9-2.05l-1.42 1.42A9 9 0 1013 3zm-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8z")
    val Refresh = icon("refresh", "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-8 8s3.58 8 8 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z")
    val Delete = icon("delete", "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z")

    // ---------------------------------------------------- 播放模式三态（第⑧点）
    // 用户要求「播放模式由顺序、随机、循环三个模式的图标组合而成」，即这一颗按钮
    // 要按当前模式换图标，而不是一直显示「列表循环」四个字。
    // 三个图形各取 Material 的标准 24dp 路径，与桌面版 `ICON.repeat*` 同源。

    /**
     * 顺序播放：一遍放完就停（`Player.REPEAT_MODE_OFF`）—— 循环箭头被划掉。
     *
     * **必须与 [RepeatList] 长得不一样**。这两个常量原来是同一份路径（复制粘贴
     * 时只改了常量名），于是「顺序播放」和「列表循环」在界面上是同一个图形，
     * 用户点着这颗按钮看不出自己切到了哪一档 —— 而 m45788 第⑧点要的正是
     * 「顺序、随机、循环三个模式的图标」。划线之后三态才真的三态。
     *
     * 「带斜杠的循环箭头」用的也是桌面版当初那个 `#iconRepeatOff` 的形态
     * （`app.js` 的 `syncRepeatUI` 注释里提到过它，后来因为随机模式误点亮被删掉；
     * 移动端三档同钮，它才是顺序播放该有的样子）。
     */
    val RepeatOff = icon(
        "repeatOff",
        "M2 5.27 3.28 4 20 20.72 18.73 22l-3-3H7v3l-4-4 4-4v3h6.73L7 10.27V11H5V8.27zM17 13h2v4.18l-2-2zm0-8V2l4 4-4 4V7H8.82l-2-2z",
    )

    /** 列表循环：放完从头再来（`Player.REPEAT_MODE_ALL`）。 */
    val RepeatList = icon("repeatList", "M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z")

    /**
     * 单曲循环：同一首反复播（`Player.REPEAT_MODE_ONE`）—— 循环箭头里一个「1」。
     *
     * 用户 m03577 第⑥点：「单曲循环模式图标错误，且单曲循环模式不起作用」。
     * 图标错是因为上一轮砍档时把这一档整个删了，只剩顺序 / 列表循环 / 随机，
     * 用户看到的「第四档」其实是列表循环的样子。路径是 Material 的 repeat_one，
     * 与桌面版 `#iconRepeatOne` 同源。
     */
    val RepeatOne = icon(
        "repeatOne",
        "M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4zm-4-2V9h-1l-2 1v1h1.5v4H13z",
    )

    /** 改名（第⑫点「编辑名称」）。 */
    val Edit = icon("edit", "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 000-1.41l-2.34-2.34a1 1 0 00-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z")

    /** 移动到别的歌单（第⑪点）。 */
    val Move = icon("move", "M20 6h-8l-2-2H4a2 2 0 00-2 2v12a2 2 0 002 2h16a2 2 0 002-2V8a2 2 0 00-2-2zm-3 9h-3v3h-2v-3H9v-2h3V9h2v3h3v2z")

    /** 歌手简介（第⑭点）。 */
    val Bio = icon("bio", "M4 4h16v2H4zm0 4h16v2H4zm0 4h10v2H4zm0 4h10v2H4zm14.5-2.5a2.5 2.5 0 100-5 2.5 2.5 0 000 5zM20 20h-2v-1.2c0-1-.8-1.8-1.8-1.8h-1.4c-1 0-1.8.8-1.8 1.8V20H11v-1.2c0-2.1 1.7-3.8 3.8-3.8h1.4c2.1 0 3.8 1.7 3.8 3.8V20z")

    /** 关注歌手 / 关注用户（第⑭点）。 */
    val PersonAdd = icon("personAdd", "M15 12a4 4 0 100-8 4 4 0 000 8zm0 2c-3.3 0-6 1.8-6 4v2h12v-2c0-2.2-2.7-4-6-4zM6 10V7H4v3H1v2h3v3h2v-3h3v-2H6z")
}
