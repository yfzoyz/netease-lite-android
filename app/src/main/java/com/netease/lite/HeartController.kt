package com.netease.lite

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.netease.lite.api.Endpoints
import com.netease.lite.model.Playlist
import com.netease.lite.model.Song
import com.netease.lite.play.Playback
import com.netease.lite.play.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 心动模式（第2步拆分：从 AppViewModel 抽出，行为不变）。
 * 红心集合/歌单/账号仍归 AppViewModel，这里只通过回调读。
 */
class HeartController(
    private val player: PlayerController,
    private val scope: CoroutineScope,
    private val isLoggedIn: () -> Boolean,
    private val likedIds: () -> Map<Long, Boolean>,
    private val playlists: () -> List<Playlist>,
    private val meId: () -> Long?,
    private val setToast: (String) -> Unit,
    private val showModeHint: (String) -> Unit,
    private val syncSessionUi: () -> Unit,
) {
    /** 进心动前的队列与来源，退出时原样还回去。冷启动恢复的心动队列没有这一笔，退出就留在当前队列。 */
    private var preHeart: Triple<List<Song>, Long, String>? = null

    /** 这一轮心动的锚点：红心歌单 id + 开始时那首。补货时 startMusicId 不换。 */
    private var heartPlaylistId = 0L
    private var heartStartId = 0L
    var heartBusy = false
        private set

    /** 心动模式加进队列的歌，队列里歌手后双星标区分（2026-12-14 Tanaka）。 */
    var heartAddedIds by mutableStateOf<Set<Long>>(emptySet())

    /**
     * 开心动模式：以当前这首为种子问官方要一批「红心 + 相似推荐」，
     * 接在当前曲后面，当前曲不断。
     *
     * 种子不在红心歌单里时服务端可能回空 —— 那就换一颗红心种子再问一次，
     * 队列照样接在当前曲后面（听感上是「这首听完进入心动」，官方在红心
     * 歌单外压根不给开，这里比官方宽一格）。两颗种子都空才算失败，
     * 档位留在随机、不假装开成功。
     */
    fun enterHeartMode() {
        val cur = player.currentSong
        if (cur == null) { setToast("先播一首歌，再开心动模式"); return }
        if (!isLoggedIn()) { setToast("心动模式需要登录"); return }
        if (heartBusy) return
        heartBusy = true
        showModeHint("正在开启心动模式…")
        scope.launch {
            try {
                val pid = likedPlaylistId()
                if (pid == 0L) { setToast("没找到「我喜欢的音乐」，心动模式开不了"); return@launch }
                var batch = runCatching { Endpoints.heartList(cur.id, pid, cur.id) }.getOrDefault(emptyList())
                var startId = cur.id
                if (batch.none { it.id != cur.id }) {
                    val seed = likedIds().entries.filter { it.value && it.key != cur.id }.map { it.key }.randomOrNull()
                    if (seed != null) {
                        batch = runCatching { Endpoints.heartList(seed, pid, seed) }.getOrDefault(emptyList())
                        startId = seed
                    }
                }
                val fresh = batch.filter { it.id != cur.id }.distinctBy { it.id }
                if (fresh.isEmpty()) { setToast("心动模式没拿到歌，稍后再试"); return@launch }
                // 请求飞在路上时用户可能已经切了歌单/换了歌：当前曲变了就作废，
                // 别把一批按旧种子算的歌硬接到新队列上。
                if (player.currentSong?.id != cur.id) return@launch
                preHeart = Triple(player.queue, player.contextId, player.contextName)
                heartPlaylistId = pid
                heartStartId = startId
                // 双星只标心动推荐进来、原本不在红心歌单的歌；红心自己的歌不标（官方区分）。
                heartAddedIds = fresh.filter { likedIds()[it.id] != true }.map { it.id }.toSet()
                player.swapQueueKeepingCurrent(listOf(cur) + fresh, 0, pid, "心动模式")
                player.setRepeat(Playback.HEART)
                syncSessionUi()
                showModeHint("心动模式")
            } finally {
                heartBusy = false
            }
        }
    }

    /** 退出心动：进之前的队列原样还回去，当前曲不断。当前曲不在旧队列里（推荐插进来的）就把它摆队首，后面接旧队列。 */
    fun exitHeartMode(next: String) {
        val cur = player.currentSong
        val back = preHeart
        preHeart = null
        heartAddedIds = emptySet()
        if (cur != null && back != null && back.first.isNotEmpty()) {
            val at = back.first.indexOfFirst { it.id == cur.id }
            if (at >= 0) {
                player.swapQueueKeepingCurrent(back.first, at, back.second, back.third)
            } else {
                player.swapQueueKeepingCurrent(listOf(cur) + back.first, 0, back.second, back.third)
            }
        }
        player.setRepeat(next)
        syncSessionUi()
        showModeHint(Playback.repeatLabel(next))
    }

    /**
     * 心动队列快播完就补一批（每首开播时看一眼，剩 5 首以内动手）。
     *
     * 种子用队尾那首、锚点不换；补进来的先按整个队列去重，免得一轮里
     * 同一首红心反复出现。去重后一首不剩（红心太少、服务端就那几首）
     * 就放行原批 —— 重复也比播完停住强。补货失败静默：播放器层是
     * 整队循环兜底，下一首开播还会再试。
     */
    fun maybeRefillHeart() {
        if (player.repeatMode != Playback.HEART || heartBusy) return
        if (player.queueSize - 1 - player.queueIndex > 5) return
        val tail = player.queue.lastOrNull() ?: return
        heartBusy = true
        scope.launch {
            try {
                val pid = if (heartPlaylistId != 0L) heartPlaylistId else likedPlaylistId()
                if (pid == 0L) return@launch
                heartPlaylistId = pid
                if (heartStartId == 0L) heartStartId = tail.id
                val batch = runCatching {
                    Endpoints.heartList(tail.id, pid, heartStartId)
                }.getOrDefault(emptyList()).distinctBy { it.id }
                if (batch.isEmpty() || player.repeatMode != Playback.HEART) return@launch
                val have = player.queue.map { it.id }.toSet()
                val fresh = batch.filter { it.id !in have }
                val added = fresh.ifEmpty { batch }
                heartAddedIds = heartAddedIds + added.filter { likedIds()[it.id] != true }.map { it.id }
                player.appendToQueue(added)
            } finally {
                heartBusy = false
            }
        }
    }

    /** 「我喜欢的音乐」的歌单 id。侧栏列表里有就直接拿，没有（刚登录还没拉完）现拉一次。 */
    /** 当前队列是不是「我喜欢的音乐」。歌单列表还没加载时不拦。 */
    fun inLikedContext(): Boolean {
        val liked = playlists().firstOrNull { it.isLiked } ?: return true
        return player.contextId == liked.id || player.contextName == "我喜欢的音乐"
    }

    private suspend fun likedPlaylistId(): Long {
        playlists().firstOrNull { it.isLiked }?.let { return it.id }
        val uid = meId() ?: return 0L
        return runCatching { Endpoints.userPlaylists(uid) }.getOrDefault(emptyList())
            .firstOrNull { it.isLiked }?.id ?: 0L
    }


    /** 换播放来源退出心动时清掉还原点与双星标记（原 leaveHeartIfContextChanged 的一半）。 */
    fun clearHeartState() {
        preHeart = null
        heartAddedIds = emptySet()
    }
}
