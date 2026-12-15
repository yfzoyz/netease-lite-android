package com.netease.lite.ui

import androidx.activity.compose.BackHandler
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.key
import androidx.compose.ui.zIndex
import coil.Coil
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netease.lite.AppViewModel
import com.netease.lite.Route
import com.netease.lite.data.Prefs
import com.netease.lite.model.LyricLine
import com.netease.lite.model.Song
import com.netease.lite.play.Playback
import kotlin.math.abs
import kotlin.math.exp

/**
 * 「正在播放」整页：大封面 + 可拖动的进度条 + 逐行歌词。
 *
 * 为什么要有这一页：迷你播放条只能切歌和暂停，看歌词、拖到某一句、点红心都得
 * 有个落脚的地方。桌面版是靠底栏点开的大播放页承担这件事，手机端同理。
 *
 * 两个取舍：
 *  - 封面用固定方形而不是随屏幕宽度拉伸 —— 平板 800dp 宽时一张拉满的封面会把
 *    歌词和控制键挤出屏幕。
 *  - 循环模式不再是三个按钮，而是**同一颗按钮轮换三种图标**
 *    （顺序播放 / 单曲循环 / 随机播放）。播放模式是「当前在哪一档」的状态，不是三个动作；
 *    并排三颗按钮既占位置，又让人以为要按对应那颗才生效。
 *    文字标签（[Playback.repeatLabel]）降级成 `contentDescription`，读屏仍然读得到。
 *    三档的口径见用户 m00001 第④点：只保留顺序、单曲循环、随机（详见 [Playback.normalize]）。
 *
 * 进度条拖动：`positionMs` 每 500ms 被心跳刷新一次，如果直接把它绑给 Slider，
 * 手指按着的时候会被心跳拽回去。所以拖动期间用本地 [dragPos]，松手才 seek
 * （松手才 seek 也顺带避免了拖动过程中一路发 seek 请求）。
 */
