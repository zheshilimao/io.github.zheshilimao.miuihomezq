package io.github.zheshilimao.miuihomezq

import android.app.Application

class DualBadgeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        RemoteSettingsSync.init(this)
    }
}
