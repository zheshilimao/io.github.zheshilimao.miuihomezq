package io.github.zheshilimao.miuihomezq.feats.hook

import io.github.zheshilimao.miuihomezq.Logx

import android.app.Activity
import android.view.View
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * 抽屉相关增强，移植自 HyperCeiler（作用域 `com.miui.home`）：
 *
 * - 移除「全部」分页
 * - 移除「编辑」按钮
 * - 按拼音顺序排列
 * - 拼音首字母搜索
 *
 * 所有开关都在 hook 内实时判断，设置页改动后无需重启桌面。
 */
object HomeDrawerHooks {
    private const val TAG = "DualBadge"

    private val hiddenEditorViews: MutableSet<View> =
        Collections.newSetFromMap(WeakHashMap<View, Boolean>())
    private var itemViewTypeMethod: Method? = null
    private var itemViewField: Field? = null

    fun install(module: XposedInterface, loader: ClassLoader) {
        safe("AppDrawer") { installAppDrawer(module, loader) }
        safe("PinyinArrangement") { installPinyinArrangement(module, loader) }
        safe("PinyinSearch") { installPinyinSearch(module, loader) }
    }

    fun onFeaturesChanged() {
        if (!DesktopFeatures.drawerEditor && hiddenEditorViews.isNotEmpty()) {
            hiddenEditorViews.forEach { it.visibility = View.VISIBLE }
            hiddenEditorViews.clear()
        }
    }

    // ── 移除「全部」分页 / 「编辑」按钮 ─────────────────────────────────────

    private fun installAppDrawer(module: XposedInterface, loader: ClassLoader) {
        val base = "com.miui.home.launcher.allapps.category.BaseAllAppsCategoryListContainer"
        val fallback = "com.miui.home.launcher.allapps.category.AllAppsCategoryListContainer"
        val build = Reflect.findMethod(Reflect.loadClass(loader, base), "buildSortCategoryList")
            ?: Reflect.findMethod(Reflect.loadClass(loader, fallback), "buildSortCategoryList")

        if (build == null) {
            Logx.w(TAG, "buildSortCategoryList not found, skip drawer all-page hook")
        } else {
            module.hook(build).intercept { chain ->
                val result = chain.proceed()
                if (!DesktopFeatures.drawerAll) return@intercept result
                val list = result as? MutableList<*> ?: return@intercept result
                if (list.size > 1) {
                    runCatching { list.removeAt(0) }
                    list
                } else {
                    result
                }
            }
            Logx.i(TAG, "hooked buildSortCategoryList")
        }

        val adapter = Reflect.loadClass(
            loader,
            "com.miui.home.launcher.allapps.AllAppsGridAdapter",
        )
        val bindMethods = methodsFor(adapter, "onBindViewHolder")
        if (bindMethods.isEmpty()) {
            Logx.w(TAG, "AllAppsGridAdapter.onBindViewHolder not found, skip editor hook")
            return
        }
        bindMethods.forEach { method ->
            module.hook(method).intercept { chain ->
                val result = chain.proceed()
                runCatching { applyEditorButton(chain.getArgs().getOrNull(0)) }
                result
            }
        }
        Logx.i(TAG, "hooked AllAppsGridAdapter.onBindViewHolder x${bindMethods.size}")
    }

    private fun applyEditorButton(holder: Any?) {
        if (holder == null) return
        val typeMethod = itemViewTypeMethod
            ?: Reflect.findMethodByArity(holder.javaClass, "getItemViewType", 0)
                ?.also { itemViewTypeMethod = it }
            ?: return
        val type = runCatching { typeMethod.invoke(holder) }.getOrNull() as? Int ?: return
        if (type != EDITOR_ITEM_TYPE) return

        val field = itemViewField
            ?: Reflect.findField(holder.javaClass, "itemView")?.also { itemViewField = it }
            ?: return
        val itemView = runCatching { field.get(holder) }.getOrNull() as? View ?: return
        if (DesktopFeatures.drawerEditor) {
            itemView.visibility = View.INVISIBLE
            hiddenEditorViews += itemView
        } else if (hiddenEditorViews.remove(itemView)) {
            itemView.visibility = View.VISIBLE
        }
    }

    // ── 按拼音顺序排列 ───────────────────────────────────────────────────────

