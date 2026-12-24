package com.gxgloveyoimiya.gboardtweaks;

import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 剪贴板：保留更久、保存更多。
 *
 * Gboard 原逻辑（18.6.3，ClipboardContentProviderUtils = fof，ClipboardDataHandler = fok；18.8.4 起名字不同，见 NAMES）：
 *  - fof.a(Context)：未固定条目的保留时长，默认 1 小时；过期的会被 fok.g() 从数据库删掉；
 *  - fof.k(Context, boolean) 和旧路径 fnb.call()：生成剪贴板列表，未固定条目只显示最近 5 次复制，
 *    并且把"最老的显示条目时间"记成水位线，比它更老的以后永远不再显示；固定条目最多 100；
 *  - fok.g()：清理过期的未固定条目，固定条目超过 100 删掉最老的。
 * 本模块：
 *  - fof.a 返回用户设置的保留时长（可选永久）；
 *  - 两条列表路径都换成自己的实现：忽略水位线，未固定条目按用户设置的条数显示，固定条目最多 500；
 *  - fok.g 换成自己的清理：按保留时长和条数删除未固定条目；固定条目超过 500 才删最老的。
 *
 * 上限分三组：全部（默认）、图片、照片。图片和照片各有开关，开了才从上一级分出来单独计数，见 Limits。
 *
 * 列表结构和原版一致：[头a] 未固定... [头b] 固定... [头c] 其他...（z=false 时不带头）
 * 条目 fmy：d = _id，e = 时间(Instant)，e() = 类型位（1 固定，2 其他）。
 */
final class Clipboard {
    private static final String TAG = "GboardTweaks";
    static final int MAX_PINNED = 500;
    private static final long FOREVER = Long.MAX_VALUE / 4;
    private static Boolean marked;      // 已写入的标记状态，避免每次都碰文件

    private static Method query;        // fof.j(Context, String, String[], String) -> List<fmy>
    private static Method delete;       // fof.h(Context, List<Long>)
    private static Method primaryTs;    // fok.a(Context) -> long 当前主剪贴板条目时间
    private static Method immutable;    // whe.o(Collection) -> ImmutableList
    private static Field itemId, itemTime;
    private static Method itemType;
    private static Method itemUri;      // 条目的图片地址，文字条目为空
    private static Object headA, headB, headC;

    private Clipboard() {
    }

    /**
     * 各版本 Gboard 的混淆名。顺序：工具类、数据处理类、条目类、不可变列表类、列表工厂方法、旧列表路径 Callable、
     * 数据处理类的 Context 字段、计数字段、清理方法、剪贴板面板的粘贴方法、面板的 Context 字段。
     * 同一个短名在别的版本里可能是另一个类，所以整组一起试：按结构核对不通过就换下一组。
     */
    private static final String[][] NAMES = {
            // 18.6.x
            {"fof", "fok", "fmy", "whe", "o", "fnb", "c", "g", "g", "C", "z"},
            // 18.8.4
            {"fsi", "fsn", "frb", "wyz", "n", "fre", "b", "f", "h", "D", "y"},
    };
    private static String hCtx, hCount, kbCtx;

    static void setup(ClassLoader cl) throws Throwable {
        Throwable last = null;
        for (String[] n : NAMES) {
            try {
                if (setup(cl, n)) return;
            } catch (NoSuchFieldException | NoSuchMethodException e) {
                last = e; // 这组名字对不上，试下一组
            }
        }
        if (last != null) throw last;
        Status.fail("clip", "class_not_found_incompat");
    }

