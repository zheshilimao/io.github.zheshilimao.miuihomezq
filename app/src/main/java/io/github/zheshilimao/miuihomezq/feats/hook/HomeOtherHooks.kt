package io.github.zheshilimao.miuihomezq.feats.hook

import io.github.zheshilimao.miuihomezq.Logx

import android.app.Activity
import android.os.Bundle
import dalvik.system.DexFile
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap

/**
 * 其他桌面增强，移植自 HyperCeiler（作用域 `com.miui.home`）：
 *
 * - 禁用应用预加载：OS3 桌面由 `PreLaunchAppUtil` 在按下图标时预启动进程；
 * - 桌面快捷方式管理：解锁系统隐藏的 `AllHideAppActivity`。
 */
object HomeOtherHooks {
    private const val TAG = "DualBadge"
    private const val ALL_HIDE_APP_ACTIVITY = "com.miui.home.settings.AllHideAppActivity"
    private const val MAX_FIELD_SCAN = 48

    private val PRESTART_PROPERTIES = setOf(
        "persist.sys.usap_pool_enabled",
        "persist.sys.dynamic_usap_enabled",
        "persist.sys.prestart.proc",
        "persist.sys.prestart.feedback.enable",
        "persist.sys.launch_response_optimization.enable",
    )

    private var touchDownField: Field? = null
    private var originalTouchDown: Boolean? = null

    /** 已经 hook 过的 `isHideAppValid`，避免懒查找时重复安装。 */
    private val hookedHideAppValid: MutableSet<Method> =
        Collections.newSetFromMap(WeakHashMap<Method, Boolean>())

    /** 从桌面 APK 里扫出来的候选类，只扫一次。 */
    private val dexCandidates = LinkedHashSet<Class<*>>()
    private var dexScanned = false

    fun install(module: XposedInterface, loader: ClassLoader) {
        safe("DisablePrestart") { installDisablePrestart(module, loader) }
        safe("ShowAllHideApp") { installShowAllHideApp(module, loader) }
    }

    fun onFeaturesChanged() {
        applyPrestartField()
    }

    // ── 禁用应用预加载 ───────────────────────────────────────────────────────

    private fun installDisablePrestart(module: XposedInterface, loader: ClassLoader) {
        val preLaunch = Reflect.loadClass(
            loader,
            "com.miui.home.isolate.Utils.PreLaunchAppUtil",
        )
        val methods = Reflect.findMethods(preLaunch, "preLaunchProcess")
        if (methods.isNotEmpty()) {
            methods.forEach { method ->
                module.hook(method).intercept { chain ->
                    if (DesktopFeatures.disablePrestart) false else chain.proceed()
                }
            }
            touchDownField = Reflect.findField(preLaunch, "isEnableTouchDown")
            originalTouchDown = touchDownField?.let { field ->
                runCatching { field.getBoolean(null) }.getOrNull()
            }
            applyPrestartField()
            Logx.i(TAG, "hooked PreLaunchAppUtil.preLaunchProcess x${methods.size}")
            return
        }

        // 兜底：没有 PreLaunchAppUtil 的版本直接拦截 SystemProperties 查询。
        val systemProperties = Reflect.loadClass(
            loader,
            "com.miui.launcher.utils.SystemProperties",
        )
        val getBoolean = Reflect.findMethod(
            systemProperties,
            "getBoolean",
            String::class.java,
            Boolean::class.javaPrimitiveType!!,
        )
        if (getBoolean == null) {
            Logx.w(TAG, "disable prestart hook target not found")
            return
        }
        module.hook(getBoolean).intercept { chain ->
            val key = chain.getArgs().getOrNull(0) as? String
            if (DesktopFeatures.disablePrestart && key in PRESTART_PROPERTIES) {
                false
            } else {
                chain.proceed()
            }
        }
        Logx.i(TAG, "hooked SystemProperties.getBoolean for prestart")
    }

    private fun applyPrestartField() {
        val field = touchDownField ?: return
        val original = originalTouchDown ?: return
        runCatching { field.setBoolean(null, if (DesktopFeatures.disablePrestart) false else original) }
    }

    // ── 桌面快捷方式管理 ─────────────────────────────────────────────────────

