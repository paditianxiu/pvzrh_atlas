package com.padi.pvzrh_atlas

import android.app.Application
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.bitmapConfig
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 主题切换动画会用软件 Canvas 绘制页面，禁用硬件 Bitmap 避免崩溃
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .bitmapConfig(Bitmap.Config.ARGB_8888)
                .build()
        }
    }
}