@Composable
fun NowPlayingPage(vm: AppViewModel) {
    val s = skin
    val song = vm.player.currentSong

    // 系统返回手势等价于页面上的收起箭头：走的是同一条回退栈。
    BackHandler(enabled = true) { vm.goBack() }

    if (song == null) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(Icons.ChevronDown, s.text1, { vm.goBack() })
                Text("正在播放", color = s.text0, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            EmptyState("还没有在播放的歌曲", "到任意一个列表里点一首歌就会出现在这里。")
        }
        return
    }

    val isPlaying = vm.player.isPlaying
    val swipeX = remember { androidx.compose.animation.core.Animatable(0f) }
    // 切歌过渡冻结: vm.next() 是异步的 (播放器回调才换 song), 若动画到位就
    // 立刻把 swipeX 归零, 旧唱片会闪回中间一帧再换新歌 (Tanaka 2026-12-15
    // 「滑动中间图片重合时图片会闪」.126 没修好就是这个)。改为: 动画到位后
    // 记下目标队列下标, 播放器真正换到那首之前唱片层按旧下标+旧偏移冻结
    // 渲染 (下一首已在中间), 换到的同一帧偏移直接按 0 算, 无跳变帧。
    var pendingTargetIndex by remember { mutableStateOf<Int?>(null) }
    // 拖动状态单独记, 不拿 swipeX==0 当开关: 拖动中偏移穿过 0 的那一帧
    // 旋转/唱针会误判成已回位而重启, 播放时中间图就闪 (Tanaka 2026-12-15
    // 「播放时才出现, 暂停就不会闪」)。暂停时本来就不转, 所以不闪。
    var discDragging by remember { mutableStateOf(false) }
    var pendingFromIndex by remember { mutableStateOf(0) }
    LaunchedEffect(song.id) { swipeX.snapTo(0f); pendingTargetIndex = null; discDragging = false }
    LaunchedEffect(pendingTargetIndex) {
        val target = pendingTargetIndex ?: return@LaunchedEffect
        kotlinx.coroutines.delay(2000)
        if (pendingTargetIndex == target && vm.player.queueIndex != target) {
            // 播放器没换过去 (队列变化等): 滑回来, 别把唱片冻在半路
            pendingTargetIndex = null
            swipeX.animateTo(0f, androidx.compose.animation.core.tween(400))
            discDragging = false
        }
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // 控制按钮切歌也要有滑动切换动画 (Tanaka 2026-12-15): 和手滑同一条路,
    // 先把唱片滑一整屏宽 (400ms 减速), 到位再让播放器换歌, 冻结逻辑同上。
    val switchScreenPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    fun animateSwitch(dir: Int) {
        if (discDragging || pendingTargetIndex != null) return
        val qiNow = vm.player.queueIndex
        val target = qiNow + dir
        if (target !in vm.player.queue.indices) {
            if (dir < 0) vm.previous() else vm.notify("已经是最后一首了")
            return
        }
        discDragging = true
        scope.launch {
            swipeX.animateTo(
                -dir * switchScreenPx,
                androidx.compose.animation.core.tween(400, easing = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)),
            )
            pendingFromIndex = qiNow
            pendingTargetIndex = target
            if (dir > 0) vm.next() else vm.previous()
        }
    }
    val liked = vm.likedIds[song.id] == true
    val duration = vm.player.durationMs.coerceAtLeast(0L)
    var dragPos by remember(song.id) { mutableStateOf(-1L) }
    val shownPos = if (dragPos >= 0) dragPos else vm.player.positionMs
    var menuOpen by remember { mutableStateOf(false) }
    var qualityOpen by remember { mutableStateOf(false) }

    // 2026-12-12 改版（Tanaka 拿官方截图定的）：封面全屏壁纸 + 自动取色，
    // 点图切歌词、点歌词空白切回来，控制键纯白无红圆。这一页从此不跟
    // 五款皮肤走 —— 壁纸就是皮肤，其它页面照常。歌词态跨歌保持（官方也是：
    // 你在看歌词，下一首还是歌词），所以不带 song.id 的 key。
    var lyricsMode by remember { mutableStateOf(false) }
    // 译/音切换（2026-12-12 Tanaka 官方截图）：歌词面左下「译/音」
    // 胶囊，译文和罗马音二选一，记本机。
    var romaMode by remember { mutableStateOf(vm.prefs.lyricRoma) }
    val showLyrics = vm.prefs.showLyrics
    val inLyrics = lyricsMode && showLyrics

    // 封面取色两档（2026-12-12 Tanaka「图片顶部取色较浅，底部取色较深」):
    // 官方整页是个纵向渐变：上面取封面上半截的浅色，下面取下半截的深色，
    // 不是一个纯色。换歌时两色都缓动过去而不是跳变。
    val target = rememberCoverColors(song.cover)
    val bgTop by animateColorAsState(target.first, tween(600), label = "npBgTop")
    val bgBottom by animateColorAsState(target.second, tween(600), label = "npBgBottom")
    val ctx = LocalContext.current

    // 背景渐变的停靠点对齐封面几何（2026-12-12 修接缝）：封面顶在 84dp、
    // 高 54% 屏高，遮罩上下缘溶到纯 bgTop/bgBottom。若背景渐变按整屏
    // 走，封面底边（屏高约六成处）背景还没走到 bgBottom，遮罩底边就比
    // 下面背景深一截，亮封面下留一条横向接缝。让背景在封面顶边之前
    // 保持 bgTop、到封面底边正好走完 bgBottom 并保持，两边严丝合缝。
    val screenHDp = LocalConfiguration.current.screenHeightDp.toFloat()
    val coverTopFrac = 84f / screenHDp
    val coverBottomFrac = coverTopFrac + 0.54f
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to bgTop,
                coverTopFrac to bgTop,
                (coverTopFrac + coverBottomFrac) / 2f to
                    androidx.compose.ui.graphics.lerp(bgTop, bgBottom, 0.5f),
                coverBottomFrac to bgBottom,
                1f to bgBottom,
            ),
        ),
    ) {
        // ------------------------------------------------------ 壁纸层
        // 两态共用一张封面、两种处理，交叉淡化：
        //  - 封面态：铺满宽度贴顶（伸进状态栏），下缘渐变溶进取出来的底色，
        //    顶部压一点暗罩让收起箭头在浅色封面上也看得清。
        //  - 歌词态：同一张图模糊压暗铺满全屏。模糊不用 Modifier.blur
        //    （API 31 以下直接失效，minSdk 是 26），而是让 Coil 只解 32px
        //    的小图再拉满屏 —— 放大本身就是模糊，还省内存。
        // 壁纸层直接切（2026-12-12 Tanaka：点图切歌词有道白影往下收）。
        // 之前是 AnimatedContent 交叉淡化：封面淡出的半秒里露出底下亮底色，
        // 歌词那层黑渐变又是从上往下压的，看起来就是一道白影往下收。
        // 官方也是直接切，壁纸不淡化，只换内容。
        if (!inLyrics) {
                // 高度给到屏高 54%（2026-12-12 Tanaka：「图片太偏上了」后又
                // 「专辑图片放得太大了」：66% -> 54%）。Crop 居中裁，主体落在
                // 屏幕中上部，渐变带也够长。
                val coverH = LocalConfiguration.current.screenHeightDp.dp * 0.54f  // 2026-12-12 Tanaka: 封面太大了, 66% -> 54%
                // 2026-12-12 Tanaka「图片放中间上下渐变」: 封面不再贴顶，
                // 顶栏下方留 84dp 再开始放图（对照官方：图顶在顶栏下面、
                // 图底在六成处），上沿也从底色溶进来，不再是硬切的图片顶边。
                Box(
                    Modifier.fillMaxWidth().padding(top = 148.dp).height(coverH) // 对照官方截图: 唱片中心在屏高42.6%, 比之前低约3%
,
                    contentAlignment = Alignment.Center,
                ) {
                    // 按歌 id 记: 切歌同一帧角度就是 0, 不等 effect 下一帧才归零闪一下
                    val angle = remember(song.id) { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(song.id, isPlaying, discDragging, pendingTargetIndex) {
                        if (isPlaying && !discDragging && pendingTargetIndex == null) {
                            while (true) {
                                angle.animateTo(angle.value + 360f, androidx.compose.animation.core.tween(20000, easing = androidx.compose.animation.core.LinearEasing))
                                angle.snapTo(angle.value % 360f)
                            }
                        }
                    }
                    val disc = LocalConfiguration.current.screenWidthDp.dp * 0.84f // 官方 fl.B 屏宽78%, Tanaka 2026-12-15 整个留声机放大一号 -> 84% (摆臂/磨砂底都按 disc 等比放大)
                    Box(Modifier.size(disc * 1.08f), contentAlignment = Alignment.Center) {
                    // 磨砂透明底固定不动, 唱片在上面滑 (Tanaka 2026-12-15 纠正)
                    // 官方两层: 外圈略大, 内圈和唱片一样大 (Tanaka 官方截图)。
                    // 黑胶图四周有一圈羽化阴影, 实体黑盘只有图宽的约 91.4%,
                    // 磨砂底按实体黑盘对齐, 不然内圈看着比唱片大一圈。
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.netease.lite.R.drawable.vinyl_disc_mask), contentDescription = null, modifier = Modifier.size(disc))
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.netease.lite.R.drawable.vinyl_disc_mask), contentDescription = null, modifier = Modifier.size(disc * 0.914f))
                    val swPx = with(androidx.compose.ui.platform.LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
                    val qq = vm.player.queue
                    val pending = pendingTargetIndex
                    val qi = if (pending != null && vm.player.queueIndex != pending) pendingFromIndex else vm.player.queueIndex
                    val effSwipe = if (pending != null && vm.player.queueIndex == pending) 0f else swipeX.value
                    // 上一首/当前/下一首三张唱片按队列下标 key 住常驻:
                    // 切歌时下一首那张直接变当前, 封面 painter 不重建不重载,
                    // 中间图不再闪一帧空白 (Tanaka 2026-12-15 播放时闪图)。
                    // 官方: 封面转, 黑胶环不转 (smallAlbumDisc 是 stableView 反向抵消)
                    for (idx in (qi - 1)..(qi + 1)) {
                        key(idx) {
                            val ns = qq.getOrNull(idx)
                            val nc = ns?.cover
                            Box(
                                Modifier.size(disc * 1.08f)
                                    .zIndex(if (idx == qi) 1f else 0f)
                                    .graphicsLayer { translationX = effSwipe + (idx - qi) * swPx },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!nc.isNullOrEmpty()) {
                                    AsyncImage(
                                        model = remember(ctx, nc) {
                                            ImageRequest.Builder(ctx).data(sizedCoverUrl(nc, 400.dp)).size(640).crossfade(false).build()
                                        },
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(disc * 0.63f).clip(androidx.compose.foundation.shape.CircleShape)
                                            .then(
                                                if (idx == qi) Modifier.graphicsLayer {
                                                    rotationZ = angle.value
                                                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                                                } else Modifier,
                                            ),
                                    )
                                }
                                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.netease.lite.R.drawable.vinyl_ring), contentDescription = null, modifier = Modifier.size(disc))
                            }
                        }
                    }

                        // 唱臂: 官方参数 (PlayerVinylViewHolder + fl.a + gdy.webp 实测)
                        // 宽=0.455*唱片直径, 居中, 抬起-25度/300ms, 支点(宽/2, 高*0.12)
                        val needleAngle by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (isPlaying && !discDragging && pendingTargetIndex == null) 0f else -25f,
                            animationSpec = androidx.compose.animation.core.tween(300),
                            label = "needle",
                        )
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(com.netease.lite.R.drawable.vinyl_needle),
                            contentDescription = null,
                            // 摆臂大小不动 (Tanaka 2026-12-15): 留声机放大只放大唱片,
                            // 摆臂按放大前的 78% 基准算尺寸和位置。
                            modifier = Modifier.align(Alignment.TopCenter).zIndex(2f)
                                .offset(y = (-LocalConfiguration.current.screenWidthDp.dp * 0.78f * 0.217f))
                                .size(
                                    LocalConfiguration.current.screenWidthDp.dp * 0.78f * 0.571f,
                                    LocalConfiguration.current.screenWidthDp.dp * 0.78f * 0.512f,
                                )
                                .graphicsLayer {
                                    rotationZ = needleAngle
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.12f)
                                },
                        )
                    }
                }
            } else {
                // 歌词态只用取出来的底色、不放图（2026-12-12 Tanaka 定）：
                // 模糊壁纸再暗也有明暗块，长歌词读着累。纯色再压一档黑，
                // 和封面态同色系，切过去不跳。
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.62f),
                            0.45f to Color.Black.copy(alpha = 0.38f),
                            1f to Color.Black.copy(alpha = 0.22f),
                        ),
                    ),
                )
        }

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // -------------------------------------------------- 顶部
            Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
                IconButton(Icons.ChevronDown, Color.White, { vm.goBack() })
                if (inLyrics) {
                    // 歌词态顶部居中歌名 + 歌手（封面态它们在下方大字区，不重复）。
                    Column(
                        Modifier.align(Alignment.TopCenter).padding(horizontal = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            song.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            song.artistText,
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                } else {
                    // 2026-12-12 Tanaka「顶部歌曲，显示的是歌手名或者专辑名」:
                    // 封面态顶栏官方放的是歌名（That's sad 那张就是歌名居中），
                    // 不是写死的「歌曲」二字。歌名居中、单行省略，两边留 56dp
                    // 别撞到收起箭头和 ⋯。
                    Text(
                        song.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.Center)
                            .padding(horizontal = 56.dp),
                    )
                }
                // 右上角改搜索 (Tanaka 2026-12-15), ⋯ 菜单挪到评论右边
                Box(Modifier.align(Alignment.TopEnd)) {
                    IconButton(Icons.Search, Color.White, { vm.go(Route.Search) })
                }
            }

            // -------------------------------------------------- 中部：点图 / 歌词
            if (inLyrics) {
                LyricPanel(vm, Modifier.weight(1f), romaMode) { lyricsMode = false }
            } else {
                // 封面区整块可点切歌词。无水波纹：整屏闪一下水波纹很廉价，
                // 切换本身的淡化就是反馈。设置里关了歌词就不接点击。
                val swipeScreenPx = with(androidx.compose.ui.platform.LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
                var dragStartMs = 0L
                Box(
                    Modifier.weight(1f).fillMaxWidth()                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragStartMs = System.currentTimeMillis(); discDragging = true },
                                onDragCancel = { scope.launch { swipeX.animateTo(0f, androidx.compose.animation.core.tween(400)); discDragging = false } },
                                onDragEnd = {
                                    // 官方 PlayerDiscViewFlipper: 过半屏或甩动速度>1.7px/ms 才切, 400ms减速整屏
                                    val t = swipeX.value
                                    val vel = t / maxOf(1L, System.currentTimeMillis() - dragStartMs).toFloat()
                                    val ease = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)
                                    scope.launch {
                                        val qiNow = vm.player.queueIndex
                                        if ((t < -swipeScreenPx / 2 || vel < -1.7f) && qiNow + 1 < vm.player.queue.size) {
                                            swipeX.animateTo(-swipeScreenPx, androidx.compose.animation.core.tween(400, easing = ease))
                                            pendingFromIndex = qiNow; pendingTargetIndex = qiNow + 1; vm.next()
                                        } else if ((t > swipeScreenPx / 2 || vel > 1.7f) && qiNow > 0) {
                                            swipeX.animateTo(swipeScreenPx, androidx.compose.animation.core.tween(400, easing = ease))
                                            pendingFromIndex = qiNow; pendingTargetIndex = qiNow - 1; vm.previous()
                                        } else {
                                            swipeX.animateTo(0f, androidx.compose.animation.core.tween(400, easing = ease)); discDragging = false
                                            if ((t < -swipeScreenPx / 2 || vel < -1.7f) && qiNow + 1 >= vm.player.queue.size) vm.notify("已经是最后一首了")
                                        }
                                    }
                                },
                            ) { _, drag -> scope.launch { swipeX.snapTo(swipeX.value + drag) } }
                        }.then(
                        if (showLyrics) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { lyricsMode = true }
                        } else {
                            Modifier
                        },
                    ),
                )
                // 歌名区（官方位置：左对齐大字，红心在右边）
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        var copyTitleOpen by remember { mutableStateOf(false) }
                        // 歌名大字过长滚动（2026-12-12 Tanaka：滚动的是
                        // 大字歌名，不只是小字歌手名）。
                        NameMarquee(
                            song.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.combinedClickable(
                                onClick = {},
                                onLongClick = { copyTitleOpen = true },
                            ),
                        )
                        // 名称复制 (2026-12-12 Tanaka, 对照官方): 长按歌名在标题上方
                        // 弹出黑色小气泡, 三项: 复制歌曲名 / 复制艺人名 / 复制专辑名。
                        // 之前的大对话框 + 右边那个方框复制图标都不要了。
                        if (copyTitleOpen) {
                            NameCopyPopup(
                                items = listOfNotNull(
                                    "复制歌曲名" to song.name,
                                    "复制艺人名" to song.artistText,
                                    song.albumName.takeIf { it.isNotEmpty() }
                                        ?.let { "复制专辑名" to it },
                                ),
                                onPick = { value ->
                                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                        as android.content.ClipboardManager
                                    cm.setPrimaryClip(
                                        android.content.ClipData.newPlainText("netease-lite", value),
                                    )
                                    copyTitleOpen = false
                                    vm.notify("已复制")
                                },
                                onDismiss = { copyTitleOpen = false },
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        // 歌手 / 专辑仍可点（旧版第⑩⑬点），只是换成白字。
                        val firstArtist = song.artists.firstOrNull { it.id > 0 }
                        // 歌手名小字不滚动（2026-12-12 Tanaka 定），
                        // 过长省略号；滚动的只有大字歌名。
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                song.artistText,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false).then(
                                    if (firstArtist != null) {
                                        Modifier.clip(RoundedCornerShape(999.dp))
                                            .clickable { vm.openArtistChoice(song) }
                                            .padding(vertical = 2.dp)
                                    } else {
                                        Modifier.padding(vertical = 2.dp)
                                    },
                                ),
                            )
                            // 歌手关注胶囊（官方同款位置，2026-12-15 接入关注数接口）
                            if (firstArtist != null && vm.songArtistId == firstArtist.id) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = if (vm.songArtistFollowed) 0.35f else 0.7f),
                                            RoundedCornerShape(999.dp),
                                        )
                                        .clickable { vm.toggleSongArtistFollow() }
                                        .padding(horizontal = 9.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        if (vm.songArtistFollowed) "已关注" else "+ 关注",
                                        color = Color.White.copy(alpha = if (vm.songArtistFollowed) 0.6f else 0.95f),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    // 红心/评论贴右、与歌名+歌手两行居中对齐（2026-12-12
                    // Tanaka 对照官方截图定的摆放）。
                    Spacer(Modifier.width(6.dp))
                    SocialIcon(
                        if (liked) Icons.HeartFilled else Icons.HeartOutline,
                        if (liked) Color(0xFFEC4141) else Color.White,
                        vm.songLikedDesc.ifEmpty { socialCount(vm.songLikedCount) },
                        { vm.toggleLike(song) },
                        "喜欢",
countOffsetX = 17.5.dp,
                        biteRadius = 5.dp,
                        
                        countOffsetY = 7.dp,
                    )
                    Spacer(Modifier.width(2.dp))
                    // 评论盒收窄占位, 让收藏/评论靠向三粒点 (图标本身不裁)
                    Box(Modifier.width(34.dp)) {
                        SocialIcon(
                            Icons.Comment,
                            Color.White.copy(alpha = 0.9f),
                            socialCount(vm.songCommentCount),
                            { vm.go(Route.Comments("song", song.id, song.name)) },
                            "评论",
                        )
                    }
                    // ⋯ 菜单在评论右边 (Tanaka 2026-12-15); 评论盒右边有空位,
                    // 三粒点占位恢复 38dp 防裁切, 靠拢靠收窄评论占位。
                    Box(Modifier.width(38.dp), contentAlignment = Alignment.Center) {
                        IconButton(Icons.More, Color.White, { menuOpen = true })
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // 进度条上方一行只在歌词态留（2026-12-12 Tanaka 定）：
            // 播放页下载按钮不要了，封面态红心/评论已挪到歌手名那一行，
            // 这一行封面态整行去掉、不留空行。歌词态没有歌名区，
            // 左边「译」字开关、右边红心 + 评论照旧。
            if (inLyrics) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 歌词面「译/音」胶囊（2026-12-12 Tanaka 官方截图）：
                    // 白圈描边，选中那字白而粗、另一个灰，点一下切换。
                    Row(
                        Modifier.size(width = 58.dp, height = 26.dp)
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .clickable {
                                romaMode = !romaMode
                                vm.prefs.lyricRoma = romaMode
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            "译",
                            color = if (!romaMode) Color.White else Color.White.copy(alpha = 0.45f),
                            fontSize = 13.sp,
                            fontWeight = if (!romaMode) FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(
                            " / ",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 11.sp,
                        )
                        Text(
                            "音",
                            color = if (romaMode) Color.White else Color.White.copy(alpha = 0.45f),
                            fontSize = 13.sp,
                            fontWeight = if (romaMode) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    SocialIcon(
                        if (liked) Icons.HeartFilled else Icons.HeartOutline,
                        if (liked) Color(0xFFEC4141) else Color.White,
                        vm.songLikedDesc.ifEmpty { socialCount(vm.songLikedCount) },
                        { vm.toggleLike(song) },
                        "喜欢",
countOffsetX = 17.5.dp,
                        biteRadius = 5.dp,
                        
                        countOffsetY = 7.dp,
                    )
                    Spacer(Modifier.width(2.dp))
                    // 评论盒收窄占位, 让收藏/评论靠向三粒点 (图标本身不裁)
                    Box(Modifier.width(34.dp)) {
                        SocialIcon(
                            Icons.Comment,
                            Color.White.copy(alpha = 0.9f),
                            socialCount(vm.songCommentCount),
                            { vm.go(Route.Comments("song", song.id, song.name)) },
                            "评论",
                        )
                    }
                    // ⋯ 菜单在评论右边 (Tanaka 2026-12-15); 评论盒右边有空位,
                    // 三粒点占位恢复 38dp 防裁切, 靠拢靠收窄评论占位。
                    Box(Modifier.width(38.dp), contentAlignment = Alignment.Center) {
                        IconButton(Icons.More, Color.White, { menuOpen = true })
                    }
                }
            }

            // -------------------------------------------------- 进度条
            // 官方是细白线 + 小圆点。Material3 Slider 是粗轨道大滑块，
            // 换肤也改不细，所以自己画：2dp 线、7dp 点，触摸区给足 28dp 高。
            // 手势一个循环搞定点按与拖动：按下就跟手、松手才 seek
            // （和旧版同一条纪律，拖动中不一路发 seek）。
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
                val frac = if (duration > 0) {
                    (shownPos.toFloat() / duration).coerceIn(0f, 1f)
                } else {
                    0f
                }
                BoxWithConstraints(
                    Modifier.fillMaxWidth().height(28.dp)
                        .pointerInput(duration) {
                            if (duration <= 0) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                fun at(x: Float) {
                                    dragPos = ((x / size.width).coerceIn(0f, 1f) * duration).toLong()
                                }
                                at(down.position.x)
                                var done = false
                                while (!done) {
                                    val e = awaitPointerEvent()
                                    val c = e.changes.firstOrNull()
                                    if (c == null || !c.pressed) {
                                        done = true
                                    } else {
                                        at(c.position.x)
                                        c.consume()
                                    }
                                }
                                if (dragPos >= 0) {
                                    vm.seekTo(dragPos)
                                    dragPos = -1L
                                }
                            }
                        },
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(2.dp).align(Alignment.Center)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.32f)),
                    )
                    Box(
                        Modifier.fillMaxWidth(frac).height(2.dp).align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White),
                    )
                    Box(
                        Modifier
                            .offset(x = maxWidth * frac - 3.5.dp)
                            .size(7.dp)
                            .align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White),
                    )
                }
                // 时间行正中放音质（播放键正上方，官方「极高音质」那个位置），可点切换。
                Box(Modifier.fillMaxWidth()) {
                    Text(
                        fmtDuration(shownPos),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 8.sp,
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                    Row(
                        Modifier.align(Alignment.Center)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { qualityOpen = true }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 灰字无箭头，和两边时间同字号；「耳机音效」四字
                        // 不要（2026-12-12 Tanaka 定）。
                        Text(
                            (Prefs.QUALITY_LABEL[vm.quality] ?: vm.quality) + "音质",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 8.sp,
                        )
                    }
                    Text(
                        fmtDuration(duration),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 8.sp,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // -------------------------------------------------- 控制键（参考项目形态）
            // 2026-12-12 Tanaka：播放页所有图标参考 flutter_cloud_music：
            // 播放/暂停细圈 + 小三角/双竖条，上下首空心三角 + 竖线，
            // 循环圆角 C 形箭头，随机双曲线交叉，队列小三角 + 横线。
            // 模式档位靠顶部胶囊 + 图标形状认，不再靠强调色 —— 壁纸颜色每首歌
            // 都变，红图标压在红封面上直接消失。
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val nmode = Playback.normalize(vm.player.repeatMode)
                val repeatIcon = when (nmode) {
                    Playback.REPEAT_ONE -> Icons.PlayerLoopOne
                    Playback.SHUFFLE -> Icons.PlayerShuffle
                    Playback.HEART -> Icons.HeartMode
                    else -> Icons.PlayerLoop
                }
                IconButton(
                    repeatIcon,
                    Color.White.copy(alpha = 0.9f),
                    { vm.cycleRepeat() },
                    size = 25.dp,
                    contentDescription = Playback.repeatLabel(nmode),
                )
                IconButton(Icons.PlayerPrev, Color.White, { animateSwitch(-1) }, size = 36.dp)
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(50)).clickable { vm.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isPlaying) Icons.PlayerPause else Icons.PlayerPlay,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        tint = Color.White,
                        modifier = Modifier.size(54.dp),
                    )
                }
                IconButton(Icons.PlayerNext, Color.White, { animateSwitch(1) }, size = 36.dp)
                IconButton(
                    Icons.Queue,
                    Color.White.copy(alpha = 0.9f),
                    { vm.go(Route.Queue) },
                    size = 25.dp,
                    contentDescription = "播放队列",
                )
            }

            // 控制键别贴底（2026-12-12 Tanaka）：离手势条远一点，拇指也够得舒服。
            Spacer(Modifier.height(34.dp))
        }
    }

    if (menuOpen) {
        NowPlayingMenu(vm, song) { menuOpen = false }
    }
    if (qualityOpen) {
        QualitySheet(vm) { qualityOpen = false }
    }
    if (vm.artistChoices.isNotEmpty()) {
        ArtistChoiceSheet(vm)
    }
}

