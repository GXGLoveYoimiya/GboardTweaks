package com.gxgloveyoimiya.gboardoptimizer;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * 自定义主题强调色：不修改 / 跟随系统设置 / 取自主题图片 / 自选颜色。
 * 两种动态取色都给出浅、中、深三档，由用户选择。
 * 模块主界面和 Gboard 设置里的入口都打开这个页面。
 */
public class AccentActivity extends Activity {
    private static final int[] PRESETS = {
            0xFF5E97F6, 0xFF1A73E8, 0xFF00ACC1, 0xFF009688, 0xFF43A047, 0xFF7CB342,
            0xFFFDD835, 0xFFFFB300, 0xFFFB8C00, 0xFFF4511E, 0xFFE53935, 0xFFD81B60,
            0xFFEC407A, 0xFFF48FB1, 0xFF8E24AA, 0xFF5E35B1, 0xFF3949AB, 0xFF6D4C41,
            0xFF757575, 0xFF546E7A, 0xFF212121, 0xFFFFFFFF,
    };

    private SharedPreferences sp;
    private int color;      // 自选颜色
    private int tone;       // 动态取色档位 0 浅 / 1 中 / 2 深
    private boolean updating;
    private EditText hex;
    private final SeekBar[] rgb = new SeekBar[3];
    private LinearLayout customPanel, tonePanel;
    private TextView status;
    private final View[] toneViews = new View[3];
    private final TextView[] toneLabels = new TextView[3];
    private RadioGroup modes;

