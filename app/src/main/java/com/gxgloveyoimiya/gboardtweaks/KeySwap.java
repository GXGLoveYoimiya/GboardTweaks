package com.gxgloveyoimiya.gboardtweaks;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 拼音键盘上一个按键是数字时，底栏「。」键整个换成「.」：键帽、气泡、按下输出一起变，长按弹窗保持不变。
 * Gboard 自己在网址/邮箱输入框里也是把这个键换成「.」键（换 SoftKeyDef），这里照做：
 *  - hook SoftKeyView.s(SoftKeyDef, long)（给按键视图绑定定义），是中文「。」键就记下来，需要时换成「.」版本；
 *  - 状态变化时在主线程对记下的按键重新调 s(原定义, 原状态)，由上面的 hook 决定绑哪个版本。
 * 识别中文「。」键：按下输出「。」，且长按里有「……」（Gboard 只给中文的句号键合并这组长按标点）。
 */
final class KeySwap {
    private KeySwap() {}

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean afterDigit;
    private static boolean shown; // 主线程上当前应显示的状态

    /** 按键视图 -> 原「。」定义 */
    private static final Map<Object, Object> VIEWS = Collections.synchronizedMap(new WeakHashMap<>());
    /** 原定义 -> 「.」定义；以及反查 */
    private static final Map<Object, Object> DOT = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, Object> ORIG_OF_DOT = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * SoftKeyDef / ActionDef 的字段布局（字段名按构造参数顺序）。18.8.4 起 SoftKeyDef 去掉了 Compose、加了 10 个参数，
     * ActionDef 字段整体前移两位。ACT_IDX / LABEL_IDX / DESC_IDX 是构造参数里动作列表、文字列表、无障碍说明的位置。
     */
    private static final String[] DEF_OLD = {"e", "f", "g", "h", "i", "j", "k", "l", "m", "n"};
    private static final String[] DEF_NEW = {"d", "e", "f", "g", "h", "i", "j", "k", "l", "m",
            "n", "o", "p", "q", "r", "s", "t", "u", "v", "w"};
    private static final String[] ACT_OLD = {"e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p", "q", "r"};
    private static final String[] ACT_NEW = {"c", "d", "e", "f", "g", "h", "i", "j", "k", "l", "m", "n", "o", "p"};
    private static String[] defFields, actFields;
    private static int actIdx, labelIdx, descIdx;

    private static Method setDef;
    private static Field defH, actE, actF;
    private static Constructor<?> defCtor, actCtor, pvaCtor;
    private static Method listOf;

