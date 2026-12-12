package com.netease.lite.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netease.lite.AppViewModel
import com.netease.lite.Route
import com.netease.lite.model.Comment

/**
 * 评论页。
 *
 * 桌面版把评论挂在歌单页底部与歌曲右键菜单里（`CommentList`）；Android 侧抽成
 * 一个整页 —— 手机屏幕放不下一列歌加一屏评论，分成两页各自都能读。
 *
 * 数据只有「热评 + 最新一页」，不翻页：手机上一页 30 条已经要滑三屏，
 * 翻页按钮放到底部没人会滑那么远。要看更多去桌面版。
 */
@Composable
fun CommentsPage(vm: AppViewModel, type: String, id: Long, name: String) {
    BackHandler(enabled = true) { vm.goBack() }
    val total = vm.commentsTotal
    // 发评论/回复（2026-12-12 Tanaka：评论只能看不能实际回复）。
    var draft by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Comment?>(null) }
    var sending by remember { mutableStateOf(false) }
    // 发送成功后滚回顶部看自己刚发的内容（2026-12-12 Tanaka）。
    var scrollTop by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(scrollTop, vm.commentsNew.size) {
        if (scrollTop) {
            listState.animateScrollToItem(0)
            scrollTop = false
        }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            PageShell(
                vm,
                vm.commentsHot.isEmpty() && vm.commentsNew.isEmpty(),
                "还没有评论",
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    item {
                        PageTitle("评论", "${name.ifEmpty { "评论" }} · 共 $total 条")
                    }
                    if (vm.commentsHot.isNotEmpty()) {
                        item { CommentGroupTitle("精彩评论", vm.commentsHot.size) }
                        items(vm.commentsHot.size) { i ->
                            val c = vm.commentsHot[i]
                            CommentRow(c, onClickUser = {
                                if (c.userId > 0) vm.go(Route.User(c.userId, c.nickname))
                            }, onLike = { want -> vm.likeComment(c, want, hot = true) },
                                onReply = { replyTo = c },
                                floorOpen = vm.commentFloorOpen.contains(c.id),
                                floor = vm.commentFloors[c.id],
                                onToggleFloor = { vm.toggleFloor(c) },
                                onReplyFloor = { replyTo = it })
                        }
                    }
                    item { CommentGroupTitle("最新评论", vm.commentsNew.size) }
                    items(vm.commentsNew.size) { i ->
                        val c = vm.commentsNew[i]
                        CommentRow(c, onClickUser = {
                            if (c.userId > 0) vm.go(Route.User(c.userId, c.nickname))
                        }, onLike = { want -> vm.likeComment(c, want, hot = false) },
                            onReply = { replyTo = c },
                            floorOpen = vm.commentFloorOpen.contains(c.id),
                            floor = vm.commentFloors[c.id],
                            onToggleFloor = { vm.toggleFloor(c) },
                            onReplyFloor = { replyTo = it })
                    }
                }
            }
        }
        CommentInputBar(
            draft = draft,
            onDraft = { draft = it },
            replyTo = replyTo,
            onCancelReply = { replyTo = null },
            sending = sending,
            onSend = {
                val text = draft.trim()
                if (text.isNotEmpty() && !sending) {
                    sending = true
                    vm.postComment(type, id, text, replyTo) { ok ->
                        sending = false
                        if (ok) {
                            draft = ""
                            replyTo = null
                            scrollTop = true
                        }
                    }
                }
            },
        )
    }
}