    static String describe(SharedPreferences sp) {
        int t = Math.max(0, Math.min(2, sp.getInt(Prefs.ACCENT_TONE, 0)));
        switch (sp.getString(Prefs.ACCENT_MODE, Prefs.MODE_OFF)) {
            case Prefs.MODE_WALLPAPER: return "跟随系统设置 · " + ThemeAccent.TONE_NAMES[t];
            case Prefs.MODE_IMAGE: return "取自主题图片 · " + ThemeAccent.TONE_NAMES[t];
            case Prefs.MODE_CUSTOM: return String.format("自选颜色 #%06X", sp.getInt(Prefs.ACCENT_COLOR, Prefs.DEFAULT_COLOR) & 0xFFFFFF);
            default: return "不修改（Gboard 默认）";
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("自定义主题强调色");
        sp = Ui.prefs(this);
        color = sp.getInt(Prefs.ACCENT_COLOR, Prefs.DEFAULT_COLOR);
        tone = Math.max(0, Math.min(2, sp.getInt(Prefs.ACCENT_TONE, 0)));
        int pad = Ui.dp(this, 20);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, Ui.dp(this, 24));
        Ui.warnIfNotShared(root);
        Ui.note(root, "只在使用「自定义」图片主题时生效，改变回车键、激活按键、指示条等处的强调色。");

        // ---- 颜色来源
        Ui.header(root, "颜色来源");
        modes = new RadioGroup(this);
        modes.setPadding(pad, 0, pad, 0);
        String[][] items = {
                {Prefs.MODE_OFF, "不修改（Gboard 默认）"},
                {Prefs.MODE_WALLPAPER, "动态取色：跟随系统设置"},
                {Prefs.MODE_IMAGE, "动态取色：取自主题图片"},
                {Prefs.MODE_CUSTOM, "自选颜色"},
        };
        String cur = sp.getString(Prefs.ACCENT_MODE, Prefs.MODE_OFF);
        for (int i = 0; i < items.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(1000 + i);
            rb.setText(items[i][1]);
            rb.setTag(items[i][0]);
            rb.setTextSize(16);
            rb.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), 0, Ui.dp(this, 10));
            modes.addView(rb);
            if (items[i][0].equals(cur)) rb.setChecked(true);
        }
        modes.setOnCheckedChangeListener((g, id) -> refresh());
        root.addView(modes);

        // ---- 动态取色：三档选择
        tonePanel = new LinearLayout(this);
        tonePanel.setOrientation(LinearLayout.VERTICAL);
        Ui.header(tonePanel, "选择色调");
        LinearLayout row = new LinearLayout(this);
        row.setPadding(pad, Ui.dp(this, 4), pad, 0);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            View sw = new View(this);
            cell.addView(sw, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64)));
            TextView lb = new TextView(this);
            lb.setTextSize(13);
            lb.setGravity(Gravity.CENTER);
            lb.setPadding(0, Ui.dp(this, 6), 0, 0);
            cell.addView(lb);
            cell.setOnClickListener(v -> {
                tone = idx;
                refresh();
            });
            toneViews[i] = sw;
            toneLabels[i] = lb;
            row.addView(cell, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        tonePanel.addView(row);
        root.addView(tonePanel);
        status = Ui.note(root, "");

        // ---- 自选颜色面板
        customPanel = new LinearLayout(this);
        customPanel.setOrientation(LinearLayout.VERTICAL);
        Ui.header(customPanel, "选择颜色");
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        grid.setPadding(pad - Ui.dp(this, 4), 0, pad, 0);
        int sz = Ui.dp(this, 44), m = Ui.dp(this, 5);
        for (final int c : PRESETS) {
            View v = new View(this);
            v.setBackground(Ui.swatch(c, Ui.dp(this, 22)));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = sz;
            lp.height = sz;
            lp.setMargins(m, m, m, m);
            v.setOnClickListener(x -> setColor(c, true, true));
            grid.addView(v, lp);
        }
        customPanel.addView(grid);

        LinearLayout hexRow = new LinearLayout(this);
        hexRow.setGravity(Gravity.CENTER_VERTICAL);
        hexRow.setPadding(pad, Ui.dp(this, 12), pad, 0);
        TextView hl = new TextView(this);
        hl.setText("十六进制  #");
        hl.setTextSize(16);
        hexRow.addView(hl);
        hex = new EditText(this);
        hex.setSingleLine(true);
        hex.setTextSize(16);
        hex.setEms(6);
        hex.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {
            }

            public void onTextChanged(CharSequence s, int a, int c, int d) {
            }

            public void afterTextChanged(Editable e) {
                if (updating) return;
                String s = e.toString().trim();
                if (s.length() == 6) {
                    try {
                        setColor(0xFF000000 | Integer.parseInt(s, 16), false, true);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        });
        hexRow.addView(hex);
        customPanel.addView(hexRow);

        String[] names = {"红", "绿", "蓝"};
        for (int i = 0; i < 3; i++) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(pad, Ui.dp(this, 6), pad, 0);
            TextView n = new TextView(this);
            n.setText(names[i]);
            n.setTextSize(15);
            r.addView(n);
            SeekBar s = new SeekBar(this);
            s.setMax(255);
            s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    if (!fromUser || updating) return;
                    setColor(Color.rgb(rgb[0].getProgress(), rgb[1].getProgress(), rgb[2].getProgress()), true, false);
                }

                public void onStartTrackingTouch(SeekBar sb) {
                }

                public void onStopTrackingTouch(SeekBar sb) {
                }
            });
            rgb[i] = s;
            r.addView(s, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            customPanel.addView(r);
        }
        root.addView(customPanel);

        Button save = new Button(this);
        save.setText("保存并应用（重启 Gboard）");
        save.setOnClickListener(v -> {
            sp.edit().putString(Prefs.ACCENT_MODE, mode()).putInt(Prefs.ACCENT_COLOR, color)
                    .putInt(Prefs.ACCENT_TONE, tone).commit();
            Ui.restartGboard(this);
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.setMargins(pad, Ui.dp(this, 20), pad, 0);
        root.addView(save, blp);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
        setColor(color, true, true);
    }

    // ---- 主题图片取色：主题包在 Gboard 私有目录，用 root 读出来 ----
    private Integer imageBase;
    private String imageMsg = "正在读取当前主题图片…";
    private boolean imageLoading;

    private void loadImageColor() {
        if (imageLoading) return;
        imageLoading = true;
        new Thread(() -> {
            Integer c = null;
            String msg;
            try {
                // Gboard 的设置和主题文件可能在设备保护存储（user_de）或普通存储（data），两处都找
                String pkg = "com.google.android.inputmethod.latin";
                String[] bases = {"/data/user_de/0/" + pkg, "/data/data/" + pkg};
                String out = new String(su("grep -o 'name=\"additional_keyboard_theme\">[^<]*<' "
                        + bases[0] + "/shared_prefs/*.xml " + bases[1] + "/shared_prefs/*.xml 2>&1"), "UTF-8");
                java.util.regex.Matcher mt = java.util.regex.Pattern
                        .compile("name=\"additional_keyboard_theme\">([^<]*)<").matcher(out);
                String theme = mt.find() ? mt.group(1) : null;
                byte[] zip = null;
                if (theme != null && theme.startsWith("files:")) {
                    for (String base : bases) {
                        zip = su("cat '" + base + "/files/" + theme.substring(6) + "'");
                        if (zip.length > 0) break;
                    }
                }
                if (theme == null) {
                    msg = "读不到当前主题（没有 root 权限？）";
                } else if (!theme.startsWith("files:")) {
                    msg = "当前不是自定义图片主题";
                } else if (zip == null || zip.length == 0) {
                    msg = "找不到主题文件";
                } else {
                    java.io.File f = new java.io.File(getCacheDir(), "theme.zip");
                    try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) {
                        o.write(zip);
                    }
                    c = ThemeAccent.colorFromZip(f);
                    f.delete();
                    msg = c != null ? "" : "当前主题里没有背景图";
                }
            } catch (Throwable t) {
                msg = "读取失败：" + t.getMessage();
            }
            final Integer fc = c;
            final String fm = msg;
            runOnUiThread(() -> {
                imageBase = fc;
                imageMsg = fm + (fc == null ? "\n（取不到时键盘改用系统取色）" : "");
                refresh();
            });
        }).start();
    }

    private static byte[] su(String cmd) throws Exception {
        // 应用进程里的 su 默认沿用本应用的挂载空间，看不到别的应用的数据目录；
        // --mount-master 让命令跑在系统全局挂载空间里
        byte[] r = su0(new String[]{"su", "--mount-master", "-c", cmd});
        if (r == null) r = su0(new String[]{"su", "-c", cmd});
        return r != null ? r : new byte[0];
    }

    private static byte[] su0(String[] argv) throws Exception {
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
    }

    private String mode() {
        View v = modes.findViewById(modes.getCheckedRadioButtonId());
        return v != null ? (String) v.getTag() : Prefs.MODE_OFF;
    }

    private void setColor(int c, boolean updateHex, boolean updateBars) {
        color = 0xFF000000 | c;
        updating = true;
        if (updateHex) hex.setText(String.format("%06X", color & 0xFFFFFF));
        if (updateBars) {
            rgb[0].setProgress(Color.red(color));
            rgb[1].setProgress(Color.green(color));
            rgb[2].setProgress(Color.blue(color));
        }
        updating = false;
        refresh();
    }

    private void refresh() {
        String m = mode();
        customPanel.setVisibility(Prefs.MODE_CUSTOM.equals(m) ? View.VISIBLE : View.GONE);
        int[] tones = null;
        String msg = null;      // 取不到颜色时的提示
        switch (m) {
            case Prefs.MODE_WALLPAPER:
                tones = ThemeAccent.systemTones(this);
                if (tones == null) msg = "系统不支持动态取色";
                break;
            case Prefs.MODE_IMAGE:
                if (imageBase != null) {
                    tones = ThemeAccent.tonesFromBase(imageBase);
                } else {
                    msg = imageMsg;
                    loadImageColor();
                }
                break;
            default:
                break;
        }
        status.setVisibility(msg != null ? View.VISIBLE : View.GONE);
        if (msg != null) status.setText(msg);
        // 三档色调
        tonePanel.setVisibility(tones != null ? View.VISIBLE : View.GONE);
        if (tones != null) {
            int sel = Ui.attrColor(this, android.R.attr.colorAccent);
            for (int i = 0; i < 3; i++) {
                android.graphics.drawable.GradientDrawable g = Ui.swatch(tones[i], Ui.dp(this, 32));
                if (i == tone) g.setStroke(Ui.dp(this, 3), sel);
                toneViews[i].setBackground(g);
                toneLabels[i].setText(ThemeAccent.TONE_NAMES[i] + String.format("\n#%06X", tones[i] & 0xFFFFFF));
                toneLabels[i].setTypeface(i == tone ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            }
        }
    }
}