    /**
     * HyperCeiler 用 DexKit 扫描「使用字符串 `com.android.fileexplorer` 且声明了
     * `isHideAppValid` 的类」。本模块不引入 DexKit，改成三级查找：
     *
     * 1. `AllHideAppActivity` 及其内部类（老版本实现就在这里）；
     * 2. 设置页实例字段里持有的桌面对象（新版本把校验挪进了单独的过滤器）；
     * 3. 兜底扫描桌面 APK 的 `settings` 包与名字带 HideApp 的类。
     *
     * 全部失败时只记日志，设置页仍能打开，只是列表仍按系统默认隐藏。
     */
    private fun installShowAllHideApp(module: XposedInterface, loader: ClassLoader) {
        val activity = Reflect.loadClass(loader, ALL_HIDE_APP_ACTIVITY)
        if (activity == null) {
            Logx.w(TAG, "$ALL_HIDE_APP_ACTIVITY not found, skip shortcut manager unlock")
            return
        }

        if (hookHideAppValid(module, activityCandidates(activity)) > 0) return

        // 类里还没找到，等设置页真正打开时再做一次更彻底的查找。
        val onCreate = Reflect.findMethod(activity, "onCreate", Bundle::class.java)
        if (onCreate == null) {
            Logx.w(TAG, "onCreate not found, cannot lazily discover isHideAppValid")
            return
        }
        module.hook(onCreate).intercept { chain ->
            val result = chain.proceed()
            val target = chain.getThisObject()
            if (activity.isInstance(target) && hookedHideAppValid.isEmpty()) {
                runCatching {
                    val candidates = activityCandidates(activity)
                    collectInstanceFields(target, candidates)
                    candidates += dexCandidates
                    if (!dexScanned) {
                        dexScanned = true
                        discoverFromDex(target as? Activity, dexCandidates)
                        candidates += dexCandidates
                    }
                    hookHideAppValid(module, candidates)
                }.onFailure { Logx.w(TAG, "lazy discover isHideAppValid failed", it) }
                if (hookedHideAppValid.isEmpty()) {
                    Logx.w(TAG, "isHideAppValid still not found, shortcut manager stays default")
                }
            }
            result
        }
        Logx.i(TAG, "hooked AllHideAppActivity.onCreate for lazy discovery")
    }

    private fun activityCandidates(activity: Class<*>): MutableSet<Class<*>> {
        val result = LinkedHashSet<Class<*>>()
        addWithInnerClasses(activity, result)
        return result
    }

    private fun addWithInnerClasses(clazz: Class<*>, out: MutableSet<Class<*>>) {
        if (!out.add(clazz)) return
        runCatching { clazz.declaredClasses }.getOrDefault(emptyArray())
            .forEach { addWithInnerClasses(it, out) }
        runCatching { clazz.enclosingClass }.getOrNull()?.let { addWithInnerClasses(it, out) }
    }

    private fun hookHideAppValid(module: XposedInterface, classes: Collection<Class<*>>): Int {
        var count = 0
        for (clazz in classes) {
            Reflect.findMethods(clazz, "isHideAppValid").forEach { method ->
                if (hookedHideAppValid.add(method)) {
                    runCatching {
                        module.hook(method).intercept { true }
                        count++
                    }.onFailure { Logx.w(TAG, "hook isHideAppValid failed", it) }
                }
            }
        }
        if (count > 0) Logx.i(TAG, "hooked isHideAppValid x$count")
        return count
    }

    /** 设置页打开时会持有真正的过滤器对象，扫一层实例字段通常就能找到。 */
    private fun collectInstanceFields(target: Any?, out: MutableSet<Class<*>>) {
        if (target == null) return
        var scanned = 0
        var current: Class<*>? = target.javaClass
        while (current != null && scanned < MAX_FIELD_SCAN) {
            val fields = runCatching { current.declaredFields }.getOrDefault(emptyArray())
            for (field in fields) {
                if (scanned >= MAX_FIELD_SCAN) break
                if (Modifier.isStatic(field.modifiers) || field.type.isPrimitive) continue
                scanned++
                val value = runCatching {
                    field.isAccessible = true
                    field.get(target)
                }.getOrNull() ?: continue
                val type = value.javaClass
                if (type.name.startsWith("com.miui.home")) addWithInnerClasses(type, out)
            }
            current = current.superclass
        }
    }

    @Suppress("DEPRECATION")
    private fun discoverFromDex(target: Activity?, out: MutableSet<Class<*>>) {
        if (target == null) return
        val info = target.applicationInfo ?: return
        val loader = target.classLoader ?: return
        val packagePrefix = target.javaClass.name.substringBeforeLast('.') + "."

        val apkPaths = buildList {
            info.sourceDir?.let { add(it) }
            info.splitSourceDirs?.filterNotNull()?.let { addAll(it) }
        }
        if (apkPaths.isEmpty()) return

        val names = LinkedHashSet<String>()
        apkPaths.forEach { path ->
            runCatching {
                val dex = DexFile(path)
                try {
                    val entries = dex.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement()
                        if (!name.startsWith("com.miui.home")) continue
                        val lower = name.lowercase(Locale.ROOT)
                        if (name.startsWith(packagePrefix) ||
                            lower.contains("hideapp") ||
                            lower.contains("hiddenapp")
                        ) {
                            names += name
                        }
                    }
                } finally {
                    runCatching { dex.close() }
                }
            }.onFailure { Logx.w(TAG, "scan $path failed", it) }
        }
        if (names.isEmpty()) return

        Logx.i(TAG, "scanning ${names.size} dex classes for isHideAppValid")
        names.forEach { name ->
            Reflect.loadClass(loader, name)?.let { addWithInnerClasses(it, out) }
        }
    }

    private inline fun safe(label: String, block: () -> Unit) {
        runCatching(block).onFailure { Logx.w(TAG, "$label install failed", it) }
    }
}