    /** 返回 false 表示这组类名不存在；结构不符抛 NoSuch*Exception。 */
    private static boolean setup(ClassLoader cl, String[] n) throws Throwable {
        Class<?> fof = XposedHelpers.findClassIfExists(n[0], cl);
        Class<?> fok = XposedHelpers.findClassIfExists(n[1], cl);
        Class<?> fmy = XposedHelpers.findClassIfExists(n[2], cl);
        Class<?> whe = XposedHelpers.findClassIfExists(n[3], cl);
        Class<?> fnb = XposedHelpers.findClassIfExists(n[5], cl);
        if (fof == null || fok == null || fmy == null || whe == null) return false;
        // 先核对结构（条目类的 _id 字段必须是 long），再装钩子：不会装一半
        Field idCheck = fmy.getDeclaredField("d");
        if (idCheck.getType() != long.class) throw new NoSuchFieldException(n[2] + ".d");
        Method retention = null, build = null;
        query = null;
        delete = null;
        primaryTs = null;
        immutable = null;
        for (Method m : fof.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (!Modifier.isStatic(m.getModifiers())) continue;
            if (m.getName().equals("a") && p.length == 1 && p[0] == Context.class && m.getReturnType() == long.class) retention = m;
            if (m.getName().equals("k") && p.length == 2 && p[0] == Context.class && p[1] == boolean.class) build = m;
            if (m.getName().equals("j") && p.length == 4 && p[0] == Context.class) query = m;
            if (m.getName().equals("h") && p.length == 2 && p[0] == Context.class && p[1] == List.class) delete = m;
        }
        for (Method m : fok.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("a") && Modifier.isStatic(m.getModifiers()) && p.length == 1 && p[0] == Context.class && m.getReturnType() == long.class) primaryTs = m;
        }
        for (Method m : whe.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals(n[4]) && Modifier.isStatic(m.getModifiers()) && p.length == 1 && p[0] == java.util.Collection.class) immutable = m;
        }
        itemId = fmy.getDeclaredField("d");
        itemTime = fmy.getDeclaredField("e");
        itemType = fmy.getDeclaredMethod("e");
        itemUri = fmy.getDeclaredMethod("j");
        if (itemUri.getReturnType() != String.class) throw new NoSuchMethodException(n[2] + ".j");
        Field fa = fmy.getDeclaredField("a");
        Field fb = fmy.getDeclaredField("b");
        Field fc = fmy.getDeclaredField("c");
        fa.setAccessible(true);
        fb.setAccessible(true);
        fc.setAccessible(true);
        headA = fa.get(null);
        headB = fb.get(null);
        headC = fc.get(null);
        if (retention == null || build == null || query == null || delete == null || primaryTs == null || immutable == null) {
            throw new NoSuchMethodException("clipboard methods (" + n[0] + ")");
        }
        hCtx = n[6];
        hCount = n[7];
        kbCtx = n[10];
        for (Method m : new Method[]{query, delete, primaryTs, immutable, itemType, itemUri}) m.setAccessible(true);
        itemId.setAccessible(true);
        itemTime.setAccessible(true);

        // 1) 保留时长
        XposedBridge.hookMethod(retention, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                Context ctx = (Context) p.args[0];
                if (!enabled(ctx)) return;
                p.setResult(Prefs.known() ? longestMs() : FOREVER);
            }
        });
        // 2) 新列表路径
        XposedBridge.hookMethod(build, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                if (!enabled((Context) p.args[0])) return;
                try {
                    p.setResult(immutable.invoke(null, buildList((Context) p.args[0], (Boolean) p.args[1])));
                } catch (Throwable t) {
                    XposedBridge.log(t);   // 出错就走原逻辑
                }
            }
        });
        // 3) 旧列表路径：fnb 是提交到后台线程的 Callable，里面捕获了 fnc（字段 b 是 Context）
        boolean oldPath = false;
        if (fnb != null && Callable.class.isAssignableFrom(fnb)) {
            XposedHelpers.findAndHookMethod(fnb, "call", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        Context ctx = contextOf(p.thisObject);
                        if (ctx != null && enabled(ctx)) p.setResult(new ArrayList<>(buildList(ctx, true)));
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
            oldPath = true;
        }
        // 4) 清理
        Method cleanup = null;
        for (Method m : fok.getDeclaredMethods()) {
            if (m.getName().equals(n[8]) && m.getParameterTypes().length == 0 && m.getReturnType() == void.class
                    && !Modifier.isStatic(m.getModifiers())) cleanup = m;
        }
        if (cleanup != null) {
            XposedBridge.hookMethod(cleanup, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        Object c = XposedHelpers.getObjectField(p.thisObject, hCtx);
                        if (!(c instanceof Context) || !enabled((Context) c)) return;
                        p.setResult(null);              // 先拦下原版清理：下面出错也不能让它按 1 小时删
                        if (!Prefs.known()) return;     // 读不到设置，这次什么都不删
                        int left = cleanup((Context) c);
                        Object g = XposedHelpers.getObjectField(p.thisObject, hCount);
                        if (g instanceof AtomicInteger) ((AtomicInteger) g).set(left);
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
        }
        // 5) 从剪贴板面板点一条粘贴后，把它的时间改成现在：下次打开面板排到（所在分区的）最上面
        boolean pasteBump = false;
        Class<?> ck = XposedHelpers.findClassIfExists("com.google.android.apps.inputmethod.libs.clipboard.ClipboardKeyboard", cl);
        Method uriOf = null;
        for (Method m : fof.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("d") && Modifier.isStatic(m.getModifiers()) && p.length == 3
                    && p[0] == Context.class && p[1] == int.class && p[2] == long.class) uriOf = m;
        }
        if (ck != null && uriOf != null) {
            final Method clipUri = uriOf;
            clipUri.setAccessible(true);
            try {
                XposedHelpers.findAndHookMethod(ck, n[9], fmy, boolean.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                        if (!Prefs.on(Prefs.CLIP_PASTE_TOP)) return;
                        try {
                            Object c = XposedHelpers.getObjectField(p.thisObject, kbCtx);
                            if (!(c instanceof Context)) return;
                            final Context ctx = (Context) c;
                            if (p.args[0] == null) return;
                            final long id = itemId.getLong(p.args[0]);
                            if (id <= 0) return;
                            new Thread(() -> {
                                try {
                                    android.content.ContentValues cv = new android.content.ContentValues();
                                    cv.put("timestamp", System.currentTimeMillis());
                                    ctx.getContentResolver().update((android.net.Uri) clipUri.invoke(null, ctx, 1, id), cv, null, null);
                                } catch (Throwable t) {
                                    XposedBridge.log(t);
                                }
                            }, "gbtweaks-clip-bump").start();
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                    }
                });
                pasteBump = true;
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
        setupImages(fof, fok, fmy, uriOf);
        Status.check("clip_paste_top", pasteBump, pasteBump ? "" : "paste_method_not_found");
        Status.check("clip_retention", true, "");
        Status.check("clip_count", oldPath, oldPath ? "" : "old_list_path_not_found");
        Status.check("clip_cleanup", cleanup != null, cleanup != null ? "" : "cleanup_method_not_found");
        XposedBridge.log(TAG + ": 剪贴板挂钩完成（" + n[0] + "）");
        return true;
    }

    // ---------------------------------------------------------------- 照片与截图

    /** 照片和其他目录的截图：数据处理类一创建就开始监听相册，放入时走 Gboard 自己放截图的方法 */
    private static void setupImages(Class<?> fof, Class<?> fok, Class<?> fmy, final Method uriOf) {
        Method from = null, add = null;
        for (Method m : fof.getDeclaredMethods()) {     // fof.e(Context, Cursor) -> fmy
            Class<?>[] p = m.getParameterTypes();
            if (Modifier.isStatic(m.getModifiers()) && m.getReturnType() == fmy && p.length == 2
                    && p[0] == Context.class && p[1] == Cursor.class) from = m;
        }
        for (Method m : fok.getDeclaredMethods()) {     // fok.h(fmy)，18.8.4 里是 fsn.j(frb)
            Class<?>[] p = m.getParameterTypes();
            if (!Modifier.isStatic(m.getModifiers()) && m.getReturnType() == void.class && p.length == 1 && p[0] == fmy) add = m;
        }
        if (from == null || add == null || uriOf == null) {
            Status.fail("clip_images", from == null ? "item_builder_not_found" : add == null ? "add_method_not_found" : "uri_method_not_found");
            return;
        }
        final Method fromCursor = from, addItem = add;
        fromCursor.setAccessible(true);
        addItem.setAccessible(true);
        uriOf.setAccessible(true);
        XposedBridge.hookAllConstructors(fok, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                handler = p.thisObject;
                startImages(fromCursor, addItem, uriOf, 0);
            }
        });
        Status.ok("clip_images", "");
    }

    private static volatile Object handler;     // 当前的数据处理对象

    /** 数据处理对象的 Context 在构造之后才赋值，等到有了再开始 */
    private static void startImages(Method fromCursor, Method addItem, Method uriOf, int tries) {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                Object c = XposedHelpers.getObjectField(handler, hCtx);
                if (!(c instanceof Context)) {
                    if (tries < 20) startImages(fromCursor, addItem, uriOf, tries + 1);
                    return;
                }
                ClipImages.start((Context) c, new ClipImages.Sink() {
                    @Override
                    public void add(Uri uri, long time) throws Throwable {
                        Object h = handler;
                        Object ctx = XposedHelpers.getObjectField(h, hCtx);
                        if (!(ctx instanceof Context)) return;
                        MatrixCursor row = new MatrixCursor(new String[]{"_id", "text", "html_text", "timestamp",
                                "item_type", "entity_type", "uri", "sensitive"});
                        row.addRow(new Object[]{time, null, null, time, 0, 0, uri.toString(), 0});
                        row.moveToFirst();
                        Object item = fromCursor.invoke(null, ctx, row);
                        if (item != null) addItem.invoke(h, item);
                    }

                    @Override
                    public void remove(Context ctx, String uri) throws Throwable {
                        ctx.getContentResolver().delete((Uri) uriOf.invoke(null, ctx, 2, -1L), "uri = ?", new String[]{uri});
                    }

                    @Override
                    public Set<String> uris(Context ctx) throws Throwable {
                        return Clipboard.uris(ctx);
                    }
                });
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }, 3000);
    }

    // ---------------------------------------------------------------- 设置

    /** 保留小时数换成毫秒，<= 0 表示永久 */
    private static long ms(int hours) {
        return hours <= 0 ? FOREVER : hours * 3600000L;
    }

    /** 各组里最长的保留时长 */
    private static long longestMs() {
        long a = 0;
        for (long k : new Limits(null).keep) a = Math.max(a, k);
        return a;
    }

    /** 未固定条目的上限，边数边判断；条目要按时间从新到旧传进来 */
    private static final class Limits {
        private static final int ALL = 0, IMAGE = 1, PHOTO = 2;
        final long[] keep = new long[3];
        private final int[] max = new int[3], used = new int[3];
        private final boolean image = Prefs.on(Prefs.CLIP_IMG);
        private final boolean photo = Prefs.on(Prefs.CLIP_PHOTO) && Prefs.on(Prefs.CLIP_PHOTO_LIMIT);
        private final Map<String, ?> added;
        private final long now = System.currentTimeMillis();

        /** ctx 传 null 时只能看 keep */
        Limits(Context ctx) {
            int h = Prefs.integer(Prefs.CLIP_HOURS, Prefs.DEFAULT_CLIP_HOURS), m = Prefs.integer(Prefs.CLIP_MAX, Prefs.DEFAULT_CLIP_MAX);
            set(ALL, h, m);
            if (image) {
                h = Prefs.integer(Prefs.CLIP_IMG_HOURS, h);
                m = Prefs.integer(Prefs.CLIP_IMG_MAX, m);
            }
            set(IMAGE, h, m);
            if (photo) {
                h = Prefs.integer(Prefs.CLIP_PHOTO_HOURS, h);
                m = Prefs.integer(Prefs.CLIP_PHOTO_MAX, m);
            }
            set(PHOTO, h, m);
            added = photo && ctx != null ? ClipImages.added(ctx) : null;
        }

        private void set(int group, int hours, int count) {
            keep[group] = ms(hours);
            max[group] = Math.max(1, count);
        }

        private int group(Object item) throws Throwable {
            if (!image && !photo) return ALL;
            String uri = uri(item);
            if (uri.isEmpty()) return ALL;
            if (photo && ClipImages.isPhoto(added, uri)) return PHOTO;
            return image ? IMAGE : ALL;
        }

        /** 这一条在不在上限以内；在就算进去 */
        boolean take(Object item, long ts) throws Throwable {
            int g = group(item);
            if (ts < now - keep[g] || used[g] >= max[g]) return false;
            used[g]++;
            return true;
        }
    }

    /**
     * 剪贴板增强是否开启。读到设置时按设置，并在 Gboard 的数据目录留个标记；
     * 读不到设置时看标记，免得误当成关闭、让原版清理删掉 1 小时前的记录。
     */
    private static synchronized boolean enabled(Context ctx) {
        File mark = new File(ctx.getApplicationInfo().dataDir, "files/gboardtweaks_clip_on");
        if (!Prefs.known()) return mark.exists();
        boolean on = Prefs.on(Prefs.CLIP);
        if (marked == null || marked != on) {
            try {
                if (on ? (mark.exists() || mark.createNewFile()) : (!mark.exists() || mark.delete())) marked = on;
            } catch (java.io.IOException e) {
                XposedBridge.log(e);
            }
        }
        return on;
    }

    // ---------------------------------------------------------------- 列表与清理

    @SuppressWarnings("unchecked")
    private static List<Object> all(Context ctx) throws Throwable {
        return (List<Object>) query.invoke(null, ctx, null, null, "timestamp DESC");
    }

    private static int type(Object item) throws Throwable {
        return (Integer) itemType.invoke(item);
    }

    private static String uri(Object item) throws Throwable {
        Object u = itemUri.invoke(item);
        return u == null ? "" : (String) u;
    }

    private static Set<String> uris(Context ctx) throws Throwable {
        Set<String> out = new HashSet<>();
        for (Object it : all(ctx)) out.add(uri(it));
        return out;
    }

    private static long time(Object item) throws Throwable {
        Object t = itemTime.get(item);
        return t == null ? 0 : (Long) t.getClass().getMethod("toEpochMilli").invoke(t);
    }

    private static List<Object> buildList(Context ctx, boolean headers) throws Throwable {
        Limits limits = new Limits(ctx);
        long primary = (Long) primaryTs.invoke(null, ctx);
        List<Object> unpinned = new ArrayList<>(), pinned = new ArrayList<>(), other = new ArrayList<>();
        Object primaryItem = null;
        for (Object it : all(ctx)) {
            int t = type(it);
            long ts = time(it);
            if ((t & 1) != 0) {
                if (pinned.size() < MAX_PINNED) pinned.add(it);
            } else if ((t & 2) != 0) {
                other.add(it);
            } else {
                if (limits.take(it, ts)) unpinned.add(it);
                else if (ts == primary && primaryItem == null) primaryItem = it;
            }
        }
        // 当前主剪贴板条目即使超出范围也显示（和原版一致）
        if (primaryItem != null && primary > 0) unpinned.add(primaryItem);
        List<Object> out = new ArrayList<>();
        if (headers) out.add(headA);
        out.addAll(unpinned);
        if (headers) out.add(headB);
        out.addAll(pinned);
        if (headers) out.add(headC);
        out.addAll(other);
        return out;
    }

    /** 按保留时长和条数删除未固定条目，固定条目超过 MAX_PINNED 删最老的；返回剩余条数 */
    private static int cleanup(Context ctx) throws Throwable {
        Limits limits = new Limits(ctx);
        long primary = (Long) primaryTs.invoke(null, ctx);
        List<Long> del = new ArrayList<>();
        Set<String> files = new HashSet<>();
        int pinned = 0, total = 0;
        for (Object it : all(ctx)) {
            int t = type(it);
            long ts = time(it);
            long id = itemId.getLong(it);
            if ((t & 1) != 0) {
                if (++pinned > MAX_PINNED) {
                    del.add(id);
                    files.add(uri(it));
                } else {
                    total++;
                }
            } else if ((t & 2) == 0) {
                if (ts == primary || limits.take(it, ts)) {
                    total++;
                } else {
                    del.add(id);
                    files.add(uri(it));
                }
            } else {
                total++;
            }
        }
        if (!del.isEmpty()) {
            delete.invoke(null, ctx, del);
            files.removeAll(uris(ctx));     // 没删成功、或别的条目还在用的不动
            for (String u : files) deleteFile(ctx, u);
        }
        return total;
    }

    /** 复制的图片在 Gboard 目录里存了一份（files/clipboard_image/时间.扩展名），条目删掉后一起删；相册里的图不碰 */
    private static void deleteFile(Context ctx, String uri) {
        if (!uri.startsWith("content://" + ctx.getPackageName() + ".fileprovider/")) return;
        String name = uri.substring(uri.lastIndexOf('/') + 1);
        if (!name.matches("\\d+\\.[a-z]+")) return;
        File f = new File(new File(ctx.getApplicationContext().getFilesDir(), "clipboard_image"), name);
        if (f.exists() && !f.delete()) XposedBridge.log(TAG + ": 过期的剪贴板图片没有删掉");
    }

    private static Context contextOf(Object callable) {
        for (Field f : callable.getClass().getDeclaredFields()) {
            try {
                f.setAccessible(true);
                Object v = f.get(callable);
                if (v == null) continue;
                Object c = XposedHelpers.getObjectField(v, "b");
                if (c instanceof Context) return (Context) c;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
