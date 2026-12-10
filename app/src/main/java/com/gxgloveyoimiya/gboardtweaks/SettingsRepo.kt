package com.gxgloveyoimiya.gboardtweaks

import android.content.Context
import android.content.SharedPreferences

/**
 * 模块设置仓库：以 MODE_WORLD_READABLE 读写 SharedPreferences("settings")，
 * 并在启动时把旧设置结构迁移到 schema 2（所有布尔开关新默认值均为 false）。
 */
class SettingsRepo private constructor(
    private val context: Context,
    private val sp: SharedPreferences,
    val shared: Boolean,
) {
    private val uiCache: SharedPreferences by lazy {
        context.getSharedPreferences("ui_cache", Context.MODE_PRIVATE)
    }

    init {
        migrateIfNeeded()
    }

    private fun migrateIfNeeded() {
        val all = sp.all
        if (all.containsKey("schema")) return
        val editor = sp.edit()
        if (all.isNotEmpty()) {
            val oldFilter = (all["caps_filter"] as? Boolean) ?: true
            val oldDigits = (all["caps_digits"] as? Boolean) ?: true
            val oldPreview = (all["caps_preview"] as? Boolean) ?: true
            val oldTrad = (all["trad_pinyin"] as? Boolean) ?: true
            val oldFlick = (all["flick_hints"] as? Boolean) ?: true
            val oldJaHalf = (all["ja_halfwidth"] as? Boolean) ?: true
            val oldClip = (all["clip_enhance"] as? Boolean) ?: true
            val oldAccentEntry = (all["accent_entry"] as? Boolean) ?: true

            editor.putBoolean(Prefs.SIMP_CAPS_FILTER, oldFilter)
            editor.putBoolean(Prefs.SIMP_CAPS_COMMIT, oldFilter)
            editor.putBoolean(Prefs.SIMP_CAPS_DIGITS, oldDigits)
            editor.putBoolean(Prefs.SIMP_CAPS_PREVIEW, oldPreview)

            if (oldTrad) {
                editor.putBoolean(Prefs.TRAD_CAPS_FILTER, oldFilter)
                editor.putBoolean(Prefs.TRAD_CAPS_COMMIT, oldFilter)
                editor.putBoolean(Prefs.TRAD_CAPS_DIGITS, oldDigits)
                editor.putBoolean(Prefs.TRAD_CAPS_PREVIEW, oldPreview)
            }

            editor.putBoolean(Prefs.JA_FLICK_KANA, oldFlick)
            editor.putBoolean(Prefs.JA_FLICK_ALPHA, oldFlick)
            editor.putBoolean(Prefs.JA_HALF, oldJaHalf)
            editor.putBoolean(Prefs.CLIP, oldClip)
            editor.putBoolean(Prefs.ACCENT_ENTRY, oldAccentEntry)

            editor.remove("caps_filter")
            editor.remove("caps_digits")
            editor.remove("caps_preview")
            editor.remove("trad_pinyin")
            editor.remove("flick_hints")
        }
        editor.putInt("schema", 2)
        editor.commit()
    }

    fun getBool(key: String, default: Boolean = false): Boolean = try {
        sp.getBoolean(key, default)
    } catch (_: ClassCastException) {
        default
    }

    fun setBool(key: String, value: Boolean) {
        sp.edit().putBoolean(key, value).apply()
    }

    fun getInt(key: String, default: Int): Int = try {
        sp.getInt(key, default)
    } catch (_: ClassCastException) {
        default
    }

    fun setInt(key: String, value: Int) {
        sp.edit().putInt(key, value).apply()
    }

    fun getString(key: String, default: String): String = try {
        sp.getString(key, default) ?: default
    } catch (_: ClassCastException) {
        default
    }

    fun saveAccent(mode: String, color: Int, tone: Int) {
        sp.edit()
            .putString(Prefs.ACCENT_MODE, mode)
            .putInt(Prefs.ACCENT_COLOR, color)
            .putInt(Prefs.ACCENT_TONE, tone)
            .commit()
    }

    fun cacheImageBaseColor(color: Int) {
        uiCache.edit().putInt("image_base_color", color).apply()
    }

    fun cachedImageBaseColor(): Int? {
        return if (uiCache.contains("image_base_color")) uiCache.getInt("image_base_color", 0) else null
    }

    fun describeAccent(ctx: Context = context): String {
        val t = getInt(Prefs.ACCENT_TONE, 0).coerceIn(0, 2)
        val toneRes = when (t) {
            0 -> R.string.accent_tone_light
            1 -> R.string.accent_tone_mid
            else -> R.string.accent_tone_dark
        }
        return when (getString(Prefs.ACCENT_MODE, Prefs.MODE_OFF)) {
            Prefs.MODE_WALLPAPER -> ctx.getString(R.string.accent_summary_wallpaper, ctx.getString(toneRes))
            Prefs.MODE_IMAGE -> ctx.getString(R.string.accent_summary_image, ctx.getString(toneRes))
            Prefs.MODE_CUSTOM -> ctx.getString(
                R.string.accent_summary_custom,
                String.format("%06X", getInt(Prefs.ACCENT_COLOR, Prefs.DEFAULT_COLOR) and 0xFFFFFF),
            )
            else -> ctx.getString(R.string.accent_mode_off)
        }
    }

    fun currentAccentDisplayColor(activityContext: Context): Int? {
        val t = getInt(Prefs.ACCENT_TONE, 0).coerceIn(0, 2)
        return when (getString(Prefs.ACCENT_MODE, Prefs.MODE_OFF)) {
            Prefs.MODE_CUSTOM -> getInt(Prefs.ACCENT_COLOR, Prefs.DEFAULT_COLOR) or 0xFF000000.toInt()
            Prefs.MODE_WALLPAPER -> ThemeAccent.systemTones(activityContext)?.getOrNull(t)
            Prefs.MODE_IMAGE -> {
                val base = cachedImageBaseColor()
                val tones = if (base != null) ThemeAccent.tonesFromBase(base) else ThemeAccent.systemTones(activityContext)
                tones?.getOrNull(t)
            }
            else -> null
        }
    }

    companion object {
        @Suppress("DEPRECATION")
        fun open(context: Context): SettingsRepo {
            val (sp, shared) = try {
                context.getSharedPreferences(Prefs.FILE, Context.MODE_WORLD_READABLE) to true
            } catch (_: SecurityException) {
                context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE) to false
            }
            return SettingsRepo(context.applicationContext, sp, shared)
        }
    }
}
