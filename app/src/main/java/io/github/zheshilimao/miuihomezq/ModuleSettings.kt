package io.github.zheshilimao.miuihomezq

import android.content.SharedPreferences

object ModuleSettings {
    const val HOST_PACKAGE = "com.miui.home"
    const val PREFS_NAME = "dualbadge_settings"

    /** 小米双开（XSpace）使用的用户 id。 */
    const val DUAL_USER_ID = 999

    const val KEY_ENABLED = "enabled"
    const val KEY_MODE = "badge_mode"
    const val KEY_DUAL_ONLY = "dual_only"

    const val MODE_HIDDEN = "hidden"
    const val MODE_GLASS = "glass"
    const val MODE_FROST = "frost"
    const val MODE_DIM = "dim"
    const val MODE_ORIGINAL = "original"

    /** 旧版本模式，仅用于迁移到 [MODE_GLASS]。 */
    const val MODE_LEGACY_DOT = "dot"
    const val MODE_LEGACY_ACCENT = "accent"
    const val MODE_LEGACY_BADGE = "badge"
    const val MODE_LEGACY_OUTLINE = "outline"
    const val MODE_LEGACY_GLOW = "glow"
    const val MODE_LEGACY_ARC = "arc"

    const val ACTION_APPLY = "io.github.zheshilimao.miuihomezq.APPLY"
    const val EXTRA_ENABLED = "enabled"
    const val EXTRA_MODE = "mode"
    const val EXTRA_DUAL_ONLY = "dual_only"
    const val EXTRA_FEATURES = "features"

    // 桌面增强开关，键名与 HyperCeiler 保持一致，便于对照移植来源。
    const val KEY_DRAWER_ALL = "home_drawer_all"
    const val KEY_DRAWER_EDITOR = "home_drawer_editor"
    const val KEY_DRAWER_PINYIN = "home_drawer_pinyin"
    const val KEY_DRAWER_SEARCH_PINYIN_INITIAL = "home_drawer_search_pinyin_initial"
    const val KEY_DISABLE_PRESTART = "home_other_disable_prestart"

    val DESKTOP_FEATURE_KEYS = listOf(
        KEY_DRAWER_ALL,
        KEY_DRAWER_EDITOR,
        KEY_DRAWER_PINYIN,
        KEY_DRAWER_SEARCH_PINYIN_INITIAL,
        KEY_DISABLE_PRESTART,
    )

    val EFFECT_MODES = listOf(MODE_HIDDEN, MODE_GLASS, MODE_FROST, MODE_DIM)

    fun isEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_ENABLED, true)

    fun getMode(prefs: SharedPreferences): String {
        val mode = prefs.getString(KEY_MODE, MODE_GLASS) ?: MODE_GLASS
        return when (mode) {
            in EFFECT_MODES -> mode
            MODE_LEGACY_DOT,
            MODE_LEGACY_ACCENT,
            MODE_LEGACY_BADGE,
            MODE_LEGACY_OUTLINE,
            MODE_LEGACY_GLOW,
            MODE_LEGACY_ARC,
            -> MODE_GLASS
            else -> MODE_GLASS
        }
    }

    fun isDualOnly(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DUAL_ONLY, true)
}
