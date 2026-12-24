package com.gxgloveyoimiya.gboardtweaks;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.List;
import java.util.WeakHashMap;

/**
 * Gboard 12 键（翻转输入）：在键帽上直接用小字显示上/下/左/右划会输入什么，不用长按才看到。
 *
 * 做法：SoftKeyView（键帽视图）绘制完子视图后（ViewGroup.dispatchDraw 之后），
 * 读取它的 SoftKeyDef（按键定义）里 SLIDE_UP/DOWN/LEFT/RIGHT 四个动作对应的文字，画在键帽四边。
 * 只处理至少有 2 个划向的键（12 键这类翻转键盘），QWERTY 上"下滑出符号"那种只有 1 个划向的键不受影响。
 *
 * 用到的字段（Gboard 18.6.x / 18.8.x）：SoftKeyView.e = SoftKeyDef；SoftKeyDef.h/f = 动作列表、i/g = 文字列表；
 * ActionDef.e/c = 手势类型枚举（PRESS/SLIDE_UP/...，枚举名未混淆）；ActionDef.f/d = 按键数据列表、p/n = 弹出标签；按键数据.e = 文字。
 */
final class FlickHints {
    private static final String TAG = "GboardTweaks";
    private static final String SKV = "com.google.android.libraries.inputmethod.widgets.SoftKeyView";

    /** 解析结果：四个方向 [上, 下, 左, 右]；center 非空表示要整键重画（中间画点击字，Gboard 自己的标签不画） */
    private static final class Info {
        final String[] hints;
        final String center;

        Info(String[] hints, String center) {
            this.hints = hints;
            this.center = center;
        }
    }

    /** 每个按键定义只解析一次 */
    private static final WeakHashMap<Object, Info> CACHE = new WeakHashMap<>();
    private static final Info NONE = new Info(new String[0], null);
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint MAIN_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static volatile boolean drawErrorLogged;

    private FlickHints() {
    }

    /** SoftKeyDef / ActionDef 的字段名（随 Gboard 版本变化），盲打模式也用 */
    static String DEF_ACTIONS, DEF_LABELS, ACT_TYPE, ACT_DATA, ACT_POPUP;

    /** 18.8 起 SoftKeyDef 构造参数从 10 个变为 20 个，字段整体改名（与 KeySwap 相同的判断） */
    static synchronized void names(Class<?> skd) {
        if (DEF_ACTIONS != null) return;
        boolean isNew = false;
        if (skd != null) {
            for (java.lang.reflect.Constructor<?> c : skd.getDeclaredConstructors()) {
                if (c.getParameterTypes().length == 20) isNew = true;
            }
        }
        DEF_LABELS = isNew ? "g" : "i";
        ACT_TYPE = isNew ? "c" : "e";
        ACT_DATA = isNew ? "d" : "f";
        ACT_POPUP = isNew ? "n" : "p";
        DEF_ACTIONS = isNew ? "f" : "h";
    }

