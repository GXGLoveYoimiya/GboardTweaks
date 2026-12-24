package com.gxgloveyoimiya.gboardtweaks;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.WeakHashMap;

/**
 * 统一键盘高度：所有语言、所有键盘的按键区都补到同一个高度。
 *
 * 按键区是 KeyboardViewHolder（BODY）里的 SoftKeyboardView，高度写在它的 LayoutParams 里，各行按比例分。
 * 在 KeyboardViewHolder.onMeasure 之前把矮的改高；Gboard 重新设过高度时以它的为准再补一次。
 * 统一到用过的主键盘里最高的那个，记在 Gboard 的数据目录里；用户调过键盘大小时按同样的比例换算。
 * 横竖屏、悬浮、单手时键盘宽度不同，按宽度分开记。
 */
final class KeyboardHeight {
    private static final String TAG = "GboardTweaks";
    private static final String KVH = "com.google.android.libraries.inputmethod.keyboard.impl.KeyboardViewHolder";
    private static final String KBV = "com.google.android.libraries.inputmethod.widgets.SoftKeyboardView";
    /** SoftKeyboardView.A 为 1 时，高度由 Gboard 跟着主键盘设 */
    private static final int MATCH_PRIME = 1;

    private static Class<?> kbv;
    /** 按键区 -> [Gboard 设的高度, 补高后的高度] */
    private static final WeakHashMap<View, int[]> RAISED = new WeakHashMap<>();
    private static volatile boolean errorLogged;

    private KeyboardHeight() {
    }

    static void setup(ClassLoader cl) throws Throwable {
        Class<?> kvh = XposedHelpers.findClassIfExists(KVH, cl);
        kbv = XposedHelpers.findClassIfExists(KBV, cl);
        if (kvh == null || kbv == null || !BlindMode.ready()) {
            Status.fail("kb_height", "key_view_class_not_found");
            return;
        }
        if (kbv.getDeclaredField("A").getType() != int.class || kbv.getDeclaredMethod("x").getReturnType() != int.class) {
            Status.fail("kb_height", "field_not_found|SoftKeyboardView.A");
            return;
        }
        XposedHelpers.findAndHookMethod(kvh, "onMeasure", int.class, int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                try {
                    before((ViewGroup) p.thisObject, View.MeasureSpec.getSize((Integer) p.args[0]));
                } catch (Throwable t) {
                    logOnce(t);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                try {
                    after((ViewGroup) p.thisObject, View.MeasureSpec.getSize((Integer) p.args[0]));
                } catch (Throwable t) {
                    logOnce(t);
                }
            }
        });
        XposedBridge.log(TAG + ": 键盘高度挂钩完成");
        Status.ok("kb_height", "");
    }

    private static void before(ViewGroup holder, int width) {
        boolean on = Prefs.on(Prefs.KB_HEIGHT);
        if (!on && RAISED.isEmpty() || width <= 0) return;    // 宽度 0 是试量，不知道是横屏还是竖屏
        if (BlindMode.bodyType(holder) == null) return;
        Context ctx = holder.getContext();
        float ref = on ? refs(ctx).getFloat(key(ctx, width), 0) : 0;
        for (int i = 0; i < holder.getChildCount(); i++) {
            View v = holder.getChildAt(i);
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (!kbv.isInstance(v) || lp == null || XposedHelpers.getIntField(v, "A") == MATCH_PRIME) continue;
            int natural = natural(v, lp.height);
            if (natural <= 0) continue;
            int want = Math.max(natural, Math.round(ref * scale(v, natural)));
            if (natural < want * 0.5f) want = natural;  // 只有一条工具栏之类的，不是完整的键盘
            if (want != natural) RAISED.put(v, new int[]{natural, want});
            else RAISED.remove(v);
            lp.height = want;   // 正在测量，直接改数值即可，不用再请求布局
        }
    }

    /** 记下主键盘里最高的高度。手写键盘可以拉得很高，不拿来当标准 */
    private static void after(ViewGroup holder, int width) {
        if (!Prefs.on(Prefs.KB_HEIGHT) || width <= 0) return;
        String type = BlindMode.bodyType(holder);
        if (type == null || !BlindMode.isMain(type)) return;
        for (int i = 0; i < holder.getChildCount(); i++) {
            View v = holder.getChildAt(i);
            if (!kbv.isInstance(v) || v.getVisibility() != View.VISIBLE) continue;
            int h = natural(v, v.getMeasuredHeight());
            if (h <= 0 || BlindMode.hasHandwriting(v, 0)) continue;
            float base = h / scale(v, h);
            SharedPreferences sp = refs(holder.getContext());
            String key = key(holder.getContext(), width);
            if (base > sp.getFloat(key, 0) + 1f) sp.edit().putFloat(key, base).apply();
        }
    }

    /** Gboard 自己定的高度；current 是补过的数值时换回原来的 */
    private static int natural(View v, int current) {
        int[] r = RAISED.get(v);
        return r != null && current == r[1] ? r[0] : current;
    }

    /** 用户调整键盘大小后，实际高度相对默认高度的比例 */
    private static float scale(View v, int height) {
        int def = (Integer) XposedHelpers.callMethod(v, "x");
        return def > 0 ? height / (float) def : 1f;
    }

    private static SharedPreferences refs(Context ctx) {
        return ctx.createDeviceProtectedStorageContext().getSharedPreferences("gboardtweaks_kb_height", Context.MODE_PRIVATE);
    }

    /** 数字行开关会改变全键盘的高度，分开记 */
    private static String key(Context ctx, int width) {
        boolean digits = ctx.createDeviceProtectedStorageContext()
                .getSharedPreferences(ctx.getPackageName() + "_preferences", Context.MODE_PRIVATE)
                .getBoolean("enable_number_row", false);
        return width + "@" + ctx.getResources().getDisplayMetrics().densityDpi + (digits ? "+digits" : "");
    }

    private static void logOnce(Throwable t) {
        if (errorLogged) return;
        errorLogged = true;
        XposedBridge.log(t);
    }
}
