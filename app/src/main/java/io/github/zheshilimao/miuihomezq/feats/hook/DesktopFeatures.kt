package io.github.zheshilimao.miuihomezq.feats.hook

import android.content.SharedPreferences
import android.os.Bundle
import io.github.zheshilimao.miuihomezq.ModuleSettings

/**
 * 桌面增强开关的运行状态。
 *
 * 与 [BadgeStyle] 一样，这里保存的是桌面进程内的快照：进程启动时从 LSPosed
 * 远程偏好读取，设置页修改后通过广播推送新值，所有开关都能实时生效。
 */
object DesktopFeatures {
    @Volatile
    var drawerAll: Boolean = false
        private set

    @Volatile
    var drawerEditor: Boolean = false
        private set

    @Volatile
    var drawerPinyin: Boolean = false
        private set

    @Volatile
    var drawerSearchPinyinInitial: Boolean = false
        private set

    @Volatile
    var disablePrestart: Boolean = false
        private set

    fun load(prefs: SharedPreferences?) {
        if (prefs == null) return
        drawerAll = prefs.getBoolean(ModuleSettings.KEY_DRAWER_ALL, false)
        drawerEditor = prefs.getBoolean(ModuleSettings.KEY_DRAWER_EDITOR, false)
        drawerPinyin = prefs.getBoolean(ModuleSettings.KEY_DRAWER_PINYIN, false)
        drawerSearchPinyinInitial =
            prefs.getBoolean(ModuleSettings.KEY_DRAWER_SEARCH_PINYIN_INITIAL, false)
        disablePrestart = prefs.getBoolean(ModuleSettings.KEY_DISABLE_PRESTART, false)
    }

    fun snapshot(prefs: SharedPreferences): Bundle = Bundle().apply {
        ModuleSettings.DESKTOP_FEATURE_KEYS.forEach { key ->
            putBoolean(key, prefs.getBoolean(key, false))
        }
    }

    fun update(extras: Bundle?) {
        if (extras == null) return
        drawerAll = extras.getBoolean(ModuleSettings.KEY_DRAWER_ALL, drawerAll)
        drawerEditor = extras.getBoolean(ModuleSettings.KEY_DRAWER_EDITOR, drawerEditor)
        drawerPinyin = extras.getBoolean(ModuleSettings.KEY_DRAWER_PINYIN, drawerPinyin)
        drawerSearchPinyinInitial = extras.getBoolean(
            ModuleSettings.KEY_DRAWER_SEARCH_PINYIN_INITIAL,
            drawerSearchPinyinInitial,
        )
        disablePrestart =
            extras.getBoolean(ModuleSettings.KEY_DISABLE_PRESTART, disablePrestart)
    }
}
