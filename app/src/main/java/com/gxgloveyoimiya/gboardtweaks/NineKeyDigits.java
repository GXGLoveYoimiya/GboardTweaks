package com.gxgloveyoimiya.gboardtweaks;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.List;

/**
 * 中文九键（拼音、笔画）键帽右上角的小数字，改到主文字正下方居中。
 *
 * 键帽上主文字和小数字是两个独立的 TextView（1 键的主体是图标）。只在画的时候平移画布：
 * 主文字上移一点，小数字移到它下面，两者合起来仍在原来的高度居中。空格键矮而宽，0 放到主文字右边，
 * 主文字不动。不改布局，触摸和长按不受影响。
 */
final class NineKeyDigits {
    private static final String TAG = "GboardTweaks";
    private static final String SKV = "com.google.android.libraries.inputmethod.widgets.SoftKeyView";

    private static Class<?> skv;
    private static volatile boolean errorLogged;

    private NineKeyDigits() {
    }

    static void setup(ClassLoader cl) {
        skv = XposedHelpers.findClassIfExists(SKV, cl);
        if (skv == null) {
            Status.fail("nine_digits", "key_view_class_not_found");
            return;
        }
        Class<?> skd = XposedHelpers.findClassIfExists("com.google.android.libraries.inputmethod.metadata.SoftKeyDef", cl);
        Class<?> act = XposedHelpers.findClassIfExists("com.google.android.libraries.inputmethod.metadata.ActionDef", cl);
        FlickHints.names(skd);
        String missing = null;
        if (skd == null || !FlickHints.hasField(skd, FlickHints.DEF_ACTIONS, List.class)) missing = "SoftKeyDef." + FlickHints.DEF_ACTIONS;
        else if (!FlickHints.hasField(skd, FlickHints.DEF_LABELS, List.class)) missing = "SoftKeyDef." + FlickHints.DEF_LABELS;
        else if (act == null || !FlickHints.hasField(act, FlickHints.ACT_TYPE, Enum.class)) missing = "ActionDef." + FlickHints.ACT_TYPE;
        else if (!FlickHints.hasField(act, FlickHints.ACT_DATA, List.class)) missing = "ActionDef." + FlickHints.ACT_DATA;
        if (missing != null) {
            Status.fail("nine_digits", "field_not_found|" + missing);
            return;
        }
        XposedHelpers.findAndHookMethod(ViewGroup.class, "drawChild", Canvas.class, View.class, long.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object child = param.args[1];
                if (!(child instanceof TextView) && !(child instanceof ImageView)) return;
                if (!Prefs.on(Prefs.SIMP_NINE_DIGITS)) return;
                try {
                    // 主文字和小数字是键帽的直接子视图，或包在一两层容器里
                    View p = (View) param.thisObject;
                    for (int i = 0; i < 3 && p != null && !skv.isInstance(p); i++) {
                        ViewParent pp = p.getParent();
                        p = pp instanceof View ? (View) pp : null;
                    }
                    if (p == null || !skv.isInstance(p)) return;
                    float[] d = offset((ViewGroup) p, (View) child);
                    if (d == null) return;
                    Canvas c = (Canvas) param.args[0];
                    int save = c.save();
                    param.setObjectExtra("nine_save", save);
                    c.translate(d[0], d[1]);
                } catch (Throwable t) {
                    logOnce(t);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object save = param.getObjectExtra("nine_save");
                if (save != null) ((Canvas) param.args[0]).restoreToCount((Integer) save);
            }
        });
        XposedBridge.log(TAG + ": 九键数字位置挂钩完成");
        Status.ok("nine_digits", "");
    }

    /** 键帽上的控件：小数字、主文字、主图标 */
    private static final class Parts {
        TextView digit, main;
        ImageView icon;
    }

    /** child 要平移多少；不用动返回 null */
    private static float[] offset(ViewGroup key, View child) {
        Parts k = new Parts();
        collect(key, k);
        if (k.digit == null || (k.main == null && k.icon == null)) return null;
        View body = k.main != null ? k.main : k.icon;
        if (child != k.digit && child != body) return null;
        float ds = k.digit.getTextSize();
        float ms = k.main != null ? k.main.getTextSize() : ds * 2f;
        if (ds >= ms || !nineKey(key)) return null;
        float[] m = k.main != null ? center(k.main, key) : boxCenter(k.icon, key);
        float[] n = center(k.digit, key);
        if (m == null || n == null) return null;
        if (k.main != null && k.digit.getText().toString().trim().equals("0")) {
            if (child == body) return null;
            float w = k.digit.getPaint().measureText("0");
            float right = m[0] + k.main.getPaint().measureText(k.main.getText().toString()) / 2f + ds * 0.5f;
            if (right + w > key.getWidth()) return null; // 键太窄，放不下
            return new float[]{right + w / 2f - n[0], m[1] - n[1]};
        }
        boolean latin = k.main != null && !hasHan(k.main.getText());
        float hm = ms * (latin || k.main == null ? 0.72f : 0.9f);
        float hd = ds * 0.72f;
        // 字母要给 g、j、p、q、y 往下伸的部分留位置，各键用同样的间距，数字才能对齐
        float gap = latin ? ms * 0.2f + hd * 0.35f : hd * 0.6f;
        if (hm + gap + hd > key.getHeight() * 0.85f) return null; // 键太矮，放不下
        if (child == body) return new float[]{0, -(gap + hd) / 2f};
        return new float[]{m[0] - n[0], m[1] + (hm + gap) / 2f - n[1]};
    }

    private static void collect(ViewGroup g, Parts k) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (c instanceof ViewGroup) {
                collect((ViewGroup) c, k);
            } else if (c instanceof TextView) {
                TextView t = (TextView) c;
                String s = t.getText().toString().trim();
                if (s.isEmpty()) continue;
                if (s.length() == 1 && s.charAt(0) >= '0' && s.charAt(0) <= '9') {
                    if (k.digit == null || t.getTextSize() < k.digit.getTextSize()) k.digit = t;
                } else if (k.main == null || t.getTextSize() > k.main.getTextSize()) {
                    k.main = t;
                }
            } else if (c instanceof ImageView && ((ImageView) c).getDrawable() != null) {
                k.icon = (ImageView) c;
            }
        }
    }

    /**
     * 这个键所在的键盘是不是中文九键：有标签为 ABC、点按输入 2 的键，或者角上带数字的空格键。
     * 全键盘不显示数字行时字母键角上也有数字，日文 12 键的英文面板也有 ABC 键，都要排除。
     */
    private static boolean nineKey(ViewGroup key) {
        View root = key;
        for (int i = 0; i < 20; i++) {
            ViewParent pp = root.getParent();
            if (!(pp instanceof View)) break;
            root = (View) pp;
            if (root.getClass().getName().endsWith(".KeyboardViewHolder")) return root instanceof ViewGroup && hasNineKey((ViewGroup) root);
        }
        return false;
    }

    private static boolean hasNineKey(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (skv.isInstance(c)) {
                Object def = XposedHelpers.getObjectField(c, "e");
                if (def != null && isNineKey(def)) return true;
            } else if (c instanceof ViewGroup && hasNineKey((ViewGroup) c)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNineKey(Object def) {
        Object labels = XposedHelpers.getObjectField(def, FlickHints.DEF_LABELS);
        Object actions = XposedHelpers.getObjectField(def, FlickHints.DEF_ACTIONS);
        if (!(labels instanceof List) || !(actions instanceof List)) return false;
        boolean abc = false, two = false, zero = false;
        for (Object l : (List<?>) labels) {
            if (!(l instanceof CharSequence)) continue;
            String s = l.toString().trim();
            if (s.equalsIgnoreCase("ABC")) abc = true;
            else if (s.equals("2")) two = true;
            else if (s.equals("0")) zero = true;
        }
        if (!(abc && two) && !zero) return false;
        for (Object a : (List<?>) actions) {
            Object type = XposedHelpers.getObjectField(a, FlickHints.ACT_TYPE);
            if (!(type instanceof Enum) || !((Enum<?>) type).name().equals("PRESS")) continue;
            String t = FlickHints.text(XposedHelpers.getObjectField(a, FlickHints.ACT_DATA));
            if (t == null) return false;
            return zero ? t.trim().isEmpty() && !t.isEmpty() : t.equals("2");
        }
        return false;
    }

    /** 文字的视觉中心（相对键帽） */
    private static float[] center(TextView t, ViewGroup key) {
        Layout lay = t.getLayout();
        float[] o = origin(t, key);
        if (o == null) return null;
        Paint.FontMetrics fm = t.getPaint().getFontMetrics();
        if (lay == null || lay.getLineCount() == 0) {
            // 主文字是 AutoCenterScaleTextView：自己画字，没有 Layout；按字体的 top/bottom 在控件里居中
            float cy = (t.getPaddingTop() + t.getHeight() - t.getPaddingBottom()) / 2f;
            return new float[]{
                    o[0] + (t.getPaddingLeft() + t.getWidth() - t.getPaddingRight()) / 2f,
                    o[1] + cy - (fm.top + fm.bottom) / 2f + (fm.ascent + fm.descent) / 2f};
        }
        return new float[]{
                o[0] + t.getTotalPaddingLeft() + (lay.getLineLeft(0) + lay.getLineRight(0)) / 2f,
                o[1] + t.getTotalPaddingTop() + lay.getLineBaseline(0) + (fm.ascent + fm.descent) / 2f};
    }

    private static float[] boxCenter(View v, ViewGroup key) {
        float[] o = origin(v, key);
        return o == null ? null : new float[]{o[0] + v.getWidth() / 2f, o[1] + v.getHeight() / 2f};
    }

    private static float[] origin(View v, ViewGroup key) {
        float x = 0, y = 0;
        while (v != null && v != key) {
            x += v.getLeft() + v.getTranslationX();
            y += v.getTop() + v.getTranslationY();
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        return v == key ? new float[]{x, y} : null;
    }

    private static boolean hasHan(CharSequence s) {
        return s.codePoints().anyMatch(Character::isIdeographic);
    }

    private static void logOnce(Throwable t) {
        if (errorLogged) return;
        errorLogged = true;
        XposedBridge.log(t);
    }
}