/** 底部输入栏：写评论，或回复某条（带「回复 @昵称」提示，可取消）。 */
@Composable
private fun CommentInputBar(
    draft: String,
    onDraft: (String) -> Unit,
    replyTo: Comment?,
    onCancelReply: () -> Unit,
    sending: Boolean,
    onSend: () -> Unit,
) {
    val s = skin
    Column(
        Modifier
            .fillMaxWidth()
            .background(s.bg1)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        if (replyTo != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "回复 @${replyTo.nickname}",
                    color = s.text2,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "取消",
                    color = s.accent,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onCancelReply)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicTextField(
                value = draft,
                onValueChange = onDraft,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = s.text0,
                    fontSize = 13.sp,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(s.accent),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(s.bg2)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                    ) {
                        if (draft.isEmpty()) {
                            Text(
                                if (replyTo != null) "回复 @${replyTo.nickname}" else "说点什么…",
                                color = s.text3,
                                fontSize = 13.sp,
                            )
                        }
                        inner()
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            val canSend = draft.isNotBlank() && !sending
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (canSend) s.accent else s.bg2)
                    .clickable(enabled = canSend, onClick = onSend)
                    .padding(horizontal = 13.dp, vertical = 6.dp),
            ) {
                Text(
                    if (sending) "发送中" else "发送",
                    color = if (canSend) Color.White else s.text3,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun CommentGroupTitle(text: String, n: Int) {
    val s = skin
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 街机风与瑞士风的标题前面有一条短色带，其余三款没有（与桌面版同一个信号）。
        if (s.style.stripe > 0) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(s.style.stripeColor ?: s.accent),
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(text, color = s.text0, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        Text("$n", color = s.text3, fontSize = 11.5.sp)
    }
}

/**
 * 一条评论：头像 + 昵称 + 时间 + 正文 + 赞。
 *
 * 正文不截断行数 —— 评论的价值就在完整那句话，截成两行再加个「展开」反而更啰嗦。
 */
@Composable
private fun CommentRow(
    c: Comment,
    onClickUser: () -> Unit,
    onLike: (Boolean) -> Unit,
    onReply: () -> Unit = {},
    floorOpen: Boolean = false,
    floor: List<Comment>? = null,
    onToggleFloor: () -> Unit = {},
    onReplyFloor: (Comment) -> Unit = {},
) {
    val s = skin
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Avatar(c.avatar, 34.dp, modifier = Modifier.clickable(onClick = onClickUser))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.nickname,
                    color = s.text2,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clickable(onClick = onClickUser),
                )
                Spacer(Modifier.width(8.dp))
                Text(fmtCommentTime(c.time), color = s.text3, fontSize = 10.5.sp)
            }
            Spacer(Modifier.height(5.dp))
            Text(c.content, color = s.text0, fontSize = 13.5.sp, lineHeight = 19.sp)
            // 被引用的那条评论（第⑬点）。桌面版把它画成一块带底色的引用框，
            // 内容是「@昵称：原话」。用浅底 + 左侧一道细杠，不用引用符号 ——
            // 手机上「」之类在中文正文里很容易和原文混在一起。
            val q = c.quoted
            if (q != null) {
                Spacer(Modifier.height(7.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(s.bg2)
                        .padding(vertical = 7.dp, horizontal = 9.dp),
                ) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .height(28.dp)
                            .background(s.line),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        buildString {
                            if (q.nickname.isNotEmpty()) append("@${q.nickname}：")
                            append(q.content)
                        },
                        color = s.text2,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onLike(!c.liked) }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(
                            Icons.HeartFilled,
                            contentDescription = if (c.liked) "取消点赞" else "点赞",
                            tint = if (c.liked) s.accent else s.text3,
                            modifier = Modifier.width(13.dp).height(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (c.likedCount > 0) "${c.likedCount}" else "赞",
                            color = if (c.liked) s.accent else s.text3,
                            fontSize = 11.sp,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onReply)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text("回复", color = s.text3, fontSize = 11.sp)
                }
            }
            // 楼中楼折叠（2026-12-12 Tanaka 官方截图）：
            // 「—— 展开 N 条回复 ∨」，展开后回复缩进列在下面。
            if (c.replyCount > 0) {
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onToggleFloor)
                        .padding(horizontal = 2.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(22.dp).height(1.dp).background(s.text3))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (floorOpen) "收起回复" else "展开${c.replyCount}条回复",
                        color = s.accent,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.width(4.dp))
                    androidx.compose.material3.Icon(
                        Icons.ChevronDown,
                        contentDescription = if (floorOpen) "收起" else "展开",
                        tint = s.accent,
                        modifier = Modifier
                            .width(18.dp)
                            .height(18.dp)
                            .graphicsLayer { rotationZ = if (floorOpen) 180f else 0f },
                    )
                }
                if (floorOpen) {
                    if (floor == null) {
                        Text(
                            "加载中…",
                            color = s.text3,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 26.dp, top = 6.dp),
                        )
                    } else {
                        floor.forEach { f ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 26.dp, top = 10.dp),
                            ) {
                                Avatar(f.avatar, 26.dp)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            f.nickname,
                                            color = s.text2,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            fmtCommentTime(f.time),
                                            color = s.text3,
                                            fontSize = 10.sp,
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        f.content,
                                        color = s.text0,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                    )
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onReplyFloor(f) }
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                    ) {
                                        Text("回复", color = s.text3, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 评论时间：今天给 `hh:mm`，昨天给「昨天」，更早给 `M月d日`。 */
private fun fmtCommentTime(ms: Long): String {
    if (ms <= 0) return ""
    val now = System.currentTimeMillis()
    val day = 24L * 60 * 60 * 1000
    val diff = now - ms
    return when {
        diff < day -> {
            val d = java.util.Date(ms)
            val f = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            f.format(d)
        }
        diff < 2 * day -> "昨天"
        else -> {
            val f = java.text.SimpleDateFormat("M月d日", java.util.Locale.getDefault())
            f.format(java.util.Date(ms))
        }
    }
}
