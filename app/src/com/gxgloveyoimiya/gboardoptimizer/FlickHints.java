package com.gxgloveyoimiya.gboardoptimizer;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.Field;
import java.util.List;
import java.util.WeakHashMap;

/**
 * Gboard 12 键（翻转输入）：在键帽上直接用小字显示上/下/左/右划会输入什么，不用长按才看到。
 *
 * 做法：SoftKeyView（键帽视图）绘制完子视图后（ViewGroup.dispatchDraw 之后），
 * 读取它的 SoftKeyDef（按键定义）里 SLIDE_UP/DOWN/LEFT/RIGHT 四个动作对应的文字，画在键帽四边。
 * 只处理至少有 2 个划向的键（12 键这类翻转键盘），QWERTY 上"下滑出符号"那种只有 1 个划向的键不受影响。
 *
 * 用到的字段（Gboard 18.6.3）：SoftKeyView.e = SoftKeyDef；SoftKeyDef.h = 动作列表；
 * ActionDef.e = 手势类型枚举（PRESS/SLIDE_UP/...，枚举名未混淆）；ActionDef.f = 按键数据列表；按键数据.e = 文字。
 */
final class FlickHints {
    private static final String TAG = "GboardOptimizer";
    private static final String SKV = "com.google.android.libraries.inputmethod.widgets.SoftKeyView";

    /** 每个按键定义只解析一次：[上, 下, 左, 右]，null 表示不需要画 */
    private static final WeakHashMap<Object, String[]> CACHE = new WeakHashMap<>();
    private static final String[] NONE = new String[0];
    private static int dumped;
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);

    private FlickHints() {
    }

    static void setup(ClassLoader cl) {
        final Class<?> skv = XposedHelpers.findClassIfExists(SKV, cl);
        if (skv == null) {
            XposedBridge.log(TAG + ": 12 键划向提示：SoftKeyView 未找到");
            Status.fail("日文：12 键划向提示", "键帽视图类未找到");
            return;
        }
        PAINT.setTextAlign(Paint.Align.CENTER);
        XposedHelpers.findAndHookMethod(ViewGroup.class, "dispatchDraw", Canvas.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!skv.isInstance(param.thisObject)) return;
                try {
                    draw((ViewGroup) param.thisObject, (Canvas) param.args[0]);
                } catch (Throwable t) {
                    // 单个键出错不影响键盘
                }
            }
        });
        XposedBridge.log(TAG + ": 12 键划向提示挂钩完成");
        Status.ok("日文：12 键划向提示", "");
    }

    private static void draw(ViewGroup key, Canvas c) throws Throwable {
        if (!Prefs.on(Prefs.FLICK)) return;
        Object def = XposedHelpers.getObjectField(key, "e");
        if (def == null) return;
        String[] hints;
        synchronized (CACHE) {
            hints = CACHE.get(def);
            if (hints == null) {
                hints = parse(def);
                CACHE.put(def, hints);
            }
        }
        if (hints.length == 0) return;

        int w = key.getWidth(), h = key.getHeight();
        if (w <= 0 || h <= 0) return;
        TextView label = firstTextView(key);
        int color = label != null ? label.getCurrentTextColor() : 0xFF888888;
        float mainSize = label != null ? label.getTextSize() : h * 0.4f;
        float size = Math.max(Math.min(mainSize * 0.5f, h * 0.22f), h * 0.14f);
        PAINT.setTextSize(size);
        PAINT.setColor((color & 0x00FFFFFF) | 0x99000000); // 主文字颜色，约 60% 不透明

        // 以中间大字的实际视觉中心为圆心，四个小字与它等距（中心到中心距离 d 相同）
        float cx = w / 2f, cy = h / 2f;
        if (label != null && label.getLayout() != null && label.getLayout().getLineCount() > 0) {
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

    private static String[] parse(Object def) {
        try {
            Object actions = XposedHelpers.getObjectField(def, "h");
            if (!(actions instanceof List)) return NONE;
            String[] r = new String[4];
            int n = 0;
            for (Object a : (List<?>) actions) {
                Object type = XposedHelpers.getObjectField(a, "e");
                if (!(type instanceof Enum)) continue;
                int idx;
                switch (((Enum<?>) type).name()) {
                    case "SLIDE_UP": idx = 0; break;
                    case "SLIDE_DOWN": idx = 1; break;
                    case "SLIDE_LEFT": idx = 2; break;
                    case "SLIDE_RIGHT": idx = 3; break;
                    default: continue;
                }
                // 优先用弹出标签（长按弹窗里显示的假名），没有再用按键数据
                String t = label(XposedHelpers.getObjectField(a, "p"));
                if (t == null) t = text(XposedHelpers.getObjectField(a, "f"));
                if (t != null && !t.isEmpty() && t.length() <= 3) {
                    r[idx] = t;
                    n++;
                }
            }
            if (Hook.DEBUG && n >= 2 && dumped++ < 4) Hook.log("flick def: " + def);
            return n >= 2 ? r : NONE;
        } catch (Throwable t) {
            return NONE;
        }
    }

    /** 弹出标签列表 -> 第一个非空标签 */
    private static String label(Object labels) {
        if (!(labels instanceof List)) return null;
        for (Object o : (List<?>) labels) {
            if (o instanceof CharSequence && ((CharSequence) o).length() > 0) return o.toString();
        }
        return null;
    }

    /** 动作的按键数据列表 -> 第一个按键的文字 */
    private static String text(Object keyDataList) {
        if (!(keyDataList instanceof List) || ((List<?>) keyDataList).isEmpty()) return null;
        Object kd = ((List<?>) keyDataList).get(0);
        try {
            Object v = XposedHelpers.getObjectField(kd, "e");
            return v instanceof CharSequence ? v.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static TextView firstTextView(View v) {
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE) return (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView t = firstTextView(g.getChildAt(i));
                if (t != null) return t;
            }
        }
        return null;
    }
}
