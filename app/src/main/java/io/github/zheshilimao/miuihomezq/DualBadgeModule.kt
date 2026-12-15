package io.github.zheshilimao.miuihomezq

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.UserHandle
import android.util.Log
import android.view.View
import io.github.zheshilimao.miuihomezq.feats.hook.BadgeStyle
import io.github.zheshilimao.miuihomezq.feats.hook.BadgeStyleDrawable
import io.github.zheshilimao.miuihomezq.feats.hook.DesktopFeatures
import io.github.zheshilimao.miuihomezq.feats.hook.HomeDrawerHooks
import io.github.zheshilimao.miuihomezq.feats.hook.HomeOtherHooks
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 双开角标美化（HyperOS / MIUI OS3 桌面）。
 *
 * 入口是 `getBadgeDrawable(Context, UserHandle)`，MIUI 桌面里有两份完全一样的实现：
 * `LayerAdaptiveIconDrawableUtils`（AdaptiveIconDrawable 图标）与 `IconCache`
 * （BitmapDrawable 图标，XSpace 双开应用走这条）。两者都只在应用不属于当前用户时被调用，
 * 所以这个 hook 天然只会命中双开 / 工作资料等“其他用户”的图标，普通应用不受影响。
 * 方法内部是 `PackageManager.getUserBadgedIcon(图标尺寸的透明位图, user)`，
 * 返回的 Drawable 就是左下角那个角标本身。
 */
class DualBadgeModule : XposedModule() {

    private val receiverRegistered = AtomicBoolean(false)

