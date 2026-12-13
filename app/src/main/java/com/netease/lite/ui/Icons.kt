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
                "M11.2 20.2C6.2 16.9 3.4 13.9 3.4 10.4 3.4 7.6 5.4 5.5 7.8 5.5c1.4 0 2.7.7 3.4 1.9.7-1.2 2-1.9 3.4-1.9 2.4 0 4.4 2.1 4.4 4.9 0 3.5-2.8 6.5-7.8 9.8z",
            ).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.5f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
        addPath(
            pathData = PathParser().parsePathString(
                "M11.2 9.4c.16 1.7.5 2.45 2 2.85-1.5.4-1.84 1.15-2 2.85-.16-1.7-.5-2.45-2-2.85 1.5-.4 1.84-1.15 2-2.85z",
            ).toNodes(),
            fill = SolidColor(Color.Black),
            stroke = null,
        )
        addPath(
            pathData = PathParser().parsePathString(
                "M19.9 1.9c.13 1.35.4 1.95 1.6 2.3-1.2.35-1.47.95-1.6 2.3-.13-1.35-.4-1.95-1.6-2.3 1.2-.35 1.47-.95 1.6-2.3z",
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
    val HeartFilled = icon(
        "heart",
        "M16.273 2.024c-1.524 0-2.859.403-4.047 1.44-.127.111-.312.111-.439 0-1.188-1.037-2.523-1.44-4.047-1.44-2.39 0-6.235 2.625-6.235 7.548 0 5.021 5.795 9.955 10.349 12.39.096.052.21.052.306 0 4.553-2.434 10.349-7.369 10.349-12.39 0-4.923-3.845-7.548-6.235-7.548z",
    )
    /** 喜欢（空心）：官方那颗更圆更宽的心形，描边 1.6（参考仓库细线比例）。 */
    val HeartOutline = icon(
        "heartOutline",
        "M16.27 2.004c-1.524 0-2.86.403-4.048 1.441-.127.111-.312.111-.439 0-1.188-1.037-2.524-1.441-4.048-1.441C5.344 2.004 1.497 4.63 1.497 9.554c0 5.022 5.797 9.959 10.352 12.394.096.052.21.052.306 0 4.555-2.435 10.352-7.371 10.352-12.394C22.507 4.63 18.661 2.004 16.27 2.004zM12.002 20.535C7.488 17.998 2.81 13.587 2.81 9.555c0-4.153 3.157-6.237 4.924-6.237 1.318 0 2.3.345 3.184 1.117a1.646 1.646 0 0 0 1.083.407c.398 0 .782-.144 1.083-.407.885-.772 1.867-1.117 3.185-1.117 1.767 0 4.924 2.084 4.924 6.237 0 4.033-4.678 8.444-9.192 10.98z",
    )

    val Download = icon("download", "M11 3h2v9h3l-4 4-4-4h3zM5 18h14v2H5z")
    val Next = icon("next", "M15 6h2v12h-2zM5 18V6l9 6z")
    /** 评论：圆形描边气泡 + 左下小尾巴 + 两行（2026-12-12 参考
     *  flutter_cloud_music 的 detail_icn_cmt 比例自己重画，线宽 1.5）。 */
    val Comment = icon(
        "comment",
        "M 6.788 9.188 c -0.412 0 -0.746 0.334 -0.746 0.746 0 0.412 0.334 0.746 0.746 0.746 H 17.241 c 0.412 0 0.746 -0.334 0.746 -0.746 0 -0.412 -0.334 -0.746 -0.747 -0.746 H 6.788 z M 12 14.414 H 6.788 c -0.412 0 -0.746 0.334 -0.746 0.746 0 0.412 0.334 0.746 0.746 0.746 h 6.341 c 0.412 0 0.746 -0.334 0.746 -0.746 s -0.334 -0.747 -0.747 -0.746 H 12 z M 21.71 11.995 c -0.39 0 -0.715 0.3 -0.744 0.689 -0.161 2.136 -1.07 4.122 -2.601 5.652 C 16.671 20.03 14.419 20.963 12.023 20.963 c -0.008 0 -0.016 -0 -0.024 -0 v 0 l -0.47 0 c 0.05 0.003 0.098 0.005 0.146 0.007 -0.055 -0.002 -0.109 -0.004 -0.164 -0.007 H 4.278 c -0.656 0 0.33 -1.44 0.416 -1.797 0.173 -0.719 0.158 -1.554 -0.165 -2.227 a 2.282 2.282 0 0 0 -0.087 -0.166 c -0.038 -0.064 -0.066 -0.117 -0.107 -0.177 -0.025 -0.044 -0.051 -0.079 -0.077 -0.124 -0.761 -1.314 -1.198 -2.838 -1.201 -4.462 h -0 c 0 -2.396 0.933 -4.648 2.627 -6.341 1.53 -1.53 3.516 -2.44 5.652 -2.601 0.389 -0.029 0.689 -0.354 0.689 -0.744 0 -0.433 -0.367 -0.777 -0.799 -0.745 C 5.821 1.986 1.563 6.5 1.563 12.009 c 0.003 1.9 0.514 3.681 1.402 5.215 0.033 0.057 0.06 0.109 0.102 0.167 0.026 0.044 0.056 0.085 0.086 0.136 0.656 1.126 -0.638 2.085 -0.653 3.178 -0.013 0.952 0.556 1.751 1.672 1.751 H 12 v -0 l 0 0 c 5.52 0.012 10.046 -4.25 10.455 -9.663 0.033 -0.431 -0.312 -0.799 -0.745 -0.799 z M 11.745 20.973 c 0.004 0 0.009 0 0.014 0 -0.005 -0 -0.009 -0 -0.014 -0 z",
    )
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

    val PlayerPlay = playerIcon(
        "playerPlay",
        "M7.5 5.8l11.5 6.2-11.5 6.2z" to false,
    )
    val PlayerPause = playerIcon(
        "playerPause",
        "M6.6 6.4a1.5 1.5 0 0 1 1.5-1.5h1.6a1.5 1.5 0 0 1 1.5 1.5v11.2a1.5 1.5 0 0 1-1.5 1.5H8.1a1.5 1.5 0 0 1-1.5-1.5zM12.8 6.4a1.5 1.5 0 0 1 1.5-1.5h1.6a1.5 1.5 0 0 1 1.5 1.5v11.2a1.5 1.5 0 0 1-1.5 1.5h-1.6a1.5 1.5 0 0 1-1.5-1.5z" to false,
    )
    val PlayerNext = playerIcon(
        "playerNext",
        "M5 6l12 6L5 18z" to false,
        "M15.2 6h2.3v12h-2.3z" to false,
    )
    val PlayerPrev = playerIcon(
        "playerPrev",
        "M19 6L7 12 19 18z" to false,
        "M6.5 6h2.3v12H6.5z" to false,
    )
    // 循环：圆角方框 C 形箭头，右上开口带小三角（官方截图 + 参考仓库同形）。
    val PlayerLoop = playerIcon(
        "playerLoop",
        "M20 13.5v1A5.5 5.5 0 0 1 14.5 20h-5A5.5 5.5 0 0 1 4 14.5v-5A5.5 5.5 0 0 1 9.5 4h7" to true,
        "M15.6 1.9l4.6 2.6-4.6 2.6z" to false,
    )
    val PlayerLoopOne = playerIcon(
        "playerLoopOne",
        "M20 13.5v1A5.5 5.5 0 0 1 14.5 20h-5A5.5 5.5 0 0 1 4 14.5v-5A5.5 5.5 0 0 1 9.5 4h7" to true,
        "M15.6 1.9l4.6 2.6-4.6 2.6z" to false,
        "M10.9 10l1.6-1.2v6.4" to true,
    )
    val PlayerShuffle = playerIcon(
        "playerShuffle",
        "M3.8 6.2c5.2 0 6.8 11.6 12 11.6" to true,
        "M3.8 17.8c5.2 0 6.8-11.6 12-11.6" to true,
        "M15.4 3.7l4.4 2.5-4.4 2.5z" to false,
        "M15.4 15.3l4.4 2.5-4.4 2.5z" to false,
    )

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
    val Search = icon("search", "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z")
    val Close = icon("close", "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z")
    val ArrowBack = icon("arrowBack", "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z")
    // 「正在播放」页用它收起：那是从下往上升起来的一页，向下的箭头比向左的返回箭头
    // 更贴切（路径是 Material 的 expand_more）。
    val ChevronDown = icon("chevronDown", "M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z")

    // 汉堡：桌面版没有这个图标（它的侧栏永远摊在左边），手机端要靠它把抽屉叫出来。
    val Menu = icon("menu", "M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z")
    /** 队列：官方摆法，左上小三角 + 右边横线 + 下面两条长线。 */
    val Queue = icon("queue", "M3 4.5l6 3-6 3zM12 6.5h9v2h-9zM3 12.5h18v2H3zM3 18.5h18v2H3z")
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
