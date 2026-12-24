package com.gxgloveyoimiya.gboardtweaks;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.Method;

/** 可选：在 Gboard 设置首页“关于”的上面加一项，点击打开本模块 */
final class SettingsEntry {
    private static final String TAG = "GboardTweaks";
    private static final String KEY = "gboardtweaks";

    private SettingsEntry() {
    }

    static void setup(ClassLoader cl) {
        final Class<?> group = XposedHelpers.findClassIfExists("androidx.preference.PreferenceGroup", cl);
        final Class<?> pref = XposedHelpers.findClassIfExists("androidx.preference.Preference", cl);
        if (group == null || pref == null) {
            Status.fail("gboard_entry", "pref_class_not_found");
            return;
        }
        Method add = null;
        for (Method m : group.getDeclaredMethods()) {   // an(Preference)：把一项加进列表
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("an") && p.length == 1 && p[0] == pref) add = m;
        }
        if (add == null) {
            Status.fail("gboard_entry", "pref_add_method_not_found");
            return;
        }
        add.setAccessible(true);
        final Method addF = add;
        XposedBridge.hookMethod(add, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Object p = param.args[0];
                    if (p == null || !"settings_header_about".equals(XposedHelpers.getObjectField(p, "r"))) return;
                    if (!Prefs.on(Prefs.GBOARD_ENTRY)) return;
                    Context ctx = (Context) XposedHelpers.getObjectField(p, "j");
                    Object entry = pref.getConstructor(Context.class).newInstance(ctx);
                    XposedHelpers.callMethod(entry, "P", KEY);
                    XposedHelpers.callMethod(entry, "V", (CharSequence) "Gboard Tweaks");
                    XposedHelpers.callMethod(entry, "N", new KeyboardIcon(ctx));
                    // 不能指定页面的类名：Gboard 会先查这个页面，而系统不让它看到本模块，查不到就把这一项藏起来
                    XposedHelpers.setObjectField(entry, "s", new Intent(Prefs.PKG + ".OPEN").setPackage(Prefs.PKG)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    addF.invoke(param.thisObject, entry);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });
        XposedBridge.log(TAG + ": Gboard 设置入口挂钩完成");
        Status.ok("gboard_entry", "");
    }

    /** 键盘形状的单色图标，颜色跟随列表的次要文字 */
    private static final class KeyboardIcon extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;
        private final int color;

        KeyboardIcon(Context ctx) {
            size = Math.round(24 * ctx.getResources().getDisplayMetrics().density);
            TypedArray a = ctx.obtainStyledAttributes(new int[]{android.R.attr.textColorSecondary});
            ColorStateList c = a.getColorStateList(0);
            a.recycle();
            color = c != null ? c.getDefaultColor() : Color.GRAY;
            paint.setColor(color);
        }

        @Override
        public void draw(Canvas c) {
            int save = c.save();
            c.translate(getBounds().left, getBounds().top);
            c.scale(getBounds().width() / 24f, getBounds().height() / 24f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2);
            c.drawRoundRect(3, 6, 21, 18, 1.5f, 1.5f, paint);
            paint.setStyle(Paint.Style.FILL);
            for (int x = 6; x <= 16; x += 5) c.drawRect(x, 9, x + 2, 11, paint);
            c.drawRect(8, 13.5f, 16, 15.5f, paint);
            c.restoreToCount(save);
        }

        @Override
        public void setTintList(ColorStateList tint) {
            paint.setColor(tint != null ? tint.getDefaultColor() : color);
            invalidateSelf();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter f) {
            paint.setColorFilter(f);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return size;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }
    }
}