/**
 * 封面主色：播放页壁纸的底色（2026-12-12 改版）。
 *
 * 不引 Palette 库（就为一个颜色多一个依赖不值）：让 Coil 解一张 96px 的小图，
 * 像素按每通道 4 bit 分桶，桶的得分 = 像素数 × (1 + 饱和度×1.5) —— 纯按数量
 * 选的话，白底封面永远选出白色、黑边封面永远选出黑色，取色就白做了；
 * 饱和度加权让「这张图是什么颜色」赢过「这张图什么面积最大」。
 * 过暗/过亮的像素降权（阴影和高光不代表主色）。
 *
 * 选出来再收进白字能读的范围：明度钳到 0.20~0.52、饱和度上限 0.65。
 * 浅色封面（nia nia 那种蓝白）会得到一档压暗的蓝灰，而不是白底白字。
 * 取不到（无封面/下载失败）退深灰，页面照常能用。
 */
/**
 * 封面取两档色：上半截（前 40% 行）取浅色做页顶，下半截（后 40% 行）
 * 取深色做页底，整页纵向渐变。2026-12-12 Tanaka：
 * 「图片顶部取色较浅，底部取色较深」。
 */
@Composable
private fun rememberCoverColors(url: String?): Pair<Color, Color> {
    val ctx = LocalContext.current
    // 官方兜底渐变 (utils/am.e): #4C4C4D -> #1E1E1F
    val fallback = Color(0xFF4C4C4D) to Color(0xFF1E1E1F)
    var colors by remember { mutableStateOf(fallback) }
    LaunchedEffect(url) {
        if (url.isNullOrEmpty()) {
            colors = fallback
            return@LaunchedEffect
        }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(ctx)
                    .data(sizedCoverUrl(url, 400.dp))
                    .size(512, 512)
                    .allowHardware(false)
                    .build()
                (Coil.imageLoader(ctx).execute(req).drawable as? BitmapDrawable)?.bitmap
            }.getOrNull()
        }
        if (bmp != null) {
            withContext(Dispatchers.Default) {
                officialCoverGradient(bmp)?.let { colors = it }
            }
        }
    }
    return colors
}

