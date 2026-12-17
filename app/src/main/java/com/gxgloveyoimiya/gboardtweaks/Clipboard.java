package com.gxgloveyoimiya.gboardtweaks;

import android.content.Context;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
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
 * 列表结构和原版一致：[头a] 未固定... [头b] 固定... [头c] 其他...（z=false 时不带头）
 * 条目 fmy：d = _id，e = 时间(Instant)，e() = 类型位（1 固定，2 其他）。
 */
final class Clipboard {
    private static final String TAG = "GboardTweaks";
    static final int MAX_PINNED = 500;

    private static Method query;        // fof.j(Context, String, String[], String) -> List<fmy>
    private static Method delete;       // fof.h(Context, List<Long>)
    private static Method primaryTs;    // fok.a(Context) -> long 当前主剪贴板条目时间
    private static Method immutable;    // whe.o(Collection) -> ImmutableList
    private static Field itemId, itemTime;
    private static Method itemType;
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
        for (Method m : new Method[]{query, delete, primaryTs, immutable, itemType}) m.setAccessible(true);
        itemId.setAccessible(true);
        itemTime.setAccessible(true);

        // 1) 保留时长
        XposedBridge.hookMethod(retention, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                if (Prefs.on(Prefs.CLIP)) p.setResult(retentionMs());
            }
        });
        // 2) 新列表路径
        XposedBridge.hookMethod(build, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                if (!Prefs.on(Prefs.CLIP)) return;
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
                    if (!Prefs.on(Prefs.CLIP)) return;
                    try {
                        Context ctx = contextOf(p.thisObject);
                        if (ctx != null) p.setResult(new ArrayList<>(buildList(ctx, true)));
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
                    if (!Prefs.on(Prefs.CLIP)) return;
                    try {
                        Object c = XposedHelpers.getObjectField(p.thisObject, hCtx);
                        if (!(c instanceof Context)) return;
                        int left = cleanup((Context) c);
                        Object g = XposedHelpers.getObjectField(p.thisObject, hCount);
                        if (g instanceof AtomicInteger) ((AtomicInteger) g).set(left);
                        p.setResult(null);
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
        Status.check("clip_paste_top", pasteBump, pasteBump ? "" : "paste_method_not_found");
        Status.check("clip_retention", true, "");
        Status.check("clip_count", oldPath, oldPath ? "" : "old_list_path_not_found");
        Status.check("clip_cleanup", cleanup != null, cleanup != null ? "" : "cleanup_method_not_found");
        XposedBridge.log(TAG + ": 剪贴板挂钩完成（" + n[0] + "）");
        return true;
    }

    // ---------------------------------------------------------------- 设置

    /** 保留小时数，<= 0 表示永久 */
    static long retentionMs() {
        int h = Prefs.integer(Prefs.CLIP_HOURS, Prefs.DEFAULT_CLIP_HOURS);
        return h <= 0 ? Long.MAX_VALUE / 4 : h * 3600000L;
    }

    static int maxUnpinned() {
        return Math.max(1, Prefs.integer(Prefs.CLIP_MAX, Prefs.DEFAULT_CLIP_MAX));
    }

    // ---------------------------------------------------------------- 列表与清理

    @SuppressWarnings("unchecked")
    private static List<Object> all(Context ctx) throws Throwable {
        return (List<Object>) query.invoke(null, ctx, null, null, "timestamp DESC");
    }

    private static int type(Object item) throws Throwable {
        return (Integer) itemType.invoke(item);
    }

    private static long time(Object item) throws Throwable {
        Object t = itemTime.get(item);
        return t == null ? 0 : (Long) t.getClass().getMethod("toEpochMilli").invoke(t);
    }

    private static List<Object> buildList(Context ctx, boolean headers) throws Throwable {
        long minTs = System.currentTimeMillis() - retentionMs();
        int max = maxUnpinned();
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
                if (ts >= minTs && unpinned.size() < max) unpinned.add(it);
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
        long minTs = System.currentTimeMillis() - retentionMs();
        int max = maxUnpinned();
        long primary = (Long) primaryTs.invoke(null, ctx);
        List<Long> del = new ArrayList<>();
        int unpinned = 0, pinned = 0, total = 0;
        for (Object it : all(ctx)) {
            int t = type(it);
            long ts = time(it);
            long id = itemId.getLong(it);
            if ((t & 1) != 0) {
                if (++pinned > MAX_PINNED) del.add(id);
                else total++;
            } else if ((t & 2) == 0) {
                boolean keep = ts == primary || (ts >= minTs && unpinned < max);
                if (keep) {
                    if (ts != primary) unpinned++;
                    total++;
                } else {
                    del.add(id);
                }
            } else {
                total++;
            }
        }
        if (!del.isEmpty()) delete.invoke(null, ctx, del);
        return total;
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
