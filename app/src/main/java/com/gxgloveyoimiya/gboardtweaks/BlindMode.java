package com.gxgloveyoimiya.gboardtweaks;

import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 盲打模式：键盘主体上的按键不画文字和图标，按键底色照常。
 *
 * 按键分四类，各有开关：字母（含假名、注音、仓颉字根）、数字、符号、其他（空格、回车、删除、切换键等）。
 * 数字和符号只在有字母键的主键盘上留空，数字页、符号页照常显示，否则分不清当前在哪一页。
 *
 * 做法：键帽（SoftKeyView）上的文字是 TextView、图标是 ImageView。挂 ViewGroup.drawChild，
 * 画这两种子视图时若所在按键要留空就跳过。按键属于哪块键盘，看外层 KeyboardViewHolder 记录的
 * 区域（HEADER / BODY，枚举名未混淆）和键盘类型（"prime" / "digit" / "symbol" / "handwriting" …）。
 * 顶栏、表情、剪贴板、长按弹窗不在 BODY 的这几类键盘里，不受影响；手写键盘也排除。
 */
final class BlindMode {
    private static final String TAG = "GboardTweaks";
    private static final String SKV = "com.google.android.libraries.inputmethod.widgets.SoftKeyView";
    private static final String KVH = "com.google.android.libraries.inputmethod.keyboard.impl.KeyboardViewHolder";

    /** 按键类别，值为对应开关的键名 */
    private static final String[] KINDS = {Prefs.BLIND_LETTERS, Prefs.BLIND_DIGITS, Prefs.BLIND_SYMBOLS, Prefs.BLIND_OTHERS};

    private static Class<?> skv, kvh;
    private static Field regionF, typeF, typeNameF;
    private static volatile boolean ready;

    /** 按键定义 -> 类别（KINDS 之一） */
    private static final WeakHashMap<Object, String> KIND = new WeakHashMap<>();
    /** 键盘视图 -> [是否手写键盘, 检查时间]；手写面板可能晚于按键加进来，隔一秒重查 */
    private static final WeakHashMap<View, long[]> HANDWRITING = new WeakHashMap<>();
    private static volatile boolean errorLogged;

    private BlindMode() {
    }