/**
 * 官方底图取色 (2026-12-15 扒官方 9.6.43):
 * utils/cm 取色任务 Palette.clearFilters().maximumColorCount(16),
 * cg/h.e 选主色, utils/am.b 按明度修饱和度, utils/am.d 由主色 HSL
 * 生成顶部/底部两档渐变。参数照官方原值, 不再用自创的分桶取色。
 */
private fun officialCoverGradient(bmp: Bitmap): Pair<Color, Color>? {
    val palette = androidx.palette.graphics.Palette.from(bmp)
        .clearFilters().maximumColorCount(16).generate()
    val picked = pickOfficialSwatchColor(palette)
    if (picked == 0) return null
    val hsl = adjustOfficialSaturation(picked)
    return officialGradientColors(hsl)
}

private fun r2i(f: Float): Int = kotlin.math.round(f).toInt()

/** cg/h.e: 在 Palette 色板里挑主色。 */
private fun pickOfficialSwatchColor(palette: androidx.palette.graphics.Palette): Int {
    val swatches = palette.swatches.sortedByDescending { it.population }
    val total = swatches.sumOf { it.population }.toFloat()
    if (total <= 0f) return 0
    val vibrant = palette.vibrantSwatch
    if (vibrant != null && vibrant.population / total >= 0.4f) return vibrant.rgb
    val dominant = palette.dominantSwatch ?: return 0
    if (dominant.population / total >= 0.9f) return dominant.rgb
    if (swatches.size <= 1) return dominant.rgb
    fun similarPopulation(target: androidx.palette.graphics.Palette.Swatch): Int =
        swatches.filter { sw ->
            sw != null &&
                inCircularRange(r2i(target.hsl[0]), r2i(sw.hsl[0]), 360, 10) &&
                inCircularRange(r2i(target.hsl[1] * 100), r2i(sw.hsl[1] * 100), 100, 40) &&
                inCircularRange(r2i(target.hsl[2] * 100), r2i(sw.hsl[2] * 100), 100, 30)
        }.sumOf { it.population }
    fun valid(s: Float, l: Float): Boolean =
        if (l in 0.1f..0.85f && s > 0.05f) true
        else l in 0.85f..0.9f && s > 0.15f
    val second = swatches[1]
    val popDominant = similarPopulation(dominant)
    val popSecond = similarPopulation(second)
    if (swatches.size <= 2) {
        if (!valid(dominant.hsl[1], dominant.hsl[2]) || popSecond > popDominant) {
            return if (!valid(second.hsl[1], second.hsl[2]) || popSecond < popDominant * 0.4f) {
                dominant.rgb
            } else {
                second.rgb
            }
        }
        return dominant.rgb
    }
    val third = swatches[2]
    val popThird = similarPopulation(third)
    if (valid(dominant.hsl[1], dominant.hsl[2]) && popSecond <= popDominant && popThird <= popDominant) {
        return dominant.rgb
    }
    if (valid(second.hsl[1], second.hsl[2]) && popSecond >= popDominant * 0.4f && popSecond >= popThird) {
        return second.rgb
    }
    if (valid(third.hsl[1], third.hsl[2]) && popThird >= popDominant * 0.4f) {
        return third.rgb
    }
    if (valid(second.hsl[1], second.hsl[2]) && popSecond >= popDominant * 0.4f) {
        return second.rgb
    }
    val candidates = listOf(dominant to popDominant, second to popSecond, third to popThird)
        .filter { valid(it.first.hsl[1], it.first.hsl[2]) && dominant.population >= 8 }
        .sortedByDescending { it.second }
    return candidates.firstOrNull()?.first?.rgb ?: dominant.rgb
}

