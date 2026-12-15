package com.netease.lite

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.netease.lite.api.Client
import com.netease.lite.api.Http
import com.netease.lite.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/**
 * 检查更新 / 在线升级（第2步拆分：从 AppViewModel 抽出，行为不变）。
 * AppViewModel 保留同名转发，UI 引用不用改。
 */
class UpdateController(
    private val app: Application,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    private val notify: (String) -> Unit,
) {
    /** 「检查更新」拿到的最新 Release；null = 没在显示更新对话框。 */
    data class UpdateInfo(
        val current: String,
        val latest: String,
        val notes: String,
        /** Release 页（兜底：资产里没有 APK 时才用浏览器打开它）。 */
        val url: String,
        /** APK 直链（公开仓的 browser_download_url，不用任何凭据）。空 = 这版没挂包。 */
        val apkUrl: String = "",
        val apkSize: Long = 0,
    )

    var updateInfo: UpdateInfo? by mutableStateOf(null)
        private set
    var updateChecking: Boolean by mutableStateOf(false)
        private set
    /** 在线升级下载进度（0..100）；-1 = 没在下。留在对话框里显示。 */
    var updateProgress: Int by mutableStateOf(-1)
        private set

    /** 当前安装包的 versionName（读 PackageManager，和关于页显示的同一个值）。 */
    fun appVersionName(): String = runCatching {
        val ctx = app
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
    }.getOrNull() ?: "0.0.0"

    /**
     * 检查更新：从 GitHub 的 latest release 取版本号和更新说明。
     *
     * 仓库是公开的（2026-12-12 起复刻上游公开维护），Release 和 APK 都不用
     * 凭据，所以升级可以全在应用内走完：查版本 → 下 APK 到缓存 → 拉系统
     * 安装器（[downloadAndInstallUpdate]）。签名是 CI 里固定的一把钥匙，
     * 覆盖安装不会被拦；安装本身仍归系统管，用户要在安装器里点那一下确认。
     */
    fun checkUpdate(silent: Boolean = false) {
        if (updateChecking) return
        updateChecking = true
        if (!silent) notify("正在检查更新…")
        scope.launch {
            val r = runCatching { fetchLatestRelease() }
            updateChecking = false
            val info = r.getOrNull()
            if (info == null) {
                if (!silent) notify("检查更新失败：" + (r.exceptionOrNull()?.message ?: "网络错误"))
                return@launch
            }
            val current = appVersionName()
            if (compareVersion(info.latest, current) > 0) {
                // 同一个版本点过「稍后再说」就不再提示，直到有更新的版本
                // （2026-12-12 Tanaka）；手动检查不受影响。
                if (!silent || info.latest != prefs.dismissedUpdate) {
                    updateInfo = info.copy(current = current)
                }
            } else if (!silent) {
                notify("已是最新版本（v$current）")
            }
        }
    }

    fun dismissUpdate() {
        updateInfo?.let { prefs.dismissedUpdate = it.latest }
        updateInfo = null
    }

    /**
     * 取最新 Release。**先走 Atom 源，API 只作兜底**（2026-12-12 真机 403）。
     *
     * GitHub 未登录 API 是每 IP 每小时 60 次 —— 听起来够用，但手机网络是
     * 共享出口（CGNAT），一个出口 IP 后面成千上万人，额度早被别人用完了，
     * 回的就是 403。第一次检查更新能通纯属运气（刚好窗口刷新）。
     * `releases.atom` 是网页侧的订阅源，不吃这个额度，里面有版本号和更新
     * 说明；缺的只有资产清单 —— 所以 CI 的 APK 名字改成了可推导的
     * `netease-lite-<版本>.apk`（原来带 commit 短哈希，推不出来），
     * 直链按 `releases/download/v<版本>/<名字>` 拼。包大小 Atom 里没有，
     * 下载进度用响应头的 Content-Length，完整性靠系统安装器验签名兜底。
     */
    private suspend fun fetchLatestRelease(): UpdateInfo = withContext(Dispatchers.IO) {
        runCatching { fetchLatestFromAtom() }.getOrElse { fetchLatestFromApi() }
    }

    private fun fetchLatestFromAtom(): UpdateInfo {
        val req = Request.Builder()
            .url("https://github.com/yfzoyz/netease-lite-android/releases.atom")
            .header("User-Agent", Http.UA)
            .build()
        Client.http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("GitHub 返回 HTTP ${resp.code}")
            val text = resp.body?.string() ?: throw IllegalStateException("响应为空")
            // 第一个 <entry> 就是最新一版。版本号从它的链接里抠
            // （.../releases/tag/v1.2.6.5），标题是给人看的、格式不保证。
            val entry = text.substringAfter("<entry>", "").substringBefore("</entry>", "")
            val tag = Regex("""/releases/tag/(v?[^"/]+)"""").find(entry)?.groupValues?.get(1)
                ?: throw IllegalStateException("订阅源里没有版本")
            val latest = tag.replaceFirst(Regex("^v"), "")
            // 更新说明是转义过的 HTML：先反转义，再把标签剥成纯文本。
            val raw = Regex("""<content type="html">(.*?)</content>""", RegexOption.DOT_MATCHES_ALL)
                .find(entry)?.groupValues?.get(1).orEmpty()
            val notes = raw
                .replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
                .replace(Regex("(?i)<br\\s*/?>|</p>|</li>"), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
            return UpdateInfo(
                current = "",
                latest = latest,
                notes = notes,
                url = "https://github.com/yfzoyz/netease-lite-android/releases/tag/$tag",
                apkUrl = "https://github.com/yfzoyz/netease-lite-android" +
                    "/releases/download/$tag/netease-lite-$latest.apk",
                apkSize = 0,
            )
        }
    }

    /** API 兜底：Atom 挂了才走。403 多半是共享 IP 额度用完，报错里说清。 */
    private fun fetchLatestFromApi(): UpdateInfo {
        val req = Request.Builder()
            .url("https://api.github.com/repos/yfzoyz/netease-lite-android/releases/latest")
            .header("User-Agent", Http.UA)
            .header("Accept", "application/vnd.github+json")
            .build()
        Client.http.newCall(req).execute().use { resp ->
            if (resp.code == 403 || resp.code == 429) {
                throw IllegalStateException("GitHub 接口限流（HTTP ${resp.code}），过一会儿再试")
            }
            if (!resp.isSuccessful) throw IllegalStateException("GitHub 返回 HTTP ${resp.code}")
            val text = resp.body?.string() ?: throw IllegalStateException("响应为空")
            val j = JSONObject(text)
            val latest = j.optString("tag_name").replaceFirst(Regex("^v"), "")
            val url = j.optString("html_url").ifEmpty {
                "https://github.com/yfzoyz/netease-lite-android/releases/latest"
            }
            var apkUrl = ""
            var apkSize = 0L
            val assets = j.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apkUrl = a.optString("browser_download_url")
                        apkSize = a.optLong("size")
                        break
                    }
                }
            }
            return UpdateInfo(
                current = "", latest = latest, notes = j.optString("body"),
                url = url, apkUrl = apkUrl, apkSize = apkSize,
            )
        }
    }

    /** a>b 返回 1，相等 0，a<b -1。 */
    private fun compareVersion(a: String, b: String): Int {
        fun parts(v: String) = v.replaceFirst(Regex("^v"), "")
            .split('.', '-', '+')
            .map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
            if (d != 0) return if (d > 0) 1 else -1
        }
        return 0
    }

    /**
     * 在线升级：把新版 APK 下到缓存，然后拉系统安装器。
     *
     * 几处保底：
     *  - 先下到 `.part`，字节数和 Release 报的大小对上才改名 —— 下一半断了
     *    绝不拿半个包去拉安装器（系统只会报一句「解析包失败」，无从下手）。
     *  - 「安装未知应用」没授权时先送去系统设置那一页，回来再点一次即可，
     *    包已经在缓存里、不会重下（同版本同大小直接复用）。
     *  - GitHub 直链会 302 到 CDN，OkHttp 默认跟随，不用自己处理。
     */
    fun downloadAndInstallUpdate(info: UpdateInfo) {
        if (updateProgress >= 0 || info.apkUrl.isEmpty()) return
        val ctx = app
        updateProgress = 0
        scope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = java.io.File(ctx.cacheDir, "updates").apply { mkdirs() }
                    val target = java.io.File(dir, "netease-lite-${info.latest}.apk")
                    // 同版本包已下好就直接复用拉安装器，不重下
                    // （2026-12-12 Tanaka：取消安装后回来又重下一次）。
                    // Atom 检查更新拿不到包大小，旧条件要求 apkSize>0
                    // 才复用，等于永远不复用；.part 改名只发生在
                    // 下载完整之后，target 存在即可信。
                    if (target.exists() && target.length() > 0 &&
                        (info.apkSize <= 0 || target.length() == info.apkSize)
                    ) {
                        return@withContext target
                    }
                    val part = java.io.File(dir, target.name + ".part")
                    val req = Request.Builder().url(info.apkUrl)
                        .header("User-Agent", Http.UA).build()
                    Client.http.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IllegalStateException("下载返回 HTTP ${resp.code}")
                        val body = resp.body ?: throw IllegalStateException("下载响应为空")
                        val total = if (info.apkSize > 0) info.apkSize else body.contentLength()
                        body.byteStream().use { input ->
                            java.io.FileOutputStream(part).use { out ->
                                val buf = ByteArray(64 * 1024)
                                var done = 0L
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    out.write(buf, 0, n)
                                    done += n
                                    if (total > 0) {
                                        updateProgress = (done * 100 / total).toInt().coerceIn(0, 100)
                                    }
                                }
                            }
                        }
                    }
                    if (info.apkSize > 0 && part.length() != info.apkSize) {
                        val got = part.length()
                        part.delete()
                        throw IllegalStateException("下载不完整（$got / ${info.apkSize} 字节）")
                    }
                    target.delete()
                    if (!part.renameTo(target)) throw IllegalStateException("安装包落盘失败")
                    target
                }
            }
            updateProgress = -1
            val apk = file.getOrNull()
            if (apk == null) {
                notify("升级包下载失败：" + (file.exceptionOrNull()?.message ?: "网络错误"))
                return@launch
            }
            if (!ctx.packageManager.canRequestPackageInstalls()) {
                notify("包下好了。先允许本应用「安装未知应用」，回来再点一次下载安装")
                runCatching {
                    ctx.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            android.net.Uri.parse("package:" + ctx.packageName),
                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                return@launch
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(
                ctx, ctx.packageName + ".fileprovider", apk,
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { ctx.startActivity(intent) }
                .onFailure { notify("拉不起系统安装器：" + (it.message ?: "未知错误")) }
        }
    }

}