    private fun installPinyinArrangement(module: XposedInterface, loader: ClassLoader) {
        val pinyinClass = Reflect.loadClass(loader, "com.github.promeg.pinyinhelper.Pinyin")
        val toPinyin = Reflect.findMethod(
            pinyinClass,
            "toPinyin",
            String::class.java,
            String::class.java,
        )
        val isChinese = Reflect.findMethod(pinyinClass, "isChinese", Char::class.javaPrimitiveType!!)
        val trim = Reflect.findMethod(
            Reflect.loadClass(loader, "com.miui.home.launcher.common.Utilities"),
            "trim",
            CharSequence::class.java,
        )
        val compute = Reflect.findMethod(
            Reflect.loadClass(loader, "com.miui.home.launcher.compat.AlphabeticIndexCompat"),
            "computeSectionName",
            CharSequence::class.java,
        )

        if (compute != null) {
            module.hook(compute).intercept { chain ->
                if (!DesktopFeatures.drawerPinyin) return@intercept chain.proceed()
                val computed = runCatching {
                    computeSectionName(
                        chain.getThisObject(),
                        chain.getArgs().getOrNull(0) as? CharSequence,
                        trim,
                        toPinyin,
                        isChinese,
                    )
                }.getOrNull()
                computed ?: chain.proceed()
            }
            Logx.i(TAG, "hooked AlphabeticIndexCompat.computeSectionName")
        } else {
            Logx.w(TAG, "AlphabeticIndexCompat.computeSectionName not found")
        }

        val onAppsUpdated = Reflect.findMethod(
            Reflect.loadClass(loader, "com.miui.home.launcher.allapps.BaseAlphabeticalAppsList"),
            "onAppsUpdated",
        )
        if (onAppsUpdated == null) {
            Logx.w(TAG, "BaseAlphabeticalAppsList.onAppsUpdated not found")
            return
        }
        module.hook(onAppsUpdated).intercept { chain ->
            if (!DesktopFeatures.drawerPinyin) return@intercept chain.proceed()
            val activity = Reflect.fieldValue(chain.getThisObject(), "mLauncher") as? Activity
            if (activity == null) return@intercept chain.proceed()

            val configuration = activity.resources.configuration
            val saved = configuration.locales
            configuration.setLocale(Locale.SIMPLIFIED_CHINESE)
            try {
                chain.proceed()
            } finally {
                configuration.setLocales(saved)
            }
        }
        Logx.i(TAG, "hooked BaseAlphabeticalAppsList.onAppsUpdated")
    }

    private fun computeSectionName(
        target: Any?,
        source: CharSequence?,
        trim: Method?,
        toPinyin: Method?,
        isChinese: Method?,
    ): String? {
        if (source == null || source.isEmpty()) return null
        val trimmed = Reflect.invoke(null, trim, source) as? String ?: source.toString().trim()

        if (Reflect.invoke(null, isChinese, source[0]) == true) {
            val pinyin = Reflect.invoke(null, toPinyin, source.toString(), "") as? String
            if (!pinyin.isNullOrEmpty()) return pinyin.substring(0, 1)
        }

        val baseIndex = Reflect.fieldValue(target, "mBaseIndex") ?: return null
        val bucketIndex = Reflect.invokeByName(baseIndex, "getBucketIndex", trimmed) ?: return null
        val bucketLabel =
            Reflect.invokeByName(baseIndex, "getBucketLabel", bucketIndex) as? String ?: return null
        val trimmedLabel = Reflect.invoke(null, trim, bucketLabel) as? String ?: bucketLabel
        if (trimmedLabel.isNotEmpty() || trimmed.isEmpty()) return bucketLabel

        val codePoint = trimmed.codePointAt(0)
        return when {
            Character.isDigit(codePoint) -> "…"
            Character.isLetter(codePoint) ->
                Reflect.fieldValue(target, "mDefaultMiscLabel") as? String ?: "∙"
            else -> "∙"
        }
    }

    // ── 拼音首字母搜索 ───────────────────────────────────────────────────────

    private fun installPinyinSearch(module: XposedInterface, loader: ClassLoader) {
        val toPinyin = Reflect.findMethod(
            Reflect.loadClass(loader, "com.github.promeg.pinyinhelper.Pinyin"),
            "toPinyin",
            String::class.java,
            String::class.java,
        )
        val getLabel = Reflect.findMethod(
            Reflect.loadClass(loader, "com.miui.home.model.api.ItemInfo"),
            "getLabel",
        )
        val toComponentKey = Reflect.findMethod(
            Reflect.loadClass(loader, "com.miui.home.launcher.BaseAppInfo"),
            "toComponentKey",
        )
        val getApps = Reflect.findMethod(
            Reflect.loadClass(loader, "com.miui.home.launcher.allapps.AllAppsStore"),
            "getApps",
        )
        val target = Reflect.findMethod(
            Reflect.loadClass(
                loader,
                "com.miui.home.launcher.allapps.search.DefaultAppSearchAlgorithm",
            ),
            "getTitleMatchResult",
            String::class.java,
        )

        if (toPinyin == null || getLabel == null || toComponentKey == null ||
            getApps == null || target == null
        ) {
            Logx.w(TAG, "pinyin search members not found, skip")
            return
        }

        val search = PinyinInitialSearch(toPinyin, getLabel, toComponentKey, getApps)
        module.hook(target).intercept { chain ->
            val result = chain.proceed()
            if (!DesktopFeatures.drawerSearchPinyinInitial) return@intercept result
            val query = chain.getArgs().getOrNull(0) as? String
            runCatching { search.merge(chain.getThisObject(), query, result) }
                .getOrDefault(result)
        }
        Logx.i(TAG, "hooked DefaultAppSearchAlgorithm.getTitleMatchResult")
    }

