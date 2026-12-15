package io.github.zheshilimao.miuihomezq

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * LSPosed 远程偏好必须通过 XposedService 写入；直接写模块本地的
 * SharedPreferences，宿主进程是读不到的。
 *
 * 远程偏好是“进程启动时的快照”，所以改完设置还会额外广播给正在运行的桌面进程，
 * 由模块在桌面进程里即时更新（见 DualBadgeModule）。
 */
object RemoteSettingsSync : XposedServiceHelper.OnServiceListener {
    private const val TAG = "DualBadge"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var service: XposedService? = null

    @Volatile
    var isServiceBound: Boolean = false
        private set

    val apiVersion: Int
        get() = runCatching { service?.apiVersion ?: 0 }.getOrDefault(0)

    val frameworkName: String
        get() = runCatching { service?.frameworkName }.getOrNull().orEmpty()

    val frameworkVersion: String
        get() = runCatching { service?.frameworkVersion }.getOrNull().orEmpty()

    private val registered = AtomicBoolean(false)
    private val listeners = CopyOnWriteArraySet<(Boolean) -> Unit>()
    private val lock = Any()
    private var dirty = true

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "DualBadge-RemotePrefs").apply { isDaemon = true }
    }

    fun init(context: Context) {
        appContext = context.applicationContext ?: context
        if (!registered.compareAndSet(false, true)) return
        runCatching { XposedServiceHelper.registerListener(this) }
            .onFailure { Logx.w(TAG, "register XposedService listener failed", it) }
    }

    fun addServiceStateListener(listener: (Boolean) -> Unit) {
        listeners.add(listener)
        listener(isServiceBound)
    }

    fun removeServiceStateListener(listener: (Boolean) -> Unit) {
        listeners.remove(listener)
    }

    override fun onServiceBind(service: XposedService) {
        this.service = service
        isServiceBound = true
        Logx.i(TAG, "XposedService bound, api=${service.apiVersion}")
        notifyServiceState()
        requestPush()
    }

    override fun onServiceDied(service: XposedService) {
        if (this.service === service) this.service = null
        isServiceBound = false
        Logx.w(TAG, "XposedService died")
        notifyServiceState()
    }

    fun requestPush() {
        synchronized(lock) { dirty = true }
        flush()
    }

    /** 通知正在运行的桌面进程立即切换样式，无需重启桌面。 */
    fun broadcastApply(
        context: Context,
        enabled: Boolean,
        mode: String,
        dualOnly: Boolean,
        features: Bundle? = null,
    ) {
        runCatching {
            val intent = Intent(ModuleSettings.ACTION_APPLY).apply {
                setPackage(ModuleSettings.HOST_PACKAGE)
                putExtra(ModuleSettings.EXTRA_ENABLED, enabled)
                putExtra(ModuleSettings.EXTRA_MODE, mode)
                putExtra(ModuleSettings.EXTRA_DUAL_ONLY, dualOnly)
                if (features != null) putExtra(ModuleSettings.EXTRA_FEATURES, features)
            }
            context.sendBroadcast(intent)
        }.onFailure { Logx.w(TAG, "broadcast apply failed", it) }
    }

    private fun notifyServiceState() {
        val bound = isServiceBound
        listeners.forEach { listener -> runCatching { listener(bound) } }
    }

    private fun flush() {
        val context = appContext ?: return
        val currentService = service ?: return
        synchronized(lock) {
            if (!dirty) return
            dirty = false
        }
        executor.execute {
            val success = runCatching {
                val local = context.getSharedPreferences(ModuleSettings.PREFS_NAME, Context.MODE_PRIVATE)
                val remote = currentService.getRemotePreferences(ModuleSettings.PREFS_NAME)
                val editor = remote.edit()
                local.all.forEach { (key, value) -> editor.putValue(key, value) }
                editor.commit()
            }.getOrDefault(false)
            if (success) {
                Logx.i(TAG, "settings pushed to LSPosed remote preferences")
            } else {
                synchronized(lock) { dirty = true }
                Logx.w(TAG, "push settings to LSPosed remote preferences failed")
            }
        }
    }
}

private fun SharedPreferences.Editor.putValue(key: String, value: Any?) {
    when (value) {
        null -> remove(key)
        is Boolean -> putBoolean(key, value)
        is Int -> putInt(key, value)
        is Long -> putLong(key, value)
        is Float -> putFloat(key, value)
        is String -> putString(key, value)
        is Set<*> -> putStringSet(key, value.mapNotNull { it as? String }.toSet())
        else -> putString(key, value.toString())
    }
}
