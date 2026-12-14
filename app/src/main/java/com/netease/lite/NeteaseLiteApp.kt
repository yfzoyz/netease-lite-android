package com.netease.lite

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.netease.lite.api.Client
import com.netease.lite.api.Http

/** Shared process-wide image loader; Coil requests reuse the app's OkHttp connection pool. */
class NeteaseLiteApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(
                Client.http.newBuilder()
                    .addInterceptor { chain ->
                        val request = chain.request().newBuilder()
                            .header("User-Agent", Http.UA)
                            .header("Referer", Http.BASE + "/")
                            .build()
                        chain.proceed(request)
                    }
                    .build(),
            )
            // 网抑云封面的 URL 里带内容哈希，同一条 URL 永远是同一张图。尊重服务端的
            // 短 Cache-Control 只会让磁盘缓存三天两头过期、列表一滑就重新下载解码
            // 一遍（卡顿来源之一）。图换了 URL 也会换，所以这里可以放心不看缓存头。
            .respectCacheHeaders(false)
            .build()
}
