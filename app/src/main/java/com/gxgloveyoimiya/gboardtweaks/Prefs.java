package com.gxgloveyoimiya.gboardtweaks;

import de.robv.android.xposed.XSharedPreferences;

/**
 * 模块设置。界面（SettingsRepo）用 MODE_WORLD_READABLE 写，Gboard 进程里用 XSharedPreferences 读。
 * 读之前检查文件是否变化，变了就重新加载，所以大部分开关改完即时生效（主题、日文半角需要重启 Gboard）。
 */
final class Prefs {
    static final String PKG = "com.gxgloveyoimiya.gboardtweaks";
    static final String FILE = "settings";

    // 简体中文 · 拼音 26 键
    static final String SIMP_CAPS_FILTER = "simp_caps_filter";
    static final String SIMP_CAPS_COMMIT = "simp_caps_commit";
    static final String SIMP_CAPS_DIGITS = "simp_caps_digits";
    static final String SIMP_CAPS_PREVIEW = "simp_caps_preview";

    // 繁体中文 · 拼音
    static final String TRAD_CAPS_FILTER = "trad_caps_filter";
    static final String TRAD_CAPS_COMMIT = "trad_caps_commit";
    static final String TRAD_CAPS_DIGITS = "trad_caps_digits";
    static final String TRAD_CAPS_PREVIEW = "trad_caps_preview";

    // 日文
    static final String JA_HALF = "ja_halfwidth";
    static final String JA_FLICK_KANA = "ja_flick_kana";
    static final String JA_FLICK_ALPHA = "ja_flick_alpha";

    // 简繁拼音 · 时间、标点、算式
    static final String SIMP_TIME = "simp_time";
    static final String TRAD_TIME = "trad_time";
    static final String SIMP_HALFPUNCT = "simp_halfpunct";
    static final String TRAD_HALFPUNCT = "trad_halfpunct";
    static final String SIMP_CALC = "simp_calc";
    static final String TRAD_CALC = "trad_calc";

    // 剪贴板
    static final String CLIP = "clip_enhance";
    static final String CLIP_HOURS = "clip_hours";
    static final String CLIP_MAX = "clip_max";
    static final String CLIP_PASTE_TOP = "clip_paste_top";
    static final int DEFAULT_CLIP_HOURS = 24 * 7;
    static final int DEFAULT_CLIP_MAX = 50;

    // 主题
    static final String ACCENT_MODE = "accent_mode";
    static final String ACCENT_COLOR = "accent_color";
    static final String ACCENT_TONE = "accent_tone";
    static final String ACCENT_ENTRY = "accent_entry";

    static final String MODE_OFF = "off";
    static final String MODE_WALLPAPER = "wallpaper";
    static final String MODE_IMAGE = "image";
    static final String MODE_CUSTOM = "custom";
    static final int DEFAULT_COLOR = 0xFF5E97F6;

    private static XSharedPreferences xsp;
    private static long lastCheck;

    private Prefs() {
    }

    private static synchronized XSharedPreferences get() {
        if (xsp == null) xsp = new XSharedPreferences(PKG, FILE);
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastCheck > 500) {          // 最多半秒检查一次文件变化
            lastCheck = now;
            if (xsp.hasFileChanged()) xsp.reload();
        }
        return xsp;
    }

    static boolean on(String key) {
        try {
            return get().getBoolean(key, false);
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean pinyin(Object processor, String feature) {
        if (processor == null) return false;
        if (Hook.qwerty != null && Hook.qwerty.isInstance(processor)) return on("simp_" + feature);
        if (Hook.trad != null && Hook.trad.isInstance(processor)) return on("trad_" + feature);
        return false;
    }

    static String str(String key, String def) {
        try {
            return get().getString(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    static int integer(String key, int def) {
        try {
            return get().getInt(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    static int tone() {
        try {
            return get().getInt(ACCENT_TONE, 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    static int color() {
        try {
            return get().getInt(ACCENT_COLOR, DEFAULT_COLOR);
        } catch (Throwable t) {
            return DEFAULT_COLOR;
        }
    }
}
