package com.gxgloveyoimiya.gboardoptimizer;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 功能自检：读取 Gboard 启动时写下的挂钩状态（Status.FILE），逐项显示是否生效。
 * 文件在 Gboard 私有目录，用 root 读取。
 */
public class StatusActivity extends Activity {
    private static final String PKG = "com.google.android.inputmethod.latin";
    private LinearLayout list;
    private TextView head;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("功能自检");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, Ui.dp(this, 24));
        head = Ui.note(root, "正在读取…");
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        Button again = new Button(this);
        again.setText("重启 Gboard 并重新检测");
        again.setOnClickListener(v -> {
            head.setText("正在重启 Gboard…");
            list.removeAllViews();
            new Thread(() -> {
                Ui.su("am force-stop " + PKG);
                // 系统会自动重新拉起输入法；等它启动并写出新的状态
                try {
                    Thread.sleep(4000);
                } catch (InterruptedException ignored) {
                }
                load();
            }).start();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), 0);
        root.addView(again, lp);
        Ui.note(root, "绿色 ✓ 表示该功能已挂上；红色 ✗ 表示在当前 Gboard 版本上失效，需要重新适配。"
                + "关掉的开关不影响这里的结果。");

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
        new Thread(this::load).start();
    }

    private void load() {
        String txt = "";
        for (String dir : new String[]{"/data/user/0/" + PKG, "/data/data/" + PKG, "/data/user_de/0/" + PKG}) {
            txt = new String(Ui.su("cat " + dir + "/files/" + Status.FILE + " 2>/dev/null"), StandardCharsets.UTF_8);
            if (!txt.isEmpty()) break;
        }
        final String data = txt;
        runOnUiThread(() -> show(data));
    }

    private void show(String data) {
        list.removeAllViews();
        if (data.trim().isEmpty()) {
            head.setText("没有读到自检结果。\n可能原因：没有 root 权限；模块没在 LSPosed 启用；或启用后 Gboard 还没重启过。点下面的按钮重启 Gboard 再看。");
            return;
        }
        String ver = "?";
        long time = 0;
        int ok = 0, bad = 0;
        for (String line : data.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 2) continue;
            if (f[0].equals("#gboard")) {
                ver = f[1];
                continue;
            }
            if (f[0].equals("#time")) {
                try {
                    time = Long.parseLong(f[1].trim());
                } catch (NumberFormatException ignored) {
                }
                continue;
            }
            boolean good = "1".equals(f[1]);
            if (good) ok++;
            else bad++;
            row(f[0], good, f.length > 2 ? f[2] : "");
        }
        String when = time > 0 ? new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(time)) : "未知";
        StringBuilder h = new StringBuilder();
        h.append("Gboard 版本：").append(ver).append("\n检测时间：").append(when)
                .append("（Gboard 上次启动）\n结果：").append(ok).append(" 项正常");
        if (bad > 0) h.append("，").append(bad).append(" 项失效");
        long installed = 0;
        try {
            installed = getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime;
        } catch (Throwable ignored) {
        }
        if (time > 0 && installed > time) h.append("\n⚠ 结果早于模块的最近一次更新，重启 Gboard 后再看更准确。");
        head.setText(h);
    }

    private void row(String name, boolean good, String detail) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10));
        TextView mark = new TextView(this);
        mark.setText(good ? "✓" : "✗");
        mark.setTextSize(20);
        mark.setTypeface(Typeface.DEFAULT_BOLD);
        mark.setTextColor(good ? 0xFF2E7D32 : 0xFFE53935);
        mark.setMinWidth(Ui.dp(this, 32));
        r.addView(mark);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(name);
        t.setTextSize(16);
        texts.addView(t);
        if (!detail.isEmpty()) {
            TextView d = new TextView(this);
            d.setText(detail);
            d.setTextSize(13);
            d.setAlpha(0.65f);
            texts.addView(d);
        }
        r.addView(texts);
        list.addView(r);
    }
}