/** cg/h.f: 环形区间判断 (色相绕圈)。 */
private fun inCircularRange(target: Int, current: Int, totalRange: Int, range: Int): Boolean {
    if (target >= 0 && target < range) {
        if (current >= 0 && current <= target + range) return true
        if (target + totalRange - range <= current && current <= totalRange) return true
    } else if (range <= target && target <= totalRange - range) {
        if (current <= target + range && target - range <= current) return true
    } else if (totalRange - range <= target && target <= totalRange) {
        if (target - range <= current && current <= totalRange) return true
        if (current >= 0 && current <= target - totalRange + range) return true
    }
    return false
}

/** utils/am.b: 按明度区间修饱和度, 返回修好的 HSL。 */
private fun adjustOfficialSaturation(color: Int): FloatArray {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(color, hsl)
    val l = hsl[2]
    val li = r2i(l * 100)
    hsl[1] = when {
        li in 1 until 5 -> hsl[1] / ((kotlin.math.abs(1f - l) / l) * 0.5f)
        li in 5 until 15 -> hsl[1] / (((kotlin.math.abs(0.5f - l) * 100f) * kotlin.math.abs(0.5f - l) * 100f / 800f) - l)
        li in 15 until 20 -> hsl[1] / ((kotlin.math.abs(0.5f - l) * 100f) * kotlin.math.abs(0.5f - l) * 100f / 800f)
        li in 20 until 71 -> hsl[1]
        li in 71 until 96 -> hsl[1] / (((kotlin.math.abs(0.5f - l) * 100f) * kotlin.math.abs(0.5f - l) * 100f / 800f) * 2f)
        li in 96 until 100 -> hsl[1] / ((l / (1f - l)) * 0.5f)
        else -> 0f
    }
    return hsl
}

/** utils/am.d: 由主色 HSL 生成顶部/底部渐变色 (只改明度)。 */
private fun officialGradientColors(hsl: FloatArray): Pair<Color, Color> {
    val li = r2i(hsl[2] * 100)
    val topL: Float
    val bottomL: Float
    when {
        li < 20 -> {
            var top = 0.2f * li + 18f + li / 100f
            if (top > 20f) top--
            topL = top / 100f
            bottomL = (0.1f * li + 8f + li / 100f) / 100f
        }
        li < 71 -> {
            var top = 30f + 0.1f * li
            if (top > 35f) top--
            topL = minOf(top, li.toFloat()) / 100f
            bottomL = (0.1f * li + 10f) / 100f
        }
        else -> {
            topL = (0.2f * li + 20f + li / 100f) / 100f
            bottomL = (0.1f * li + 10f) / 100f
        }
    }
    // Tanaka 2026-12-15: 背景取色浅一点, 两档明度各抬一点
    val topHsl = hsl.clone().also { it[2] = (topL + 0.06f).coerceAtMost(0.6f) }
    val bottomHsl = hsl.clone().also { it[2] = (bottomL + 0.04f).coerceAtMost(0.45f) }
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(topHsl)) to
        Color(androidx.core.graphics.ColorUtils.HSLToColor(bottomHsl))
}

/**
 * 第⑬点：多位歌手时「要看哪一位」的选择面板，从屏幕下方升起。
 *
 * 为什么用 [ModalBottomSheet] 而不是这一页其它弹窗用的 `AlertDialog`：
 * 这是一份「从列表里挑一个」的东西，不是一次确认。从下方升起时拇指够得着，
 * 而且它压在歌手名那一行下面，归属一眼可见；居中对话框在单手操作时上半屏的
 * 选项够不到，挑完还得把手挪回去。
 *
 * 头像可能是空的：`Song.artists` 只有 id 和名字，头像由
 * [AppViewModel.openArtistChoice] 并发补回来。所以这里不能用占位符——
 * `Avatar` 在 url 为空时自己会画一个灰底剪影。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistChoiceSheet(vm: AppViewModel) {
    val s = skin
    ModalBottomSheet(
        onDismissRequest = { vm.closeArtistChoice() },
        containerColor = s.bg1,
        contentColor = s.text0,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
        ) {
            Text("这首歌的歌手", color = s.text0, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text("选择要查看哪一位", color = s.text3, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            vm.artistChoices.forEach { a ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(s.radii.baseDp))
                        .clickable {
                            // 先关面板再导航：面板压在页面上，不关掉会跟着一起进歌手页。
                            vm.closeArtistChoice()
                            vm.go(Route.Artist(a.id, a.name))
                        }
                        .padding(vertical = 9.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(a.avatar, 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        a.name,
                        color = s.text0,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 「正在播放」右上角三点展开的菜单（第⑨点）。
 *
 * 桌面版这一页的 ⋯ 里是「喜欢 / 加入歌单 / 下载 / 分享 / 音质 / 皮肤 / 查看专辑歌手」，
 * 移动端这里做同样的那几项。取舍：不做「移除队列」—— 这一页认的是「正在听的那首」，
 * 把它从队列里删掉等于把界面本身抽掉；那个操作留给队列页。
 */
