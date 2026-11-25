package com.gxgloveyoimiya.gboardoptimizer;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 模块主界面：所有修改项的开关。 */
public class MainActivity extends Activity {
    private SharedPreferences sp;
    private TextView accentDesc, clipHours, clipMax;
    static final int[] HOURS = {1, 24, 24 * 3, 24 * 7, 24 * 30, 0};
    static final String[] HOURS_NAMES = {"1 小时（Gboard 默认）", "1 天", "3 天", "7 天", "30 天", "永久（直到手动删除）"};
    static final int[] MAX = {5, 20, 50, 100, 200, 500};
    static final String[] MAX_NAMES = {"5 条（Gboard 默认）", "20 条", "50 条", "100 条", "200 条", "500 条"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Gboard Optimizer");
        sp = Ui.prefs(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, Ui.dp(this, 24));

        Ui.warnIfNotShared(root);
        Ui.entry(root, "功能自检", "查看每项修改在当前 Gboard 版本上是否生效（Gboard 更新后建议看一下）",
                v -> startActivity(new Intent(this, StatusActivity.class)));
        Ui.header(root, "中文拼音（26 键）");
        Ui.toggle(root, sp, Prefs.CAPS_FILTER, "大写字母只出原样候选",
                "输入里有大写字母时，候选只有你敲的原样文本，不出英文联想；空格、点选、符号、回车都原样上屏");
        Ui.toggle(root, sp, Prefs.CAPS_DIGITS, "大写时数字一起组字",
                "输入里有大写字母时，点数字也进入预览（如 ABC123），而不是直接打出去");
        Ui.toggle(root, sp, Prefs.CAPS_PREVIEW, "大写时预览去掉空格",
                "输入框里的预览不显示拼音分段空格；简体统一颜色，繁体保留强调色");
        Ui.toggle(root, sp, Prefs.TRAD, "繁体拼音也生效",
                "以上三项同样作用于繁體中文拼音");
        Ui.note(root, "全小写拼音输入时以上功能完全不干预。");

        Ui.header(root, "日文");
        Ui.toggle(root, sp, Prefs.JA_HALF, "字母、数字默认半角",
                "日文输入时字母、数字的预览和首选候选为半角，全角仍可在候选里选（需重启 Gboard）");
        Ui.toggle(root, sp, Prefs.FLICK, "12 键直接显示划向假名",
                "键帽四周用小字显示上下左右划会输入什么，不用长按");

        Ui.header(root, "剪贴板");
        Ui.toggle(root, sp, Prefs.CLIP, "剪贴板保留更久、保存更多",
                "Gboard 默认只保留 1 小时、只显示最近 5 次复制；固定的条目最多 100 条（开启后最多 500 条）");
        clipHours = Ui.entry(root, "保留时长", "", v -> Ui.choose(this, "保留时长", HOURS_NAMES, HOURS,
                sp.getInt(Prefs.CLIP_HOURS, Prefs.DEFAULT_CLIP_HOURS), x -> {
                    sp.edit().putInt(Prefs.CLIP_HOURS, x).apply();
                    onResume();
                }));
        clipMax = Ui.entry(root, "最多保存条数", "", v -> Ui.choose(this, "最多保存条数（未固定的）", MAX_NAMES, MAX,
                sp.getInt(Prefs.CLIP_MAX, Prefs.DEFAULT_CLIP_MAX), x -> {
                    sp.edit().putInt(Prefs.CLIP_MAX, x).apply();
                    onResume();
                }));
        Ui.note(root, "固定（图钉）的条目不会过期。");

        Ui.header(root, "主题");
        accentDesc = Ui.entry(root, "自定义主题强调色", "", v -> startActivity(new Intent(this, AccentActivity.class)));
        Ui.toggle(root, sp, Prefs.ACCENT_ENTRY, "在 Gboard 设置里显示入口",
                "在 Gboard 设置首页「主题」下面加一项「自定义主题强调色」");

        Ui.header(root, "生效");
        Ui.note(root, "大部分开关改完立即生效；日文半角、主题强调色、Gboard 设置入口需要重启 Gboard。");
        Button restart = new Button(this);
        restart.setText("重启 Gboard（需要 root）");
        restart.setOnClickListener(v -> Ui.restartGboard(this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), 0);
        root.addView(restart, lp);
        Ui.note(root, "本模块需要在 LSPosed 里启用「Gboard Optimizer」，作用域勾选 Gboard。");

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        accentDesc.setText(AccentActivity.describe(sp));
        clipHours.setText(Ui.nameOf(HOURS_NAMES, HOURS, sp.getInt(Prefs.CLIP_HOURS, Prefs.DEFAULT_CLIP_HOURS)));
        clipMax.setText(Ui.nameOf(MAX_NAMES, MAX, sp.getInt(Prefs.CLIP_MAX, Prefs.DEFAULT_CLIP_MAX)));
    }
}