    static String install(ClassLoader cl) {
        Method mSetDef = null;
        try {
            Class<?> view = XposedHelpers.findClass("com.google.android.libraries.inputmethod.widgets.SoftKeyView", cl);
            Class<?> def = XposedHelpers.findClass("com.google.android.libraries.inputmethod.metadata.SoftKeyDef", cl);
            Class<?> act = XposedHelpers.findClass("com.google.android.libraries.inputmethod.metadata.ActionDef", cl);
            for (Method m : view.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().equals("s") && p.length == 2 && p[0] == def && p[1] == long.class) mSetDef = m;
            }
            for (Constructor<?> c : def.getDeclaredConstructors()) {
                int len = c.getParameterTypes().length;
                if (len == DEF_OLD.length || len == DEF_NEW.length) defCtor = c;
            }
            for (Constructor<?> c : act.getDeclaredConstructors()) if (c.getParameterTypes().length == 14) actCtor = c;
            boolean isNew = defCtor != null && defCtor.getParameterTypes().length == DEF_NEW.length;
            defFields = isNew ? DEF_NEW : DEF_OLD;
            actFields = isNew ? ACT_NEW : ACT_OLD;
            actIdx = isNew ? 2 : 3;
            labelIdx = actIdx + 1;
            descIdx = actIdx + 5;
            defH = def.getDeclaredField(defFields[actIdx]);
            defH.setAccessible(true);
            actE = act.getDeclaredField(actFields[0]);
            actF = act.getDeclaredField(actFields[1]);
            actE.setAccessible(true);
            actF.setAccessible(true);
            // 核对：字段类型要和构造参数对得上，否则说明布局又变了
            if (defCtor != null && actCtor != null && (defH.getType() != defCtor.getParameterTypes()[actIdx]
                    || actE.getType() != actCtor.getParameterTypes()[0] || actF.getType() != actCtor.getParameterTypes()[1])) {
                XposedBridge.log(Hook.TAG + ": KeySwap 字段类型不符");
                return "key_class_mismatch";
            }
            Class<?> list = defH.getType();
            for (Method m : list.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (Modifier.isStatic(m.getModifiers()) && m.getReturnType() == list && p.length == 1 && p[0] == Object[].class) {
                    if (listOf == null || m.getName().equals(isNew ? "p" : "q")) listOf = m;
                }
            }
            if (mSetDef == null || defCtor == null || actCtor == null || listOf == null) {
                XposedBridge.log(Hook.TAG + ": KeySwap 结构不符 s=" + mSetDef + " def=" + defCtor + " act=" + actCtor + " list=" + listOf);
                return "key_class_mismatch";
            }
            mSetDef.setAccessible(true);
            defCtor.setAccessible(true);
            actCtor.setAccessible(true);
            listOf.setAccessible(true);
        } catch (Throwable t) {
            XposedBridge.log(t);
            return "init_failed_short";
        }
        XposedBridge.hookMethod(mSetDef, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object v = param.thisObject;
                Object d = param.args[0];
                Object orig;
                if (d == null) {
                    VIEWS.remove(v);
                    return;
                }
                orig = ORIG_OF_DOT.get(d);
                if (orig == null) {
                    if (!isZhPeriod(d)) {
                        VIEWS.remove(v);
                        return;
                    }
                    orig = d;
                }
                VIEWS.put(v, orig);
                Object want = afterDigit ? dotOf(orig) : orig;
                if (want != null) param.args[0] = want;
            }
        });
        setDef = mSetDef;
        return null;
    }

    /** 拼音按键入口调用（解码线程）：上一个键是不是数字 */
    static void setAfterDigit(boolean v) {
        if (setDef == null || afterDigit == v) return;
        afterDigit = v;
        MAIN.post(KeySwap::refresh);
    }

    private static void refresh() {
        boolean want = afterDigit;
        if (want == shown) return;
        shown = want;
        List<Map.Entry<Object, Object>> es;
        synchronized (VIEWS) {
            es = new ArrayList<>(VIEWS.entrySet());
        }
        for (Map.Entry<Object, Object> e : es) {
            try {
                long st = XposedHelpers.getLongField(e.getKey(), "f");
                setDef.invoke(e.getKey(), e.getValue(), st);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }
    }

    private static boolean isZhPeriod(Object def) {
        try {
            boolean press = false, ellipsis = false;
            for (Object a : (Iterable<?>) defH.get(def)) {
                String act = String.valueOf(actE.get(a));
                for (Object k : (Iterable<?>) actF.get(a)) {
                    Object t = XposedHelpers.getObjectField(k, "e");
                    if ("PRESS".equals(act) && "。".equals(t)) press = true;
                    if ("……".equals(t)) ellipsis = true;
                }
            }
            return press && ellipsis;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object dotOf(Object orig) {
        Object d = DOT.get(orig);
        if (d != null) return d;
        try {
            List<Object> acts = new ArrayList<>();
            for (Object a : (Iterable<?>) defH.get(orig)) {
                if ("PRESS".equals(String.valueOf(actE.get(a)))) a = dotAction(a);
                acts.add(a);
            }
            Object[] f = fields(orig, defFields);
            f[actIdx] = list(acts.toArray());
            f[labelIdx] = list(new Object[]{"."});
            f[descIdx] = ".";
            d = defCtor.newInstance(f);
            DOT.put(orig, d);
            ORIG_OF_DOT.put(d, orig);
            return d;
        } catch (Throwable t) {
            XposedBridge.log(t);
            return null;
        }
    }

    private static Object dotAction(Object a) throws Throwable {
        Object[] f = fields(a, actFields);
        List<Object> keys = new ArrayList<>();
        for (Object k : (Iterable<?>) f[1]) {
            if (pvaCtor == null) {
                for (Constructor<?> c : k.getClass().getDeclaredConstructors()) {
                    Class<?>[] p = c.getParameterTypes();
                    if (p.length == 4 && p[0] == int.class && p[2] == Object.class && p[3] == int.class) pvaCtor = c;
                }
                if (pvaCtor == null) throw new NoSuchMethodException("KeyData 4-arg constructor not found");
                pvaCtor.setAccessible(true);
            }
            int g;
            try {
                g = XposedHelpers.getIntField(k, "g");
            } catch (Throwable t) {
                g = Integer.MAX_VALUE;
            }
            keys.add(pvaCtor.newInstance(XposedHelpers.getIntField(k, "c"), XposedHelpers.getObjectField(k, "d"), ".", g));
        }
        f[1] = list(keys.toArray());
        f[11] = list(new Object[]{"."});
        return actCtor.newInstance(f);
    }

    private static Object list(Object[] a) throws Throwable {
        return listOf.invoke(null, (Object) a);
    }

    private static Object[] fields(Object o, String... names) throws Throwable {
        Object[] r = new Object[names.length];
        for (int i = 0; i < names.length; i++) {
            Field f = o.getClass().getDeclaredField(names[i]);
            f.setAccessible(true);
            r[i] = f.get(o);
        }
        return r;
    }
}