@Composable
private fun NowPlayingMenu(vm: AppViewModel, song: Song, onDismiss: () -> Unit) {
    val s = skin
    val liked = vm.likedIds[song.id] == true
    var pickPlaylist by remember { mutableStateOf(false) }

    if (pickPlaylist) {
        AddToPlaylistSheet(vm, listOf(song), onDismiss = { pickPlaylist = false; onDismiss() })
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = s.bg1,
        title = {
            Column {
                Text(song.name, color = s.text0, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artistText, color = s.text3, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column {
                MenuRow(if (liked) "取消喜欢" else "喜欢", if (liked) Icons.HeartFilled else Icons.HeartOutline) {
                    vm.toggleLike(song); onDismiss()
                }
                MenuRow("下一首播放", Icons.Next) { vm.player.playNext(listOf(song)); vm.notify("已加入下一首"); onDismiss() }
                MenuRow("添加到歌单…", Icons.Add) { pickPlaylist = true }
                MenuRow(if (vm.local.has(song.id)) "重新下载" else "下载", Icons.Download) {
                    // 同 Pages.kt 那处：「重新下载」出现时本地一定已有，必须 force。
                    vm.download(song, force = vm.local.has(song.id)); onDismiss()
                }
                MenuRow("查看专辑", Icons.Album) {
                    if (song.albumId > 0) vm.go(Route.Album(song.albumId, song.albumName))
                    onDismiss()
                }
                MenuRow("查看歌手", Icons.Artist) {
                    val a = song.artists.firstOrNull()
                    if (a != null && a.id > 0) vm.go(Route.Artist(a.id, a.name))
                    onDismiss()
                }
                MenuRow("查看评论", Icons.Comment) { vm.go(Route.Comments("song", song.id, song.name)); onDismiss() }
                // 第⑨点：这里原来还有「音质：…」和「皮肤：…」两项，都进设置页。
                // 已删：音质那档现在常驻在这一页最下面一行（第⑦点），
                // 而皮肤是「换一次就不动」的设置，不值得占 ⋯ 菜单位。
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = s.text2) } },
    )
}

@Composable
private fun MenuRow(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val s = skin
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(s.radii.baseDp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = s.text2, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, color = s.text0, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * 播放页「音质」档位选择（第⑨a点）。
 *
 * 为什么不是直接循环切换：档位有四档，盲点三次才知道自己切到了哪一档，
 * 而且「无损」需要会员 —— 选中之后流可能回落到「极高」，得让用户看见真实结果。
 * 所以这里列全四档、标出当前档，选完由 [AppViewModel.useQuality] 落盘。
 *
 * 与设置页那个「默认播放音质」是同一个 prefs 键：两处改的是同一件事，
 * 不该出现「播放页选了无损、设置页还显示极高」。
 */
@Composable
private fun QualitySheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val s = skin
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = s.bg1,
        title = { Text("播放音质", color = s.text0, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                for ((key, label) in Prefs.QUALITY_LABEL) {
                    val on = vm.quality == key
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(s.radii.baseDp))
                            .clickable { vm.useQuality(key); onDismiss() }
                            .padding(vertical = 11.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label + if (key == "lossless") "  VIP" else "",
                            color = if (on) s.accent else s.text0,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (on) Icon(Icons.Check, null, tint = s.accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = s.text2) } },
    )
}

/**
 * 复制面板（用户 m09508 第⑦点）。
 *
 * 播放页的长按只做一件事：把这一行文字复制走。为什么不是系统的文本选择菜单：
 * 这一页整块都是手势区（拖进度条、点歌词跳转），再叠一层选择手柄会和这些手势
 * 抢输入，而且手柄会盖住歌词。这里给的是「复制哪一份」的选择 ——
 * 歌名单独一份、歌名带歌手一份，歌词则连带翻译一起复制。
 *
 * 复制成功后由调用方 `vm.notify("已复制")` 弹一下 toast —— 面板关掉之后
 * 用户手上没有任何可见变化，不提示会以为没点上。
 */
@Composable
private fun CopySheet(
    title: String,
    items: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
) {
    val s = skin
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = s.bg1,
        title = { Text(title, color = s.text0, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                for ((label, value) in items) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(s.radii.baseDp))
                            .clickable {
                                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                    as android.content.ClipboardManager
                                cm.setPrimaryClip(
                                    android.content.ClipData.newPlainText("netease-lite", value),
                                )
                                onDismiss()
                                onCopy()
                            }
                            .padding(vertical = 11.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(label, color = s.text0, fontSize = 14.sp)
                            // 把要复制的内容原样露一行：歌词长句截断，用户至少能
                            // 看出自己点的是哪一句，而不是盲选。
                            Text(
                                value,
                                color = s.text3,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Copy, null, tint = s.text2, modifier = Modifier.size(15.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = s.text2) } },
    )
}

/**
 * 长按歌名弹出的名称复制小气泡（2026-12-12 Tanaka，对照官方截图）。
 *
 * 官方形态：黑色圆角小气泡贴在歌名上方，底部带个小尖角，三行白字
 * 「复制歌曲名 / 复制艺人名 / 复制专辑名」，点哪项复制哪项，点外面关掉。
 * 用 [Popup] 锚在歌名上，往上偏一整个气泡的高度（约 160dp），不走
 * 全屏大对话框 —— 之前那个大对话框 + 右边方框复制图标就是被投诉的点。
 */
@Composable
private fun NameCopyPopup(
    items: List<Pair<String, String>>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val upPx = with(density) { (-164).dp.roundToPx() }
    androidx.compose.ui.window.Popup(
        alignment = Alignment.TopStart,
        offset = androidx.compose.ui.unit.IntOffset(0, upPx),
        properties = androidx.compose.ui.window.PopupProperties(
            focusable = true,
            dismissOnClickOutside = true,
            dismissOnBackPress = true,
        ),
        onDismissRequest = onDismiss,
    ) {
        Column {
            Column(
                Modifier
                    .background(Color(0xFF141414), RoundedCornerShape(12.dp))
                    .padding(vertical = 6.dp),
            ) {
                for ((label, value) in items) {
                    Text(
                        label,
                        color = Color.White,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .clickable { onPick(value) }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    )
                }
            }
            // 气泡底部小尖角，指向歌名。
            Box(
                Modifier
                    .padding(start = 26.dp)
                    .offset(y = (-6).dp)
                    .size(12.dp)
                    .rotate(45f)
                    .background(Color(0xFF141414)),
            )
        }
    }
}

/**
 * 逐行歌词。
 *
 * 上下留一大块 padding，正在唱的那一行落在面板正中 —— 这是歌词界面唯一能被
 * 一眼读懂的信息层级，靠居中的位置表达，而不是靠字号（字号一变，长句就会折行）。
 * 点某一行跳到那句：这是歌词界面最常被用到的交互，不做的话歌词就只是装饰。
 */
 /** 播放页红心/评论的数字（2026-12-12，官方口径）：一万以上「17w+」，评论过千「999+」。 */
private fun socialCount(n: Long): String = when {
    n >= 10_000 -> "${n / 10_000}w+"
    n > 999 -> "999+"
    n > 0 -> n.toString()
    else -> ""
}

/** 图标 + 右上角小数字（2026-12-12，官方同款）。没数字时就是原来那个裸图标。 */
@Composable
private fun SocialIcon(
    icon: ImageVector,
    tint: Color,
    count: String,
    onClick: () -> Unit,
    contentDescription: String,
    countOffsetX: androidx.compose.ui.unit.Dp = 17.5.dp,
    bite: Boolean = true,
    biteRadius: androidx.compose.ui.unit.Dp = 5.5.dp,
    iconSize: androidx.compose.ui.unit.Dp = 24.dp,
    countOffsetY: androidx.compose.ui.unit.Dp = 7.dp,
) {
    // 2026-12-12 Tanaka 对照官方截图定：数字小字叠在图标右上角，
    // 压住图标一角（官方 34w+ / 999+ 就是这么叠的），不套椭圆底。
    // 数字颜色跟图标走：喜欢了是红，没喜欢是白。
    Box(
        Modifier.size(width = 50.dp, height = 40.dp).clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) { onClick() },
    ) {
        Icon(
            icon, null, tint = tint,
            modifier = Modifier.size(iconSize).align(Alignment.CenterStart)
                // 苹果标式咬口（2026-12-12 Tanaka 对照官方）：有数字时
                // 在图标右上角咬一个圆缺口，数字坐在缺口里。
                .then(
                    if (count.isNotEmpty() && bite) {
                        Modifier
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawCircle(
                                    color = Color.Black,
                                    radius = 5.dp.toPx(),
                                    center = androidx.compose.ui.geometry.Offset(
                                        size.width - 4.dp.toPx(),
                                        6.dp.toPx(),
                                    ),
                                    blendMode = BlendMode.Clear,
                                )
                                drawRect(
                                    color = Color.Black,
                                    topLeft = androidx.compose.ui.geometry.Offset(
                                        size.width - 4.dp.toPx(),
                                        1.dp.toPx(),
                                    ),
                                    size = androidx.compose.ui.geometry.Size(
                                        20.dp.toPx(),
                                        10.dp.toPx(),
                                    ),
                                    blendMode = BlendMode.Clear,
                                )
                            }
                    } else {
                        Modifier
                    },
                ),
        )
        if (count.isNotEmpty()) {
            Text(
                count,
                color = tint,
                // 官方图标大、数字相对小（2026-12-12 Tanaka 对照图），8sp 粗体。
                fontSize = 6.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).offset(x = countOffsetX, y = countOffsetY),
            )
        }
    }
}