    static void setup(ClassLoader cl) {
        skv = XposedHelpers.findClassIfExists(SKV, cl);
        kvh = XposedHelpers.findClassIfExists(KVH, cl);
        if (skv == null || kvh == null) {
            XposedBridge.log(TAG + ": 盲打模式：键盘视图类未找到");
            Status.fail("blind", "key_view_class_not_found");
            return;
        }
        Class<?> skd = XposedHelpers.findClassIfExists("com.google.android.libraries.inputmethod.metadata.SoftKeyDef", cl);
        Class<?> act = XposedHelpers.findClassIfExists("com.google.android.libraries.inputmethod.metadata.ActionDef", cl);
        FlickHints.names(skd);
        String missing = null;
        if (skd == null || !FlickHints.hasField(skd, FlickHints.DEF_ACTIONS, List.class)) missing = "SoftKeyDef." + FlickHints.DEF_ACTIONS;
        else if (act == null || !FlickHints.hasField(act, FlickHints.ACT_TYPE, Enum.class)) missing = "ActionDef." + FlickHints.ACT_TYPE;
        else if (!FlickHints.hasField(act, FlickHints.ACT_DATA, List.class)) missing = "ActionDef." + FlickHints.ACT_DATA;
        else if (!FlickHints.hasField(act, FlickHints.ACT_POPUP, List.class)) missing = "ActionDef." + FlickHints.ACT_POPUP;
        else if (!FlickHints.hasField(skd, FlickHints.DEF_LABELS, List.class)) missing = "SoftKeyDef." + FlickHints.DEF_LABELS;
        if (missing == null) findHolderFields();
        if (missing == null && regionF == null) missing = "KeyboardViewHolder.region";
        if (missing == null && typeF == null) missing = "KeyboardViewHolder.type";
        if (missing != null) {
            XposedBridge.log(TAG + ": 盲打模式：字段未找到 " + missing);
            Status.fail("blind", "field_not_found|" + missing);
            return;
        }
        XposedHelpers.findAndHookMethod(ViewGroup.class, "drawChild", Canvas.class, View.class, long.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object child = param.args[1];
                if (!(child instanceof TextView) && !(child instanceof ImageView)) return;
                if (!anyOn()) return;
                // 文字和图标是键帽的直接子视图，或包在一两层容器里
                View p = (View) param.thisObject;
                for (int i = 0; i < 3 && p != null && !skv.isInstance(p); i++) {
                    ViewParent pp = p.getParent();
                    p = pp instanceof View ? (View) pp : null;
                }
                if (p == null || !skv.isInstance(p)) return;
                if (blank((ViewGroup) p)) param.setResult(false);
            }
        });
        ready = true;
        XposedBridge.log(TAG + ": 盲打模式挂钩完成");
        Status.ok("blind", "");
    }

    /** KeyboardViewHolder 里找两个字段：区域枚举（含 HEADER、BODY）和键盘类型（有个字符串字段，取值如 "prime"） */
    private static void findHolderFields() {
        for (Field f : kvh.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            Class<?> t = f.getType();
            if (t.isEnum()) {
                boolean header = false, body = false;
                for (Object c : t.getEnumConstants()) {
                    String n = ((Enum<?>) c).name();
                    if (n.equals("HEADER")) header = true;
                    if (n.equals("BODY")) body = true;
                }
                if (header && body && regionF == null) {
                    f.setAccessible(true);
                    regionF = f;
                }
            } else if (typeF == null) {
                Field name = keyboardTypeName(t);
                if (name != null) {
                    f.setAccessible(true);
                    typeF = f;
                    typeNameF = name;
                }
            }
        }
    }

    /** t 是键盘类型类时，返回存类型名的字段：t 的某个静态常量里，有个字符串字段等于 "prime" */
    private static Field keyboardTypeName(Class<?> t) {
        if (t.isPrimitive() || t.isArray() || t.isInterface()) return null;
        String cn = t.getName();
        if (cn.startsWith("java.") || cn.startsWith("android.")) return null;
        try {
            for (Field s : t.getDeclaredFields()) {
                if (!Modifier.isStatic(s.getModifiers()) || s.getType() != t) continue;
                s.setAccessible(true);
                Object v = s.get(null);
                if (v == null) continue;
                for (Field n : t.getDeclaredFields()) {
                    if (Modifier.isStatic(n.getModifiers()) || n.getType() != String.class) continue;
                    n.setAccessible(true);
                    if ("prime".equals(n.get(v))) return n;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean anyOn() {
        for (String k : KINDS) if (Prefs.on(k)) return true;
        return false;
    }

    /** 这个按键当前要不要留空（读当前设置） */
    static boolean blank(ViewGroup key) {
        if (!ready || !anyOn()) return false;
        try {
            View holder = key;
            for (int i = 0; i < 20 && holder != null && !kvh.isInstance(holder); i++) {
                ViewParent pp = holder.getParent();
                holder = pp instanceof View ? (View) pp : null;
            }
            if (holder == null || !kvh.isInstance(holder)) return false;
            String type = bodyType(holder);
            if (type == null) return false;
            boolean main = isMain(type);
            if (!main && !type.equals("digit") && !type.equals("symbol") && !type.equals("tri_state_digit")) return false;
            if (handwriting((ViewGroup) holder)) return false;
            Object def = XposedHelpers.getObjectField(key, "e");
            if (def == null) return false;
            String kind = kind(def);
            if (!Prefs.on(kind)) return false;
            if (kind.equals(Prefs.BLIND_LETTERS) || kind.equals(Prefs.BLIND_OTHERS)) return true;
            // 数字输入框专用的键盘也是 "prime"，但没有字母键，不算主键盘
            return main && hasLetterKey((ViewGroup) holder);
        } catch (Throwable t) {
            if (!errorLogged) {
                errorLogged = true;
                XposedBridge.log(t);
            }
            return false;
        }
    }

    static boolean ready() {
        return ready;
    }

    /** 键盘主体（BODY）当前的类型，不是主体返回 null */
    static String bodyType(View holder) {
        try {
            Object region = regionF.get(holder);
            if (!(region instanceof Enum) || !((Enum<?>) region).name().equals("BODY")) return null;
            Object type = typeF.get(holder);
            Object tn = type != null ? typeNameF.get(type) : null;
            return tn instanceof String ? (String) tn : null;
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** 日文输入法的英文键盘是单独的类型：alphabet、alphabet_qwerty、alphabet_12keys……，数字键盘是 tri_state_digit */
    static boolean isMain(String type) {
        return type.equals("prime") || type.startsWith("alphabet");
    }

    /**
     * 按键属于哪一类。先看弹出标签的第一个字：日文 12 键的按键数据是内部代号（"1"、"#"），
     * 真正的假名只在标签里（"あ い う え お"）。没有标签再看按键数据。
     */
    private static String kind(Object def) {
        synchronized (KIND) {
            String k = KIND.get(def);
            if (k == null) {
                k = parse(def);
                KIND.put(def, k);
            }
            return k;
        }
    }

    private static String parse(Object def) {
        Object actions = XposedHelpers.getObjectField(def, FlickHints.DEF_ACTIONS);
        if (!(actions instanceof List)) return Prefs.BLIND_OTHERS;
        for (Object a : (List<?>) actions) {
            Object type = XposedHelpers.getObjectField(a, FlickHints.ACT_TYPE);
            if (!(type instanceof Enum) || !((Enum<?>) type).name().equals("PRESS")) continue;
            Object data = XposedHelpers.getObjectField(a, FlickHints.ACT_DATA);
            if (!(data instanceof List) || ((List<?>) data).isEmpty()) return Prefs.BLIND_OTHERS;
            Object kd = ((List<?>) data).get(0);
            // d = 输入方式（DECODE / COMMIT）；功能键没有，它们的 e 是参数（如回车键的 "go"），不是文字
            Object intention = XposedHelpers.getObjectField(kd, "d");
            if (intention == null) return Prefs.BLIND_OTHERS;
            String popup = FlickHints.label(XposedHelpers.getObjectField(a, FlickHints.ACT_POPUP));
            Object raw = XposedHelpers.getObjectField(kd, "e");
            boolean tagged = popup != null && !popup.trim().isEmpty();
            String text = tagged ? popup.trim().split("\\s+")[0] : raw instanceof CharSequence ? raw.toString().trim() : "";
            if (text.isEmpty()) return Prefs.BLIND_OTHERS; // 空格键
            if (letters(text)) return Prefs.BLIND_LETTERS;
            String shown = FlickHints.label(XposedHelpers.getObjectField(def, FlickHints.DEF_LABELS));
            shown = shown == null ? "" : shown.trim();
            // 九宫格的字母键：按键数据是数字代号，键帽上是 ABC（电话键盘的数字键是直接上屏 COMMIT，不算）
            if ("DECODE".equals(String.valueOf(intention)) && letters(shown)) return Prefs.BLIND_LETTERS;
            if (text.codePointCount(0, text.length()) == 1 && Character.isDigit(text.codePointAt(0))) return Prefs.BLIND_DIGITS;
            // 日文的濁点切换键（゛゜小）；没有任何文字标签、只有图标的键
            if (text.startsWith("゛") || shown.startsWith("゛") || !tagged && shown.isEmpty()) return Prefs.BLIND_OTHERS;
            return Prefs.BLIND_SYMBOLS;
        }
        return Prefs.BLIND_OTHERS;
    }

    /** 这块键盘上有没有字母键 */
    private static boolean hasLetterKey(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (skv.isInstance(c)) {
                Object def = XposedHelpers.getObjectField(c, "e");
                if (def != null && kind(def).equals(Prefs.BLIND_LETTERS)) return true;
            } else if (c instanceof ViewGroup && hasLetterKey((ViewGroup) c)) {
                return true;
            }
        }
        return false;
    }

    /** 1～4 个字，全是字母（含假名、注音、汉字字根） */
    private static boolean letters(String s) {
        int n = s.codePointCount(0, s.length());
        return n >= 1 && n <= 4 && s.codePoints().allMatch(Character::isLetter);
    }

    /** 键盘里有手写面板就是手写键盘 */
    private static boolean handwriting(ViewGroup holder) {
        View board = holder.getChildCount() > 0 ? holder.getChildAt(0) : holder;
        long now = SystemClock.uptimeMillis();
        synchronized (HANDWRITING) {
            long[] c = HANDWRITING.get(board);
            if (c != null && now - c[1] < 1000) return c[0] != 0;
            boolean hw = hasHandwriting(board, 0);
            HANDWRITING.put(board, new long[]{hw ? 1 : 0, now});
            return hw;
        }
    }

    static boolean hasHandwriting(View v, int depth) {
        if (v.getClass().getName().contains("Handwriting")) return true;
        if (depth > 12 || !(v instanceof ViewGroup)) return false;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            if (hasHandwriting(g.getChildAt(i), depth + 1)) return true;
        }
        return false;
    }
}
