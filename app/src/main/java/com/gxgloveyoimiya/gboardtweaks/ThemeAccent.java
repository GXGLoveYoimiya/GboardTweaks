package com.gxgloveyoimiya.gboardtweaks;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 自定义图片主题的强调色。
 *
 * Gboard 主题由"样式表"组成，颜色通过变量引用（如 default_generic_accent_color）。
 * StyleResolver 构建主题时调用 rko.j(变量定义列表, 条件) 把变量列表解析成"变量名 -> 值"表，
 * 同名变量后定义的覆盖先定义的，引用（@xxx）在解析时展开。
 * 本模块在 rko.j 调用前，往变量列表末尾追加自己的强调色定义，所有引用它的地方（回车键背景、
 * 激活的功能键、底部指示条、弹窗按下色等）都会跟着变。
 * 只对自定义图片主题生效：它的变量里有 __overlay_transparency（只有图片主题有）。
 *
 * 颜色来源：
 *   wallpaper：跟随系统设置的动态取色（Material You）system_accent1
 *   image：从当前自定义主题的背景图里提取主色
 *   custom：用户在模块里选的颜色
 *
 * 另外在 Gboard 设置首页"主题"下面插入一项"自定义主题强调色"，点击打开模块的取色页面。
 *
 * 混淆名（Gboard 18.6.3）：rko = 样式工具类（static j(List,Set) 解析变量；static b(int) 生成颜色值），
 * rma = 变量定义（c 位标记、d 名字、e 值）。
 */
final class ThemeAccent {
    private static final String TAG = "GboardTweaks";
    private static final String USER_IMAGE_MARK = "__overlay_transparency";

    private static Method makeColor;            // rko.b(int) -> 颜色值
    private static Constructor<?> varCtor;      // rma()
    private static Field varBits, varName, varValue;

    private static String cachedImageKey;
    private static int cachedImageColor;

    private ThemeAccent() {
    }

    static void setup(ClassLoader cl) {
        try {
            hookStyle(cl);
        } catch (Throwable t) {
            XposedBridge.log(t);
            Status.fail("accent_color", "init_failed|" + t.getClass().getSimpleName());
        }
        try {
            hookSettingsEntry(cl);
        } catch (Throwable t) {
            XposedBridge.log(t);
            Status.fail("accent_entry", "init_failed|" + t.getClass().getSimpleName());
        }
    }

    // ---------------------------------------------------------------- 主题变量替换

    /**
     * 各版本 Gboard 的混淆名：StyleSheetProtoUtils、样式变量类。
     * 同一个短名在别的版本里可能是另一个类，所以按结构核对（j(List, Set) 返回 Map、变量类有无参构造和 c/d/e 字段）。
     */
    private static final String[][] STYLE_NAMES = {
            {"rko", "rma"}, // 18.6.x
            {"rvn", "rwx"}, // 18.8.4
    };

    private static void hookStyle(ClassLoader cl) throws Throwable {
        Throwable last = null;
        for (String[] n : STYLE_NAMES) {
            try {
                if (hookStyle(cl, n[0], n[1])) return;
            } catch (NoSuchFieldException | NoSuchMethodException e) {
                last = e;
            }
        }
        if (last != null) throw last;
        XposedBridge.log(TAG + ": 强调色：样式类未找到");
        Status.fail("accent_color", "style_class_not_found");
    }

