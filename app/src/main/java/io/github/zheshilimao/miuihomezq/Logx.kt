package io.github.zheshilimao.miuihomezq

import android.util.Log

/**
 * 日志开关：仅在 debug 构建输出，release 构建直接返回，不写 logcat。
 */
internal object Logx {
    private val enabled = BuildConfig.DEBUG

    fun i(tag: String, message: String) {
        if (enabled) Log.i(tag, message)
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        if (!enabled) return
        if (throwable == null) Log.w(tag, message) else Log.w(tag, message, throwable)
    }
}