    /** 字段存在，且类型是 type 或其子类 */
    static boolean hasField(Class<?> cls, String name, Class<?> type) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                return type.isAssignableFrom(c.getDeclaredField(name).getType());
            } catch (NoSuchFieldException ignored) {
            }
        }
        return false;
    }

    private static boolean hasField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                c.getDeclaredField(name);
                return true;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return false;
    }

    static void setup(ClassLoader cl) {
        final Class<?> skv = XposedHelpers.findClassIfExists(SKV, cl);
        if (skv == null) {
            XposedBridge.log(TAG + ": 12 键划向提示：SoftKeyView 未找到");
            Status.fail("ja_flick", "key_view_class_not_found");
            return;
        }
        Class<?> skd = XposedHelpers.findClassIfExists("com.google.android.libraries.inputmethod.metadata.SoftKeyDef", cl);
        Class<?> act = XposedHelpers.findClassIfExists("com.google.android.libraries.inputmethod.metadata.ActionDef", cl);
        names(skd);
        String missing = null;
        if (!hasField(skv, "e")) missing = "SoftKeyView.e";
        else if (skd == null || !hasField(skd, DEF_ACTIONS, List.class)) missing = "SoftKeyDef." + DEF_ACTIONS;
        else if (!hasField(skd, DEF_LABELS, List.class)) missing = "SoftKeyDef." + DEF_LABELS;
        else if (act == null || !hasField(act, ACT_TYPE, Enum.class)) missing = "ActionDef." + ACT_TYPE;
        else if (!hasField(act, ACT_DATA, List.class)) missing = "ActionDef." + ACT_DATA;
        else if (!hasField(act, ACT_POPUP, List.class)) missing = "ActionDef." + ACT_POPUP;
        if (missing != null) {
            XposedBridge.log(TAG + ": 12 键划向提示：字段未找到 " + missing);
            Status.fail("ja_flick", "field_not_found|" + missing);
            return;
        }
        PAINT.setTextAlign(Paint.Align.CENTER);
        MAIN_PAINT.setTextAlign(Paint.Align.CENTER);
        XposedHelpers.findAndHookMethod(ViewGroup.class, "dispatchDraw", Canvas.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                // 整键重画的键（英文 12 键的 ABC 等）：自己画中间字和四周，跳过 Gboard 自己的标签
                if (!skv.isInstance(param.thisObject) || !Prefs.on(Prefs.JA_FLICK_ALPHA)) return;
                try {
                    if (BlindMode.blank((ViewGroup) param.thisObject)) return; // 盲打：键帽留空，不画提示
                    Info info = info((ViewGroup) param.thisObject);
                    if (info != null && info.center != null) {
                        draw((ViewGroup) param.thisObject, (Canvas) param.args[0], info);
                        param.setResult(null);
                    }
                } catch (Throwable t) {
                    // 单个键出错不影响键盘
                    if (!drawErrorLogged) {
                        drawErrorLogged = true;
                        XposedBridge.log(t);
                    }
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                // 普通的键（假名键等）：Gboard 画完主字后，在四周补画小字
                if (!skv.isInstance(param.thisObject) || !Prefs.on(Prefs.JA_FLICK_KANA)) return;
                try {
                    if (BlindMode.blank((ViewGroup) param.thisObject)) return;
                    Info info = info((ViewGroup) param.thisObject);
                    if (info != null && info.center == null && info.hints.length > 0) {
                        draw((ViewGroup) param.thisObject, (Canvas) param.args[0], info);
                    }
                } catch (Throwable t) {
                    // 单个键出错不影响键盘
                    if (!drawErrorLogged) {
                        drawErrorLogged = true;
                        XposedBridge.log(t);
                    }
                }
            }
        });
        XposedBridge.log(TAG + ": 12 键划向提示挂钩完成");
        Status.ok("ja_flick", "");
    }

    private static Info info(ViewGroup key) {
        Object def = XposedHelpers.getObjectField(key, "e");
        if (def == null) return null;
        synchronized (CACHE) {
            Info i = CACHE.get(def);
            if (i == null) {
                i = parse(def);
                CACHE.put(def, i);
            }
            return i;
        }
    }

    private static void draw(ViewGroup key, Canvas c, Info info) throws Throwable {
        String[] hints = info.hints;
        int w = key.getWidth(), h = key.getHeight();
        if (w <= 0 || h <= 0) return;
        TextView label = mainLabel(key);
        int color = label != null ? label.getCurrentTextColor() : 0xFFFFFFFF;
        boolean redraw = info.center != null;
        float mainSize = redraw ? h * 0.36f : (label != null ? label.getTextSize() : h * 0.4f);
        float size = Math.max(Math.min(mainSize * 0.5f, h * 0.22f), h * 0.14f);
        PAINT.setTextSize(size);
        PAINT.setColor((color & 0x00FFFFFF) | 0x99000000); // 主文字颜色，约 60% 不透明

        // 以中间大字的实际视觉中心为圆心，四个小字与它等距（中心到中心距离 d 相同）
        float cx = w / 2f, cy = h / 2f;
        if (redraw) {
            MAIN_PAINT.setTextSize(mainSize);
            MAIN_PAINT.setColor(color | 0xFF000000);
            MAIN_PAINT.setTypeface(label != null ? label.getTypeface() : null);
            Paint.FontMetrics mfm = MAIN_PAINT.getFontMetrics();
            c.drawText(info.center, cx, cy - (mfm.ascent + mfm.descent) / 2f, MAIN_PAINT);
        } else if (label != null && label.getLayout() != null && label.getLayout().getLineCount() > 0) {
            float ox = 0, oy = 0;
            View v = label;
            while (v != null && v != key) {
                ox += v.getLeft() + v.getTranslationX();
                oy += v.getTop() + v.getTranslationY();
                v = v.getParent() instanceof View ? (View) v.getParent() : null;
            }
            if (v == key) {
                android.text.Layout lay = label.getLayout();
                Paint.FontMetrics lfm = label.getPaint().getFontMetrics();
                cx = ox + label.getTotalPaddingLeft() + (lay.getLineLeft(0) + lay.getLineRight(0)) / 2f;
                cy = oy + label.getTotalPaddingTop() + lay.getLineBaseline(0) + (lfm.ascent + lfm.descent) / 2f;
            }
        }
        float mainHalf = mainSize * 0.5f, hintHalf = size * 0.5f;
        float margin = Math.min(w, h) * 0.05f;
        float d = mainHalf + size * 0.45f + hintHalf;                 // 理想距离：两字之间留约半个小字的空隙
        d = Math.min(d, cy - margin - hintHalf);                      // 不超出键帽上边
        d = Math.min(d, h - cy - margin - hintHalf);                  // 下边
        d = Math.min(d, cx - margin - hintHalf);                      // 左边
        d = Math.min(d, w - cx - margin - hintHalf);                  // 右边
        Paint.FontMetrics fm = PAINT.getFontMetrics();
        float base = -(fm.ascent + fm.descent) / 2f;                  // 文字视觉中心 -> 基线偏移

        if (hints[0] != null) c.drawText(hints[0], cx, cy - d + base, PAINT); // 上
        if (hints[1] != null) c.drawText(hints[1], cx, cy + d + base, PAINT); // 下
        if (hints[2] != null) c.drawText(hints[2], cx - d, cy + base, PAINT); // 左
        if (hints[3] != null) c.drawText(hints[3], cx + d, cy + base, PAINT); // 右
    }

    private static Info parse(Object def) {
        try {
            Object actions = XposedHelpers.getObjectField(def, DEF_ACTIONS);
            if (!(actions instanceof List)) return NONE;
            String[] r = new String[4];
            String tap = null;
            boolean group = false;
            int n = 0;
            for (Object a : (List<?>) actions) {
                Object type = XposedHelpers.getObjectField(a, ACT_TYPE);
                if (!(type instanceof Enum)) continue;
                String name = ((Enum<?>) type).name();
                // 优先用弹出标签（长按弹窗里显示的字），没有再用按键数据
                String t = label(XposedHelpers.getObjectField(a, ACT_POPUP));
                if (t == null) t = text(XposedHelpers.getObjectField(a, ACT_DATA));
                if (name.equals("PRESS")) {
                    // 点击动作的弹出标签是整组（如 "あ い う え お"），取第一个
                    if (t != null) {
                        String[] parts = t.trim().split("\\s+");
                        if (parts.length > 0 && !parts[0].isEmpty()) tap = parts[0];
                        group = parts.length > 1;
                    }
                    continue;
                }
                int idx;
                switch (name) {
                    case "SLIDE_UP": idx = 0; break;
                    case "SLIDE_DOWN": idx = 1; break;
                    case "SLIDE_LEFT": idx = 2; break;
                    case "SLIDE_RIGHT": idx = 3; break;
                    default: continue;
                }
                if (t != null && !t.isEmpty() && t.length() <= 3) {
                    r[idx] = t;
                    n++;
                }
            }
            // 点击标签是一组字的才是日文 12 键；中文九键、印地语等键盘也有划动动作，但标签只有一个（"ABC"），不画提示
            if (n < 2 || !group) return NONE;
            // Gboard 显示的标签（SoftKeyDef 文字列表）不是点击字时（英文 12 键：显示 ABC 和小号 2，点击是 A），整键重画
            String center = null;
            Object labels = XposedHelpers.getObjectField(def, DEF_LABELS);
            // Godan 键盘的字母键：没有文字标签，键帽是图片，图片里已经画了划向小字，再画会重影
            if (label(labels) == null && tap != null && tap.length() == 1 && tap.charAt(0) >= 'A' && tap.charAt(0) <= 'Z') return NONE;
            if (tap != null && tap.codePointCount(0, tap.length()) <= 3 && labels instanceof List && ((List<?>) labels).size() == 1) {
                Object l0 = ((List<?>) labels).get(0);
                if (l0 instanceof CharSequence && !tap.equals(l0.toString().trim())) center = tap;
            }
            return new Info(r, center);
        } catch (Throwable t) {
            return NONE;
        }
    }

    /** 弹出标签列表 -> 第一个非空标签 */
    static String label(Object labels) {
        if (!(labels instanceof List)) return null;
        for (Object o : (List<?>) labels) {
            if (o instanceof CharSequence && ((CharSequence) o).length() > 0) return o.toString();
        }
        return null;
    }

    /** 动作的按键数据列表 -> 第一个按键的文字 */
    static String text(Object keyDataList) {
        if (!(keyDataList instanceof List) || ((List<?>) keyDataList).isEmpty()) return null;
        Object kd = ((List<?>) keyDataList).get(0);
        try {
            Object v = XposedHelpers.getObjectField(kd, "e");
            return v instanceof CharSequence ? v.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 键帽上字号最大的可见文字就是主字（键帽上可能还有 Gboard 自己的小号副标签，不能取第一个） */
    private static TextView mainLabel(View v) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            return t != null && t.length() > 0 ? (TextView) v : null;
        }
        TextView best = null;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView t = mainLabel(g.getChildAt(i));
                if (t != null && (best == null || t.getTextSize() > best.getTextSize())) best = t;
            }
        }
        return best;
    }
}