@Composable
private fun LyricPanel(vm: AppViewModel, modifier: Modifier = Modifier, romaMode: Boolean = false, onBlankTap: () -> Unit = {}) {
    val s = skin
    val lines = vm.lyrics.lines
    val listState = rememberLazyListState()
    // 长按哪一句要复制（用户 m09508 第⑦点）。-1 表示没弹面板。
    var copyLine by remember { mutableStateOf(-1) }
    var manualUntil by remember { mutableStateOf(0L) }
    var readyIndex by remember { mutableStateOf(-1) }
    var showReady by remember { mutableStateOf(false) }

    if (lines.isEmpty()) {
        Box(
            modifier.fillMaxWidth().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onBlankTap() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (vm.lyricsLoading) "歌词加载中…" else "这首歌没有歌词",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
        }
        return
    }

    // 每帧算一次「此刻」的进度，而不是直接用 `positionMs`。
    //
    // 用户报的「歌词不同步（同一首歌电脑端正常）」：`positionMs` 是 500ms 一次的
    // 心跳采样（`PlayerController.tick`），拿它去比行时间戳，歌词最多要晚半拍才
    // 翻页 —— 一句两三个字的短句都唱完了，高亮还在上一句。桌面端
    // （`renderer/js/lrc.js`）是 `requestAnimationFrame` 每帧用 `audio.currentTime`
    // 重算的，所以没有这个问题。
    //
    // `positionNow()` 把采样值加上「距采样过了多久」，效果与桌面一致。
    // 这里用 `framePos` + `derivedStateOf`：逐帧变的是 `framePos`，而 `active`
    // 只在跨过某一行的时间戳时才变，中间那些帧不会引起重组。
    val framePos = remember { mutableStateOf(vm.player.positionMs) }
    // 2026-12-12 性能：原来是 withFrameNanos 逐帧轮询。120Hz 屏上这等于命令
    // 系统「这个页面永远按 120 帧跑」—— LTPO 降不了频、帧时钟停不下来，
    // 播放页放着不动也在满速重绘，发热掉帧都从这来。歌词换行是秒级事件，
    // 50ms 一探足够（下面还有 +60ms 的提前量兜着，肉眼分不出）；真正需要
    // 逐帧的是换行那几百毫秒的滚动缓动，那个循环在 LaunchedEffect(active)
    // 里，跑完自己就停，不受这里影响。
    LaunchedEffect(Unit) {
        while (true) {
            framePos.value = vm.player.positionNow()
            kotlinx.coroutines.delay(50)
        }
    }

    // 最后一条时间戳不晚于当前进度的行就是正在唱的那句。
    //
    // `+ 60` 与桌面端一致（`lrc.js` 的 `activeIndex()` 是
    // `lastIndexAtOrBefore(times, ms + 60)`）：滚动是缓动逼近，提前 60ms 换行才
    // 不会看着「慢半行」。
    val active by remember(lines) {
        derivedStateOf { lines.indexOfLast { it.timeMs <= framePos.value + 60L }.coerceAtLeast(0) }
    }

    // 歌词面板：选中行居中，上下还能看见前后文。
    //
    // 居中不能用「上下各 96dp 的 contentPadding」写死（原来的写法）：contentPadding
    // 是留在内容首尾的空白，面板矮的时候（手机 1080x2280@440dpi，扣掉封面、歌名、
    // 进度条、控制键之后只剩 100dp 上下）上下各 96dp 直接把可见区吃光 ——
    // 屏幕上只剩当前那一行，当前行没有文字时就是一个孤零零的「♪」。
    //
    // 也不能改成「上下各半个面板高」：那是把整块面板都当留白，等于同一件事。
    // 居中要用 scrollOffset —— 负值把目标行往下推，推半个面板高它就在正中，
    // 而首尾留白只留 12dp，可见行数全部还给内容。代价是列表最前面几句滚不动
    // （前面没有内容可滚），会被钳在顶部，这是可接受的自愈行为。
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        // 行顶要落在「正中线减半行高」处, scrollOffset 是正数
        // (2026-12-12 修: 上一版写成负值, 行被推到视口上方,
        // 真机高亮句停在 37% 处、首行切半截)。
        val shift = with(density) { (maxHeight / 2 - 14.dp).roundToPx() }

        // 用户 m00932 第⑧点、m07048 第②点：滚动完全照搬电脑端。
        //
        // 电脑端（`renderer/js/lrc.js` 的 `_follow()`）不用原生 smooth 滚动，而是
        // 自己开一个 requestAnimationFrame 循环，**每帧重新量一次**「此刻该在的位置」，
        // 再让偏差按指数衰减逼近。三个参数：时间常数 110ms、速度上限 4200px/s、
        // 换行后至少跑 300ms（盖住字号过渡）。
        //
        // 为什么必须每帧重量：当前行的字号在过渡期里一路上涨，行高跟着变，目标位置
        // 每帧都在动。原生 smooth 只在调用那一刻算一次目标，等滚完才发现偏了几像素
        // —— 看着就是「滚过去了又跳一下」。安卓这边 `animateScrollBy` 也是同样的毛病，
        // 所以这里改成和电脑端同构的逐帧循环。
        //
        // 还有两个从电脑端抄来的细节：
        //  - **起步缓冲**（ramp）：换行瞬间偏差最大（约一行高），纯指数缓动第一帧就会
        //    迈出 6~7px，单帧跨度太大看着还是「顿」一下。前 90ms 把步长按 (t/90)² 放开，
        //    位移从 1px 左右平滑加到正常速度。
        //  - **浮点累加器**：不能每帧「回读 scrollTop 再算增量」，因为滚动位置会被吸附到
        //    整数像素，偏差衰减到亚像素时增量被舍成 0，位置再也动不了、循环永不收敛
        //    （电脑端实测留下 5~9px 永久偏差）。这里用 `Float` 自己记位置。
        LaunchedEffect(active) {
            if (active < 0) return@LaunchedEffect
            if (listState.isScrollInProgress || System.currentTimeMillis() < manualUntil) return@LaunchedEffect
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == active }
            if (item == null) {
                // 目标行还不在视口里（用户点了一句很远的歌词、或列表刚装好）。
                // 这种时候没有距离可算，做长动画只会让人盯着空白等：直接瞬移到位。
                // contentPadding 首尾各留半个面板高，offset 给 0 高亮句
                // 就停在正中；给正数 shift 会把行往上推半屏贴到顶
                // （2026-12-12 Tanaka：反复切换高亮歌词置顶）。
                listState.scrollToItem(active, 0)
                return@LaunchedEffect
            }
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            // 电脑端：一次跳几十行（拖进度条 / 切歌）不做缓动，几万像素的动画纯属折磨。
            val lineH = item.size.coerceAtLeast(1)
            val firstDelta = (item.offset + item.size / 2f) - viewportCenter
            if (abs(firstDelta) > lineH * 60) {
                // contentPadding 首尾各留半个面板高，offset 给 0 高亮句
                // 就停在正中；给正数 shift 会把行往上推半屏贴到顶
                // （2026-12-12 Tanaka：反复切换高亮歌词置顶）。
                listState.scrollToItem(active, 0)
                return@LaunchedEffect
            }
            // 已经在正中就不动 —— 电脑端也有一模一样的空转保护
            // （`if (Math.abs(delta) < 1 && !this._raf) return`）。
            if (abs(firstDelta) < 1f) return@LaunchedEffect

            // 累加器：自己记浮点位置，不依赖回读值（见上面第 3 条）。
            var top = 0f
            var lastStep = 0L
            val t0 = withFrameNanos { it }
            // 至少跑到字号过渡结束：电脑端是 `_followUntil = now + 300`，
            // 字号过渡 420ms 比桌面端的 240ms 长，这里取 440ms。
            val followUntil = t0 + 440_000_000L
            while (true) {
                val ts = withFrameNanos { it }
                val dt = if (lastStep == 0L) 16f else ((ts - lastStep) / 1_000_000f).coerceIn(1f, 64f)
                lastStep = ts
                // 每帧重新量「此刻该在的位置」：字号过渡期间目标一直在动。
                val li = listState.layoutInfo
                val it2 = li.visibleItemsInfo.firstOrNull { it.index == active } ?: break
                val vc = (li.viewportStartOffset + li.viewportEndOffset) / 2f
                val delta = (it2.offset + it2.size / 2f) - vc
                // 收工判据在写之前用「刚量到的」偏差判断：至少跑到字号过渡结束，
                // 并且已经贴到半像素以内。收工时精确对齐一次，把吸附留下的零头抹掉。
                if (abs(delta) <= 0.5f && ts > followUntil) {
                    if (abs(delta) > 0.01f) listState.dispatchRawDelta(delta)
                    break
                }
                val target = top + delta
                var k = 1f - exp(-dt / 110f)
                // 起步缓冲：前 90ms 把步长按 (t/90)² 放开。
                val ramp = ((ts - t0) / 90_000_000f).coerceIn(0f, 1f)
                k *= ramp * ramp
                var next = top + (target - top) * k
                // 速度上限：一次跳过几十行时别让缓动拖太久。
                val cap = 4200f * dt / 1000f
                if (next - top > cap) next = top + cap
                else if (top - next > cap) next = top - cap
                val move = next - top
                top = next
                if (abs(move) > 0.01f) listState.dispatchRawDelta(move)
                // 兜底超时：任何意外都不能让循环一直挂着。
                if (ts - t0 > 2_600_000_000L) {
                    val again = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == active }
                    if (again != null) {
                        val vc2 = (listState.layoutInfo.viewportStartOffset +
                            listState.layoutInfo.viewportEndOffset) / 2f
                        val d2 = (again.offset + again.size / 2f) - vc2
                        if (abs(d2) > 0.01f) listState.dispatchRawDelta(d2)
                    }
                    break
                }
            }
        }

        LaunchedEffect(listState.isScrollInProgress) {
            if (listState.isScrollInProgress) {
                manualUntil = Long.MAX_VALUE
                showReady = true
            } else if (manualUntil == Long.MAX_VALUE) {
                manualUntil = System.currentTimeMillis() + 1000
                kotlinx.coroutines.delay(1000)
                showReady = false
            }
        }
        LaunchedEffect(listState) {
            snapshotFlow { listState.layoutInfo }.collect { info ->
                val vc = (info.viewportStartOffset + info.viewportEndOffset) / 2
                readyIndex = info.visibleItemsInfo.minByOrNull {
                    kotlin.math.abs(it.offset + it.size / 2 - vc)
                }?.index ?: -1
            }
        }
        LazyColumn(
            state = listState,
            // 点空白切回封面（2026-12-12 改版）：歌词行自己的 combinedClickable
            // 先消费（点句跳转/长按复制不变），落到这里的只有行与行之间的空白。
            modifier = Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onBlankTap() },
            // 首尾各留半个面板高（2026-12-12 Tanaka：「歌词起始是在中间的」）：
            // 改版前歌词区只有一百多 dp，半高留白会吃光可见区，所以当时钳在顶部；
            // 现在歌词态整屏都是歌词，半高留白正好让第一句和最后一句都能停在正中，
            // 和官方一样。减 20dp 是让行中心而不是行顶落在中线上。
            contentPadding = PaddingValues(
                start = 52.dp,
                end = 52.dp,
                top = (maxHeight / 2 - 20.dp).coerceAtLeast(12.dp),
                bottom = (maxHeight / 2 - 20.dp).coerceAtLeast(12.dp),
            ),
        ) {
            items(lines.size) { i ->
                val line: LyricLine = lines[i]
                val on = i == active
                Column(
                    Modifier
                        .fillMaxWidth()
                        // 用户 m09508 第⑦点：长按某一句歌词可以复制。
                        // 点击仍然是「跳到这一句」—— 这两个手势在这一页都很常用，
                        // 所以合并到 combinedClickable，而不是把跳转挪到双击。
                        // 点歌词切回封面（2026-12-12 Tanaka 定：歌词页点哪都回封面）。
                        // 点句跳转让位给切换；长按复制；拖进度条照常能跳。
                        .combinedClickable(
                            onClick = { onBlankTap() },
                            // 长按复制（2026-12-12 Tanaka：拖歌词不要了，回到长按复制）。
                            onLongClick = { copyLine = i },
                        )
                        // 高亮句圆角底 (2026-12-12, 官方同款): 白底 7%,
                        // 左右 12dp、上下 6dp, 行与行之间仍留 7dp 空隙。
                        .padding(vertical = 8.dp),
                ) {
                    // 第⑨b点：正在唱的那一句**只加粗放大、颜色不变**。
                    //
                    // 原来这一行是「换成强调色 + 加粗 + 放大」，用户要求对齐桌面端：
                    // 桌面 `renderer\styles.css` 的 `.lyric-line.active` 只动
                    // font-size 与 font-weight，颜色始终是 --text-0。理由很实际 ——
                    // 歌词整段变红之后，长句里本来就不多的视觉层级全被颜色吃掉了，
                    // 眼睛会先看到「红」，再去找「哪句」，反而更慢。
                    //
                    // 第⑧点：字号比例也照桌面端来。桌面是 17px → 22px（1.294 倍）、
                    // 行高恒定 1.6 倍字号、过渡 240ms。
                    //
                    // 用户 m03577 第⑤点要求「放大比例增大一点、加粗更粗、过渡更流畅、
                    // 动画时间延长一些，参考电脑端」。桌面端这次的 1.294 倍在手机上
                    // 偏弱（手机屏小、视线距离近，1.26→1.29 的差别基本看不出来），
                    // 所以基准仍取 13.5sp，当前句提到 19sp（1.41 倍）—— 比桌面端的
                    // 比例更夸张一点，但视觉层级与桌面端一致：当前句明显跳出来、
                    // 其余行整齐一致。
                    // 字重：用户 m08537 第②点说「当前句的加粗程度少一点」。
                    // 原来提到 ExtraBold，配上 19sp 在中文笔画密集的字上糊成一团
                    // （「聽」「戀」这类字尤其明显），现在退回 Bold —— 与桌面端
                    // `.lyric-line.active { font-weight: 700 }` 一致，层级靠字号
                    // 和颜色拉，不靠字重硬顶。
                    val fs by animateFloatAsState(
                        targetValue = 15f,
                        animationSpec = tween(420, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)),
                        label = "lyricFontSize",
                    )
                    val glow = s.style.lyricGlow
                    // 逐字歌词（官方 yrc）：唱到的字纯白、没唱到的半透明，
                    // 随 50ms 进度 tick 推进；无逐字数据走整行。
                    val wordText = if (on && line.words.isNotEmpty()) {
                        val pos = framePos.value
                        androidx.compose.ui.text.buildAnnotatedString {
                            for (w in line.words) {
                                val sung = pos >= w.startMs
                                pushStyle(
                                    androidx.compose.ui.text.SpanStyle(
                                        color = Color.White.copy(alpha = if (sung) 1f else 0.35f),
                                    ),
                                )
                                append(w.text)
                                pop()
                            }
                        }
                    } else {
                        null
                    }
                    Text(
                        wordText ?: androidx.compose.ui.text.AnnotatedString(line.text.ifBlank { "♪" }),
                        color = if (on) Color.White else if (i == readyIndex && showReady) Color.White.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.35f),
                        fontSize = fs.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        lineHeight = (fs * 1.6f).sp,
                        // 只有深色底那几款给当前句加发光（见 SkinStyle.lyricGlow）。
                        style = if (on && glow != null) {
                            LocalTextStyle.current.copy(
                                shadow = Shadow(color = glow, offset = Offset.Zero, blurRadius = 18f),
                            )
                        } else {
                            LocalTextStyle.current
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // 翻译逐行对齐原词，空串表示这句没有翻译。
                    // 桌面端 `.lyric-trans` 是 `0.82em`，也就是**跟着原词缩放**的，
                    // 所以这里也按 0.82 倍算，而不是写死两个字号。
                    // 副行：译文或罗马音（官方「译/音」切换）。
                    val trans = (if (romaMode) vm.lyrics.roma else vm.lyrics.translated)
                        .getOrNull(i).orEmpty()
                    if (trans.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        val tfs by animateFloatAsState(
                            targetValue = 13f,
                            animationSpec = tween(420, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)),
                            label = "lyricTransFontSize",
                        )
                        Text(
                            trans,
                            color = if (on) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f),
                            fontSize = tfs.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            lineHeight = (tfs * 1.6f).sp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    // 手动滑动中间线（react-netease-music 同款）：点线跳到该句。
    if (readyIndex in lines.indices && showReady) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        vm.seekTo(lines[readyIndex].timeMs)
                        manualUntil = 0L
                        showReady = false
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("▶", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.3f)))
                Spacer(Modifier.width(10.dp))
                Text(fmtDuration(lines[readyIndex].timeMs), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
            }
        }
    }
    }

    // 长按某句歌词后的复制面板（用户 m09508 第⑦点）。
    if (copyLine in lines.indices) {
        val i = copyLine
        val line = lines[i]
        val trans = vm.lyrics.translated.getOrNull(i).orEmpty()
        // 有翻译时把翻译一起带上：中文歌的翻译往往才是用户想要的那一句
        // （日文/英文歌尤其明显），只复制原文等于让他自己再打一遍。
        val both = if (trans.isNotEmpty()) "${line.text}\n$trans" else line.text
        val items = buildList {
            add("复制歌词" to line.text)
            if (trans.isNotEmpty()) add("复制歌词与翻译" to both)
        }
        CopySheet(
            title = "复制歌词",
            items = items,
            onDismiss = { copyLine = -1 },
            onCopy = { vm.notify("已复制") },
        )
    }
}
