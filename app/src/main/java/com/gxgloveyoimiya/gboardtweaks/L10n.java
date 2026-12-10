package com.gxgloveyoimiya.gboardtweaks;

import android.content.Context;
import android.os.LocaleList;
import java.util.Locale;

/**
 * Gboard 进程内无法直接读取模块的字符串资源，按 Gboard 当前 Locale 在四语文本间选择。
 */
final class L10n {
    private L10n() {
    }

    static String pick(Context ctx, String en, String zhHans, String zhHant, String ja) {
        Locale loc = null;
        if (ctx != null && ctx.getResources() != null) {
            LocaleList list = ctx.getResources().getConfiguration().getLocales();
            if (!list.isEmpty()) loc = list.get(0);
        }
        if (loc == null) loc = Locale.getDefault();
        if (loc == null) return en;
        String lang = loc.getLanguage();
        if ("zh".equals(lang)) {
            String script = loc.getScript();
            String country = loc.getCountry();
            if ("Hant".equals(script) || "TW".equals(country) || "HK".equals(country) || "MO".equals(country)) {
                return zhHant;
            }
            return zhHans;
        }
        if ("ja".equals(lang)) return ja;
        return en;
    }
}
