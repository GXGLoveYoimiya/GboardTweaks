package com.gxgloveyoimiya.gboardtweaks;

import android.content.Context;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 自检：在 Gboard 进程里记录每项功能是否挂钩成功，Gboard 启动后写到它自己的 files 目录，
 * 模块的「自检」页面用 root 读出来并按本地化资源显示。
 * 文件格式：每行 "功能id\t1或0\t说明id|参数1|参数2"（无说明为空串），开头几行是 "#键\t值" 的元信息。
 */
final class Status {
    static final String FILE = "gboardtweaks_status.txt";
    private static final Map<String, String[]> ITEMS = new LinkedHashMap<>();

    private Status() {
    }

    static synchronized void ok(String name, String detail) {
        ITEMS.put(name, new String[]{"1", detail == null ? "" : detail});
    }

    static synchronized void fail(String name, String detail) {
        ITEMS.put(name, new String[]{"0", detail == null ? "" : detail});
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) ok(name, detail);
        else fail(name, detail);
    }

    /** Gboard 的 Application 创建后写出状态文件 */
    static void hookWrite(final String processName) {
        try {
            XposedHelpers.findAndHookMethod(android.app.Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    write((Context) param.thisObject, processName);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static synchronized void write(Context ctx, String processName) {
        // 只写主进程，其他进程（如 :xxx）不覆盖
        if (processName != null && processName.contains(":")) return;
        try {
            StringBuilder sb = new StringBuilder();
            String ver = "";
            try {
                ver = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
            } catch (Throwable ignored) {
            }
            sb.append("#gboard\t").append(ver).append('\n');
            sb.append("#time\t").append(System.currentTimeMillis()).append('\n');
            for (Map.Entry<String, String[]> e : ITEMS.entrySet()) {
                sb.append(e.getKey()).append('\t').append(e.getValue()[0]).append('\t')
                        .append(e.getValue()[1].replace('\n', ' ').replace('\t', ' ')).append('\n');
            }
            File f = new File(ctx.getFilesDir(), FILE);
            try (FileOutputStream o = new FileOutputStream(f)) {
                o.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }
}
