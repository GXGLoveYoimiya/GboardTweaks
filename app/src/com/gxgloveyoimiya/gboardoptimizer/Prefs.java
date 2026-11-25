package com.gxgloveyoimiya.gboardoptimizer;

import de.robv.android.xposed.XSharedPreferences;

/**
 * 模块设置。界面（MainActivity）用 MODE_WORLD_READABLE 写，Gboard 进程里用 XSharedPreferences 读。
 * 读之前检查文件是否变化，变了就重新加载，所以大部分开关改完即时生效（主题、日文半角需要重启 Gboard）。
 */
final class Prefs {
    static final String PKG = "com.gxgloveyoimiya.gboardoptimizer";
    static final String FILE = "settings";

    // 拼音（简体/繁体 26 键）
    static final String CAPS_FILTER = "caps_filter";     // 含大写时候选只留原样，空格/点选/符号/回车原样上屏
    static final String CAPS_DIGITS = "caps_digits";     // 含大写时数字也进入组字
    static final String CAPS_PREVIEW = "caps_preview";   // 含大写时预览去掉音节空格（简体统一颜色，繁体保留强调色）
    static final String TRAD = "trad_pinyin";            // 以上三项也作用于繁体拼音
    // 日文
    static final String JA_HALF = "ja_halfwidth";        // 字母、数字默认半角
    static final String FLICK = "flick_hints";           // 12 键直接显示划向文字
    // 主题
    static final String ACCENT_MODE = "accent_mode";     // off / wallpaper / image / custom
    static final String ACCENT_COLOR = "accent_color";   // 自定义颜色 ARGB
    static final String ACCENT_ENTRY = "accent_entry";   // 在 Gboard 设置里显示"自定义主题强调色"入口
    static final String ACCENT_TONE = "accent_tone";     // 动态取色用哪一档：0 浅 / 1 中 / 2 深

    // 剪贴板
    static final String CLIP = "clip_enhance";           // 剪贴板保留更久、保存更多
    static final String CLIP_HOURS = "clip_hours";       // 未固定条目保留小时数，<=0 永久
    static final String CLIP_MAX = "clip_max";           // 未固定条目最多保存条数
    static final int DEFAULT_CLIP_HOURS = 24 * 7;
    static final int DEFAULT_CLIP_MAX = 50;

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
            return get().getBoolean(key, true);   // 所有功能默认开启
        } catch (Throwable t) {
            return true;
        }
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