    @Volatile
    private var moduleUid: Int = Int.MIN_VALUE

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        debugLog(
            Log.INFO,
            TAG,
            "loaded in ${param.getProcessName()} on $frameworkName($frameworkVersionCode), api=$apiVersion",
        )
    }

    override fun onPackageLoaded(param: PackageLoadedParam) {
        if (param.getPackageName() != ModuleSettings.HOST_PACKAGE) return

        val classLoader = runCatching { param.getDefaultClassLoader() }.getOrNull() ?: run {
            debugLog(Log.WARN, TAG, "class loader unavailable, skip")
            return
        }

        val prefs = runCatching { getRemotePreferences(ModuleSettings.PREFS_NAME) }.getOrNull()
        BadgeStyle.load(prefs)
        DesktopFeatures.load(prefs)
        debugLog(
            Log.INFO,
            TAG,
            "prefs loaded: enabled=${BadgeStyle.enabled}, style=${BadgeStyle.style}, dualOnly=${BadgeStyle.dualOnly}",
        )
        debugLog(
            Log.INFO,
            TAG,
            "desktop features: drawerAll=${DesktopFeatures.drawerAll}, editor=${DesktopFeatures.drawerEditor}, " +
                "pinyin=${DesktopFeatures.drawerPinyin}, " +
                "pinyinSearch=${DesktopFeatures.drawerSearchPinyinInitial}, noPrestart=${DesktopFeatures.disablePrestart}",
        )

        hookBadgeProvider(classLoader, BADGE_UTILS_CLASS, "LayerAdaptiveIconDrawableUtils")
        hookBadgeProvider(classLoader, ICON_CACHE_CLASS, "IconCache")
        installReceiverHook(classLoader)

        HomeDrawerHooks.install(this, classLoader)
        HomeOtherHooks.install(this, classLoader)
    }

    /** 仅 debug 构建写 Xposed 日志，release 构建静默。 */
    private fun debugLog(
        priority: Int,
        tag: String,
        message: String,
        throwable: Throwable? = null,
    ) {
        if (!BuildConfig.DEBUG) return
        if (throwable == null) log(priority, tag, message) else log(priority, tag, message, throwable)
    }

    // ── Hook ────────────────────────────────────────────────────────────────

    /**
     * 两个类里各有一份 `getBadgeDrawable(Context, UserHandle)`：
     *
     * - `LayerAdaptiveIconDrawableUtils`：图标本身是 `AdaptiveIconDrawable` 时走这里，
     *   角标作为额外图层交给 `LayerAdaptiveIconDrawable`。
     * - `IconCache`：图标是 `BitmapDrawable`（XSpace 双开应用就是这种）时走这里，
     *   角标被塞进 `BadgeDrawable(原图标, 角标)`。
     *
     * 两处都返回“图标尺寸的透明位图 + 左下角角标”，所以可以共用同一个替换实现。
     */
    private fun hookBadgeProvider(classLoader: ClassLoader, className: String, label: String) {
        val clazz = runCatching {
            Class.forName(className, false, classLoader)
        }.getOrNull() ?: run {
            debugLog(Log.WARN, TAG, "$label not found")
            return
        }
        val method = runCatching {
            clazz.getDeclaredMethod(
                "getBadgeDrawable",
                Context::class.java,
                UserHandle::class.java,
            )
        }.getOrNull() ?: run {
            debugLog(Log.WARN, TAG, "$label.getBadgeDrawable not found")
            return
        }

        runCatching {
            hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val original = chain.proceed()
                    runCatching {
                        val args = chain.getArgs()
                        val context = args.getOrNull(0) as? Context
                        val user = args.getOrNull(1) as? UserHandle
                        val source = original as? Drawable
                        if (context != null && source != null && BadgeStyle.shouldAffect(user)) {
                            BadgeStyleDrawable(source)
                        } else {
                            original
                        }
                    }.getOrDefault(original)
                }
            debugLog(Log.INFO, TAG, "hook $label.getBadgeDrawable installed")
        }.onFailure {
            debugLog(Log.WARN, TAG, "hook $label.getBadgeDrawable failed", it)
        }
    }

    // ── 实时应用设置 ─────────────────────────────────────────────────────────

    /**
     * 远程偏好是进程启动时的快照，切换设置后桌面进程读不到新值。
     * 因此设置页会额外发一个广播，这里收到后直接更新内存状态并重绘桌面。
     */
    private fun installReceiverHook(classLoader: ClassLoader) {
        val attach = runCatching {
            Application::class.java.getDeclaredMethod("attach", Context::class.java)
        }.getOrNull() ?: return
        attach.isAccessible = true

        runCatching {
            hook(attach)
                .setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH)
                .intercept { chain ->
                    val result = chain.proceed()
                    runCatching {
                        (chain.getThisObject() as? Application)?.let(::registerApplyReceiver)
                    }
                    result
                }
        }.onFailure {
            debugLog(Log.WARN, TAG, "hook Application.attach failed", it)
        }

        // 模块热加载时 attach 可能已经执行过，补一次注册
        runCatching {
            Class.forName("android.app.ActivityThread")
                .getDeclaredMethod("currentApplication")
                .apply { isAccessible = true }
                .invoke(null) as? Application
        }.getOrNull()?.let(::registerApplyReceiver)
    }

    private fun registerApplyReceiver(application: Application) {
        if (!receiverRegistered.compareAndSet(false, true)) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != ModuleSettings.ACTION_APPLY) return

                val senderUid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    sentFromUid
                } else {
                    -1
                }
                if (senderUid >= 0 && !isModuleUid(context, senderUid)) {
                    debugLog(Log.WARN, TAG, "ignore apply broadcast from uid $senderUid")
                    return
                }

                BadgeStyle.update(
                    enabled = intent.getBooleanExtra(ModuleSettings.EXTRA_ENABLED, BadgeStyle.enabled),
                    mode = intent.getStringExtra(ModuleSettings.EXTRA_MODE),
                    dualOnly = intent.getBooleanExtra(ModuleSettings.EXTRA_DUAL_ONLY, BadgeStyle.dualOnly),
                )
                DesktopFeatures.update(
                    intent.getBundleExtra(ModuleSettings.EXTRA_FEATURES),
                )
                HomeDrawerHooks.onFeaturesChanged()
                HomeOtherHooks.onFeaturesChanged()
                debugLog(
                    Log.INFO,
                    TAG,
                    "live style applied: style=${BadgeStyle.style}, " +
                        "drawerAll=${DesktopFeatures.drawerAll}, editor=${DesktopFeatures.drawerEditor}, " +
                        "pinyin=${DesktopFeatures.drawerPinyin}, " +
                        "pinyinSearch=${DesktopFeatures.drawerSearchPinyinInitial}, " +
                        "noPrestart=${DesktopFeatures.disablePrestart}",
                )
                refreshLauncherViews()
            }
        }

        val filter = IntentFilter(ModuleSettings.ACTION_APPLY)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                application.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                application.registerReceiver(receiver, filter)
            }
            debugLog(Log.INFO, TAG, "apply receiver registered")
        }.onFailure {
            debugLog(Log.WARN, TAG, "register apply receiver failed", it)
        }
    }

    private fun isModuleUid(context: Context, uid: Int): Boolean {
        val cached = moduleUid
        if (cached != Int.MIN_VALUE) return cached == uid

        val resolved = runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    BuildConfig.APPLICATION_ID,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(BuildConfig.APPLICATION_ID, 0)
            }
            info.applicationInfo?.uid
        }.getOrNull() ?: return true

        moduleUid = resolved
        return resolved == uid
    }

    /** 角标每帧重绘，但静态桌面不会自动重绘，这里手动把根视图标脏。 */
    private fun refreshLauncherViews() {
        runCatching {
            val wmgClass = Class.forName("android.view.WindowManagerGlobal")
            val instance = wmgClass.getMethod("getInstance").invoke(null)
            val viewsField = wmgClass.getDeclaredField("mViews").apply { isAccessible = true }
            (viewsField.get(instance) as? Collection<*>)?.forEach { view ->
                (view as? View)?.postInvalidateOnAnimation()
            }
        }
    }

    private companion object {
        private const val TAG = "DualBadge"
        private const val BADGE_UTILS_CLASS =
            "com.miui.home.common.drawable.LayerAdaptiveIconDrawableUtils"
        private const val ICON_CACHE_CLASS = "com.miui.home.model.core.IconCache"
    }
}
