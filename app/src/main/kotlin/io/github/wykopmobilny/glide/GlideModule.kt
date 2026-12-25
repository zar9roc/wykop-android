package io.github.wykopmobilny.glide

import android.content.Context
import android.graphics.drawable.PictureDrawable
import android.util.Log
import com.bumptech.glide.Glide
import com.bumptech.glide.GlideBuilder
import com.bumptech.glide.Registry
import com.bumptech.glide.annotation.GlideModule
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.module.AppGlideModule
import com.caverock.androidsvg.SVG
import dagger.android.HasAndroidInjector
import io.github.wykopmobilny.BuildConfig
import io.github.wykopmobilny.api.RetryInterceptor
import okhttp3.OkHttpClient
import java.io.InputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@GlideModule
class GlideModule : AppGlideModule() {
    @Inject
    lateinit var okHttpClient: OkHttpClient

    override fun applyOptions(
        context: Context,
        builder: GlideBuilder,
    ) {
        if (!BuildConfig.DEBUG) {
            builder.setLogLevel(Log.ERROR)
        }
    }

    override fun registerComponents(
        context: Context,
        glide: Glide,
        registry: Registry,
    ) {
        (context.applicationContext as HasAndroidInjector).androidInjector().inject(this)

        val builder =
            okHttpClient
                .newBuilder()
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .connectTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(RetryInterceptor())
                // Sieciowy (nie aplikacyjny) - liczy bajty realnie pobierane z sieci.
                .addNetworkInterceptor(GlideProgressSupport.interceptor)
        registry.append(GlideUrl::class.java, InputStream::class.java, OkHttpUrlLoader.Factory(builder.build()))
        registry
            .register(SVG::class.java, PictureDrawable::class.java, SvgDrawableTranscoder())
            .append(InputStream::class.java, SVG::class.java, SvgDecoder())
    }
}
