package com.gxgloveyoimiya.gboardoptimizer;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** 两个界面共用的小工具：设置读写、控件构造、重启 Gboard。 */
final class Ui {
    private Ui() {
    }

    /** 设置能否被键盘读到（LSPosed 是否接管了本应用的设置存储） */
    static boolean shared = true;

    @SuppressWarnings("deprecation")
    static SharedPreferences prefs(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences(Prefs.FILE, Context.MODE_WORLD_READABLE);
            shared = true;
            return sp;
        } catch (SecurityException e) {
            shared = false;
            // LSPosed 未接管（模块未启用）时会抛异常，退回私有模式，键盘那边读不到
            return c.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE);
        }
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static int attrColor(Context c, int attr) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(attr, tv, true);
        return tv.resourceId != 0 ? c.getColor(tv.resourceId) : tv.data;
    }

    static TextView header(LinearLayout root, String s) {
        Context c = root.getContext();
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(attrColor(c, android.R.attr.colorAccent));
        t.setPadding(dp(c, 20), dp(c, 20), dp(c, 20), dp(c, 6));
        root.addView(t);
        return t;
    }

    /** 模块未被 LSPosed 接管时的红色警告 */
    static void warnIfNotShared(LinearLayout root) {
        if (shared) return;
        TextView t = note(root, "⚠ 模块没有在 LSPosed 中启用（或启用后还没重新打开本应用），这里的设置键盘读不到。请在 LSPosed 启用「Gboard Optimizer」并勾选 Gboard，然后彻底关闭本应用再打开。");
        t.setTextColor(0xFFE53935);
        t.setAlpha(1f);
    }

    static TextView note(LinearLayout root, String s) {
        Context c = root.getContext();
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(13);
        t.setAlpha(0.7f);
        t.setPadding(dp(c, 20), dp(c, 4), dp(c, 20), dp(c, 8));
        root.addView(t);
        return t;
    }

    /** 一行：标题 + 说明 + 右侧开关 */
    static Switch toggle(LinearLayout root, final SharedPreferences sp, final String key, String title, String desc) {
        Context c = root.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 20), dp(c, 12), dp(c, 16), dp(c, 12));
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(16);
        texts.addView(t);
        if (desc != null) {
            TextView d = new TextView(c);
            d.setText(desc);
            d.setTextSize(13);
            d.setAlpha(0.65f);
            d.setPadding(0, dp(c, 2), 0, 0);
            texts.addView(d);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        final Switch sw = new Switch(c);
        sw.setChecked(sp.getBoolean(key, true));
        sw.setOnCheckedChangeListener((b, v) -> sp.edit().putBoolean(key, v).apply());
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());
        root.addView(row);
        return sw;
    }

    /** 一行可点击的条目 */
    static TextView entry(LinearLayout root, String title, String desc, View.OnClickListener l) {
        Context c = root.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 12));
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(16);
        row.addView(t);
        TextView d = new TextView(c);
        d.setText(desc);
        d.setTextSize(13);
        d.setAlpha(0.65f);
        row.addView(d);
        row.setOnClickListener(l);
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);
        root.addView(row);
        return d;
    }

    static GradientDrawable swatch(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        g.setStroke(2, 0x33000000);
        return g;
    }

    /** 单选对话框：从 values 里选一个 */
    static void choose(Activity a, String title, String[] names, int[] values, int current,
                       java.util.function.IntConsumer onPick) {
        int sel = -1;
        for (int i = 0; i < values.length; i++) if (values[i] == current) sel = i;
        new android.app.AlertDialog.Builder(a).setTitle(title)
                .setSingleChoiceItems(names, sel, (d, which) -> {
                    onPick.accept(values[which]);
                    d.dismiss();
                })
                .setNegativeButton("取消", null).show();
    }

    static String nameOf(String[] names, int[] values, int v) {
        for (int i = 0; i < values.length; i++) if (values[i] == v) return names[i];
        return String.valueOf(v);
    }

    /** 以 root 在系统全局挂载空间执行命令，返回标准输出（应用进程里直接 su 看不到别的应用的数据目录） */
    static byte[] su(String cmd) {
        byte[] r = su0(new String[]{"su", "--mount-master", "-c", cmd});
        if (r == null) r = su0(new String[]{"su", "-c", cmd});
        return r != null ? r : new byte[0];
    }

    private static byte[] su0(String[] argv) {
        try {
            Process p = Runtime.getRuntime().exec(argv);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream in = p.getInputStream()) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            }
            int code = p.waitFor();
            byte[] out = bo.toByteArray();
            return (code != 0 && out.length == 0) ? null : out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 用 root 强制停止 Gboard，下次弹出键盘时按新设置重新加载 */
    static void restartGboard(final Activity a) {
        new Thread(() -> {
            boolean ok;
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "am force-stop com.google.android.inputmethod.latin"});
                ok = p.waitFor() == 0;
            } catch (Throwable t) {
                ok = false;
            }
            final boolean fok = ok;
            a.runOnUiThread(() -> Toast.makeText(a, fok ? "已重启 Gboard，重新弹出键盘即可生效" : "重启失败：没有 root 权限，请手动强行停止 Gboard", Toast.LENGTH_LONG).show());
        }).start();
    }
}