    private static boolean hookStyle(ClassLoader cl, String utilsName, String varName_) throws Throwable {
        Class<?> rko = XposedHelpers.findClassIfExists(utilsName, cl);
        Class<?> rma = XposedHelpers.findClassIfExists(varName_, cl);
        if (rko == null || rma == null) return false;
        Method resolve = null;
        makeColor = null;
        for (Method m : rko.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (!Modifier.isStatic(m.getModifiers())) continue;
            if (m.getName().equals("j") && p.length == 2 && p[0] == List.class && java.util.Map.class.isAssignableFrom(m.getReturnType())) resolve = m;
            if (m.getName().equals("b") && p.length == 1 && p[0] == int.class) makeColor = m;
        }
        varCtor = rma.getDeclaredConstructor();
        varBits = rma.getDeclaredField("c");
        varName = rma.getDeclaredField("d");
        varValue = rma.getDeclaredField("e");
        if (resolve == null || makeColor == null) throw new NoSuchMethodException(utilsName + " j/b");
        if (varName.getType() != String.class || varValue.getType() != makeColor.getReturnType())
            throw new NoSuchFieldException(varName_ + " d/e");
        makeColor.setAccessible(true);
        varCtor.setAccessible(true);
        varBits.setAccessible(true);
        varName.setAccessible(true);
        varValue.setAccessible(true);

        XposedBridge.hookMethod(resolve, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    String mode = Prefs.str(Prefs.ACCENT_MODE, Prefs.MODE_OFF);
                    if (Prefs.MODE_OFF.equals(mode)) return;
                    List<?> vars = (List<?>) param.args[0];
                    if (vars == null || !isUserImageTheme(vars)) return;
                    int[] pair = keyboardColors(mode);
                    if (pair == null) return;
                    ArrayList<Object> out = new ArrayList<>(vars);
                    out.addAll(accentVars(pair[0], pair[1]));
                    param.args[0] = out;
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });
        XposedBridge.log(TAG + ": 主题强调色挂钩完成（" + utilsName + "）");
        Status.ok("accent_color", "");
        return true;
    }

    private static boolean isUserImageTheme(List<?> vars) throws IllegalAccessException {
        for (Object v : vars) {
            if (v != null && varName.getDeclaringClass().isInstance(v) && USER_IMAGE_MARK.equals(varName.get(v))) return true;
        }
        return false;
    }

    /** @param c 强调色（回车键背景等）  @param fg 强调色上的箭头/图标颜色 */
    private static List<Object> accentVars(int c, int fg) throws Throwable {
        c |= 0xFF000000;
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        hsv[2] = Math.max(0f, hsv[2] * 0.85f);          // 按下：暗一些
        int pressed = Color.HSVToColor(hsv);
        List<Object> r = new ArrayList<>();
        r.add(var("default_generic_accent_color", c));
        r.add(var("default_generic_accent_color_strong", c));
        r.add(var("default_generic_accent_color_pressed", pressed));
        r.add(var("default_generic_accent_color_contrast", fg));
        r.add(var("default_generic_accent_color_pressed_contrast", fg));
        r.add(var("color_bottom_indicator_active", c));
        r.add(var("inline_space_animation_color", c));
        return r;
    }

    private static Object var(String name, int color) throws Throwable {
        Object v = varCtor.newInstance();
        varName.set(v, name);
        varValue.set(v, makeColor.invoke(null, color));
        varBits.setInt(v, varBits.getInt(v) | 1 | 2);   // 有名字、有值
        return v;
    }

    // ---------------------------------------------------------------- 取色

    /** 键盘实际使用的 {强调色, 箭头色}；null = 不修改 */
    private static int[] keyboardColors(String mode) {
        int[] tones;
        switch (mode) {
            case Prefs.MODE_CUSTOM:
                return colorsFor(Prefs.color());
            case Prefs.MODE_WALLPAPER:
                tones = systemTones();
                break;
            case Prefs.MODE_IMAGE:
                Integer base = imageColor();
                tones = base != null ? tonesFromBase(base) : systemTones();
                break;
            default:
                return null;
        }
        if (tones == null) return null;
        int t = Math.max(0, Math.min(2, Prefs.tone()));
        return colorsFor(tones[t]);
    }

    /** 回车箭头等强调色上的图标：纯白（和 Gboard 原来一样），任何强调色都用它 */
    static final int ARROW_COLOR = 0xFFFFFFFF;

    static int[] colorsFor(int c) {
        return new int[]{c | 0xFF000000, ARROW_COLOR};
    }

    /**
     * 系统色板的浅/中/深三色（system_accent1 的 200/400/600）。
     * 必须用应用自己的 Resources 读：HyperOS 把系统主题色套用在应用资源上，
     * Resources.getSystem() 读到的仍是按壁纸生成的原始色板。
     */
    static int[] systemTones() {
        return systemTones(currentApp());
    }

    static int[] systemTones(Context ctx) {
        try {
            android.content.res.Resources r = ctx != null ? ctx.getResources() : android.content.res.Resources.getSystem();
            return new int[]{
                    r.getColor(android.R.color.system_accent1_200, null),
                    r.getColor(android.R.color.system_accent1_400, null),
                    r.getColor(android.R.color.system_accent1_600, null)};
        } catch (Throwable t) {
            return null;
        }
    }

    /** 从一个主色生成浅/中/深三色（同色相，按明度分三档） */
    static int[] tonesFromBase(int base) {
        float[] hsl = toHsl(base);
        float s = Math.max(0.35f, Math.min(0.75f, hsl[1]));
        return new int[]{
                fromHsl(hsl[0], s, 0.82f),
                fromHsl(hsl[0], s * 0.8f, 0.62f),
                fromHsl(hsl[0], s * 0.7f, 0.40f)};
    }

    private static float[] toHsl(int c) {
        float r = Color.red(c) / 255f, g = Color.green(c) / 255f, b = Color.blue(c) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f, h, s;
        if (max == min) {
            h = 0;
            s = 0;
        } else {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) h = ((g - b) / d + (g < b ? 6 : 0));
            else if (max == g) h = (b - r) / d + 2;
            else h = (r - g) / d + 4;
            h *= 60f;
        }
        return new float[]{h, s, l};
    }

    private static int fromHsl(float h, float s, float l) {
        float c = (1 - Math.abs(2 * l - 1)) * s;
        float x = c * (1 - Math.abs((h / 60f) % 2 - 1));
        float m = l - c / 2, r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return Color.rgb(Math.round((r + m) * 255), Math.round((g + m) * 255), Math.round((b + m) * 255));
    }

    /** 当前自定义图片主题的背景图主色 */
    private static Integer imageColor() {
        try {
            Context app = currentApp();
            if (app == null) return null;
            // 输入法要在开机解锁前可用，Gboard 的设置和主题文件可能在"设备保护存储"（user_de）里，两处都找
            String theme = null;
            File zip = null;
            Context[] ctxs = {app.createDeviceProtectedStorageContext(), app};
            for (Context ctx : ctxs) {
                SharedPreferences sp = ctx.getSharedPreferences(app.getPackageName() + "_preferences", Context.MODE_PRIVATE);
                String t = sp.getString("additional_keyboard_theme", null);
                if (t != null) {
                    theme = t;
                    break;
                }
            }
            if (theme == null || !theme.startsWith("files:")) return null;
            for (Context ctx : ctxs) {
                File f = new File(ctx.getFilesDir(), theme.substring(6));
                if (f.isFile()) {
                    zip = f;
                    break;
                }
            }
            if (zip == null) return null;
            String key = zip.getAbsolutePath() + "@" + zip.lastModified();
            synchronized (ThemeAccent.class) {
                if (key.equals(cachedImageKey)) return cachedImageColor;
            }
            Integer c = colorFromZip(zip);
            if (c != null) {
                synchronized (ThemeAccent.class) {
                    cachedImageKey = key;
                    cachedImageColor = c;
                }
            }
            return c;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 自定义主题包（zip）里背景图的主色 */
    static Integer colorFromZip(File zip) {
        try {
            Integer c = null;
            try (ZipFile zf = new ZipFile(zip)) {
                ZipEntry best = null;
                for (Enumeration<? extends ZipEntry> e = zf.entries(); e.hasMoreElements(); ) {
                    ZipEntry ze = e.nextElement();
                    String n = ze.getName();
                    if (n.startsWith("background") && (best == null || ze.getSize() > best.getSize())) best = ze;
                }
                if (best != null) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = 8;
                    try (InputStream in = zf.getInputStream(best)) {
                        Bitmap bmp = BitmapFactory.decodeStream(in, null, o);
                        if (bmp != null) c = ColorPick.dominant(bmp);
                    }
                }
            }
            return c;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Context currentApp() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            return (Context) at.getMethod("currentApplication").invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------------------------------------------------------------- Gboard 设置入口

    private static void hookSettingsEntry(ClassLoader cl) {
        final Class<?> group = XposedHelpers.findClassIfExists("androidx.preference.PreferenceGroup", cl);
        final Class<?> pref = XposedHelpers.findClassIfExists("androidx.preference.Preference", cl);
        if (group == null || pref == null) {
            XposedBridge.log(TAG + ": 设置入口：Preference 类未找到");
            Status.fail("accent_entry", "pref_class_not_found");
            return;
        }
        Method add = null;
        for (Method m : group.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("an") && p.length == 1 && p[0] == pref) add = m;
        }
        if (add == null) {
            XposedBridge.log(TAG + ": 设置入口：方法未找到");
            Status.fail("accent_entry", "pref_add_method_not_found");
            return;
        }
        Status.ok("accent_entry", "");
        final Method addF = add;
        XposedBridge.hookMethod(add, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object p = param.args[0];
                    if (p == null || !"settings_header_theme".equals(XposedHelpers.getObjectField(p, "r"))) return;
                    if (!Prefs.on(Prefs.ACCENT_ENTRY)) return;
                    Context ctx = (Context) XposedHelpers.getObjectField(p, "j");
                    Object entry = pref.getConstructor(Context.class).newInstance(ctx);
                    XposedHelpers.callMethod(entry, "P", "gboardtweaks_accent");
                    XposedHelpers.callMethod(entry, "V", (CharSequence) L10n.pick(
                            ctx, "Theme accent color", "主题强调色", "主題強調色", "テーマのアクセントカラー"));
                    XposedHelpers.callMethod(entry, "n", (CharSequence) summary(ctx));
                    Drawable icon = icon(p);
                    if (icon != null) XposedHelpers.callMethod(entry, "N", icon);
                    Intent it = new Intent().setClassName(Prefs.PKG, Prefs.PKG + ".AccentActivity")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    XposedHelpers.setObjectField(entry, "s", it);
                    addF.invoke(param.thisObject, entry);   // 紧跟在"主题"后面
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });
    }

    private static String toneName(Context ctx, int tone) {
        switch (Math.max(0, Math.min(2, tone))) {
            case 0: return L10n.pick(ctx, "Light", "浅色", "淺色", "明るい");
            case 1: return L10n.pick(ctx, "Medium", "中间色", "中間色", "標準");
            default: return L10n.pick(ctx, "Dark", "深色", "深色", "濃い");
        }
    }

    private static String summary(Context ctx) {
        switch (Prefs.str(Prefs.ACCENT_MODE, Prefs.MODE_OFF)) {
            case Prefs.MODE_WALLPAPER:
                return L10n.pick(ctx, "System", "跟随系统", "跟隨系統", "システム")
                        + " · " + toneName(ctx, Prefs.tone());
            case Prefs.MODE_IMAGE:
                return L10n.pick(ctx, "Theme image", "主题图片", "主題圖片", "テーマ画像")
                        + " · " + toneName(ctx, Prefs.tone());
            case Prefs.MODE_CUSTOM:
                return String.format("%s #%06X",
                        L10n.pick(ctx, "Custom", "自定义", "自訂", "カスタム"),
                        Prefs.color() & 0xFFFFFF);
            default:
                return L10n.pick(ctx, "Gboard default", "Gboard 默认", "Gboard 預設", "Gboard 標準");
        }
    }

    /** 借用"主题"那一项的图标，保持对齐 */
    private static Drawable icon(Object pref) {
        try {
            for (Method m : pref.getClass().getMethods()) {
                if (m.getParameterTypes().length == 0 && m.getReturnType() == Drawable.class) {
                    Object d = m.invoke(pref);
                    if (d instanceof Drawable) {
                        Drawable.ConstantState cs = ((Drawable) d).getConstantState();
                        return cs != null ? cs.newDrawable().mutate() : (Drawable) d;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