    private fun methodsFor(clazz: Class<*>?, name: String): List<Method> {
        val all = Reflect.findMethods(clazz, name)
        if (clazz == null) return all
        val declared = all.filter { it.declaringClass == clazz }
        return declared.ifEmpty { all }
    }

    private inline fun safe(label: String, block: () -> Unit) {
        runCatching(block).onFailure { Logx.w(TAG, "$label install failed", it) }
    }

    private const val EDITOR_ITEM_TYPE = 64
}

/**
 * 在桌面原有的「整串拼音 startsWith」匹配之后，补一轮拼音首字母匹配。
 * 例如「元宝」(yuan bao) 可以用 `yb` 搜到。
 */
private class PinyinInitialSearch(
    private val toPinyin: Method,
    private val getLabel: Method,
    private val toComponentKey: Method,
    private val getApps: Method,
) {
    private val initialsCache = ConcurrentHashMap<String, String>()
    private val charInitialCache = ConcurrentHashMap<Char, String>()

    fun merge(algorithm: Any?, query: String?, origin: Any?): Any? {
        val normalized = normalize(query ?: return origin)
        if (normalized.length < MIN_QUERY_LENGTH) return origin

        val apps = snapshotApps(algorithm)
        if (apps.isEmpty()) return origin

        val merged = mutableListOf<Any?>()
        val seen = HashSet<Any?>()
        if (origin is Collection<*>) {
            origin.forEach { item ->
                if (item != null && seen.add(item)) merged += item
            }
        }

        val hits = mutableListOf<Pair<Any, String>>()
        for (app in apps) {
            if (app == null) continue
            try {
                val label = (getLabel.invoke(app) as? CharSequence)?.toString() ?: continue
                if (label.isEmpty() || label.length > MAX_LABEL_LENGTH) continue
                if (!isSubsequence(normalized, initials(label))) continue
                val key = toComponentKey.invoke(app) ?: continue
                hits += key to label
            } catch (_: Throwable) {
                // 单个应用异常不影响整体搜索
            }
        }
        if (hits.isEmpty()) return origin

        hits.sortBy { it.second }
        hits.forEach { (key, _) -> if (seen.add(key)) merged += key }
        return merged
    }

    private fun snapshotApps(algorithm: Any?): List<Any?> {
        val store = Reflect.fieldValue(algorithm, "mAllAppsStore") ?: return emptyList()
        val apps = try {
            getApps.invoke(store) as? Collection<*>
        } catch (_: Throwable) {
            null
        } ?: return emptyList()

        return try {
            ArrayList(apps)
        } catch (_: Throwable) {
            val safe = mutableListOf<Any?>()
            try {
                for (app in apps) safe += app
            } catch (_: Throwable) {
                return emptyList()
            }
            safe
        }
    }

    private fun initials(label: String): String {
        initialsCache[label]?.let { return it }
        val builder = StringBuilder(label.length)
        for (c in label) {
            when {
                c.code < 128 && c.isLetterOrDigit() -> builder.append(c.lowercaseChar())
                c.isLetter() -> builder.append(charInitial(c))
            }
        }
        val value = builder.toString()
        if (initialsCache.size >= CACHE_LIMIT) initialsCache.clear()
        initialsCache[label] = value
        return value
    }

    private fun charInitial(c: Char): String {
        charInitialCache[c]?.let { return it }
        val pinyin = try {
            toPinyin.invoke(null, c.toString(), "") as? String
        } catch (_: Throwable) {
            null
        }
        val initial = if (pinyin.isNullOrEmpty()) {
            ""
        } else {
            pinyin.substring(0, 1).lowercase(Locale.ROOT)
        }
        if (charInitialCache.size >= CACHE_LIMIT) charInitialCache.clear()
        charInitialCache[c] = initial
        return initial
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).replace(WHITESPACE, "")

    private fun isSubsequence(query: String, target: String): Boolean {
        if (target.isEmpty()) return false
        var index = 0
        for (i in target.indices) {
            if (index < query.length && query[index] == target[i]) index++
            if (index == query.length) return true
        }
        return index == query.length
    }

    private companion object {
        private const val MAX_LABEL_LENGTH = 48
        private const val MIN_QUERY_LENGTH = 2
        private const val CACHE_LIMIT = 512
        private val WHITESPACE = Regex("\\s+")
    }
}
