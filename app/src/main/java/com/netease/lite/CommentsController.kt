package com.netease.lite

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.netease.lite.api.Endpoints
import com.netease.lite.model.Comment
import com.netease.lite.play.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 评论与播放页红心/评论数（第2步拆分：从 AppViewModel 抽出，行为不变）。
 * [page] 是 AppViewModel 的页面加载外壳（loading/错误处理），原样借用。
 */
class CommentsController(
    private val player: PlayerController,
    private val scope: CoroutineScope,
    private val setToast: (String) -> Unit,
    private val page: suspend (suspend () -> Unit) -> Unit,
) {
    /** 评论页的数据。热评与最新分开存，界面按「热评在前」的顺序拼。 */
    val commentsHot = mutableStateListOf<Comment>()
    val commentsNew = mutableStateListOf<Comment>()
    /** 当前歌的红心数 / 评论数（2026-12-12，播放页官方同款数字）。 */
    var songLikedCount: Long by mutableStateOf(0)
    /** 官方红心数描述（36w+/100w+），播放页直接显示这个，跟官方口径一致。 */
    var songLikedDesc: String by mutableStateOf("")
        private set
    var songCommentCount: Long by mutableStateOf(0)
        private set

    var commentsTotal: Int by mutableStateOf(0)
        private set
    var commentThread: String by mutableStateOf("")
        private set

    /** 楼中楼展开状态：父评论 id -> 回复列表（官方「展开 N 条回复」）。 */
    val commentFloors = mutableStateMapOf<Long, List<Comment>>()
    val commentFloorOpen = mutableStateListOf<Long>()

    /**
     * 拉一页评论。
     *
     * 不给全文缓存：评论是「点进去看一眼」的内容，几十条正文比一屏歌重得多，
     * 缓存它反而拖慢每次返回。切页时清空重拉即可。
     */
    fun loadSongSocial(id: Long) {
        songLikedCount = 0
        songLikedDesc = ""
        songCommentCount = 0
        scope.launch {
            val (liked, desc) = Endpoints.songRedCount(id)
            if (player.currentSong?.id == id) {
                songLikedCount = liked
                songLikedDesc = desc
            }
        }
        scope.launch {
            val (_, comments) = Endpoints.songSocial(id)
            if (player.currentSong?.id == id) songCommentCount = comments
        }
    }

    fun loadComments(type: String, id: Long) = scope.launch {
        // 点赞要 threadId，接口里它是「类型前缀 + 资源 id」，与评论列表同一个来源。
        commentThread = threadPrefix(type) + id
        page {
            val (total, hot, new) = Endpoints.comments(type, id, 30, 0)
            withContext(Dispatchers.Main) {
                commentsTotal = total
                commentsHot.clear(); commentsHot.addAll(hot)
                commentsNew.clear(); commentsNew.addAll(new)
                commentFloors.clear(); commentFloorOpen.clear()
            }
        }
    }

    /** 评论点赞：先动界面再落库，失败回滚（与红心同一个套路）。 */
    fun likeComment(c: Comment, like: Boolean, hot: Boolean) = scope.launch {
        val list = if (hot) commentsHot else commentsNew
        val i = list.indexOfFirst { it.id == c.id }
        if (i < 0) return@launch
        val base = list[i]
        list[i] = base.copy(liked = like, likedCount = base.likedCount + if (like) 1 else -1)
        val ok = runCatching { Endpoints.commentLike(commentThread, c.id, like) }.getOrDefault(false)
        if (!ok) {
            list[i] = base
            setToast("点赞失败，请稍后再试")
        }
    }

    /** 展开/收起楼中楼回复，第一次展开才拉数据。 */
    fun toggleFloor(c: Comment) {
        if (commentFloorOpen.contains(c.id)) {
            commentFloorOpen.remove(c.id)
            return
        }
        commentFloorOpen.add(c.id)
        if (commentFloors.containsKey(c.id)) return
        scope.launch {
            val list = runCatching {
                Endpoints.commentFloor(commentThread, c.id)
            }.getOrDefault(emptyList())
            commentFloors[c.id] = list
        }
    }

    /** 发评论/回复：成功后重拉列表，新评论出现在最新评论里。 */
    fun postComment(
        type: String,
        id: Long,
        content: String,
        replyTo: Comment?,
        onDone: (Boolean) -> Unit,
    ) = scope.launch {
        val thread = threadPrefix(type) + id
        val (ok, err) = runCatching {
            Endpoints.commentAdd(thread, content, replyTo?.id ?: 0)
        }.getOrDefault(false to "发送失败，请稍后再试")
        if (ok) {
            setToast(if (replyTo != null) "回复成功" else "评论成功")
            loadComments(type, id)
        } else {
            setToast(err.ifEmpty { "发送失败，请稍后再试" })
        }
        onDone(ok)
    }

    private fun threadPrefix(type: String): String = when (type) {
        "playlist" -> "A_PL_0_"
        "album" -> "R_AL_3_"
        "dj" -> "R_DJ_3_"
        "mv" -> "R_MV_5_"
        else -> "R_SO_4_"
    }

}
