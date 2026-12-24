package com.gxgloveyoimiya.gboardtweaks;

import android.util.Log;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Gboard 简体拼音 26 键：输入串里含大写字母时，
 *   - 候选栏第一个固定是"你敲的原样"（如 DUFG），并默认高亮；
 *   - 其余引擎候选只保留字母与输入完全一致的（如 "你好A"），英文联想（THE、DUCT…）全部过滤；
 *   - 点原样候选 / 按空格 = 原样上屏。
 * 全小写输入时完全不干预（照常出中文和英文候选）。
 *
 * 挂钩点（这些类名在 Gboard 中未混淆，方法名为混淆名，按签名校验）：
 *   AbstractHmmDecodeProcessor.au(CharSequence)       组字串更新 -> 记录"你敲了什么"
 *   AbstractHmmChineseDecodeProcessor.B()             候选迭代器 -> 包一层过滤 + 插入原样候选
 *   AbstractHmmChineseDecodeProcessor.Z(候选,boolean)  选中候选 -> 原样候选由本模块上屏
 *   AbstractHmmChineseDecodeProcessor.ab(String)      空格确认 -> 原样上屏
 *   AbstractHmmDecodeProcessor.aD(String,int,boolean) 上屏文本并清空组字（本模块调用）
 */
public class Hook implements IXposedHookLoadPackage {
    static final String TAG = "GboardTweaks";
    private static final String HMM = "com.google.android.apps.inputmethod.libs.hmm.AbstractHmmDecodeProcessor";
    private static final String CHN = "com.google.android.apps.inputmethod.libs.chinese.ime.hmm.AbstractHmmChineseDecodeProcessor";
    private static final String QWERTY = "com.google.android.apps.inputmethod.libs.pinyin.HmmPinyinQwertyDecodeProcessor";
    static final boolean DEBUG = false;

    static volatile String composing = "";
    static Class<?> qwerty;
    /** 繁体拼音处理器（zh-hant），可能不存在 */
    static Class<?> trad;
    private static final String TRAD = "com.google.android.apps.inputmethod.libs.zhuyin.PinyinHmmDecodeProcessor";

    /** 简体拼音 26 键 或 繁体拼音 */
    static boolean isTarget(Object o) {
        return (qwerty != null && qwerty.isInstance(o)) || (trad != null && trad.isInstance(o));
    }
    static Field candText;          // 候选.a  文字
    static Constructor<?> candCtor; // 候选(Builder)
    static Class<?> builderCls;
    static Object rawType;          // 候选类型枚举 RAW
    static Method commit;           // aD(String,int,boolean)
    /** 最近生成的原样候选 */
    static volatile Object lastLiteral;

    static void log(String s) {
        if (DEBUG) Log.i(TAG, s);
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) throws Throwable {
        if (!"com.google.android.inputmethod.latin".equals(lp.packageName)) return;
        ClassLoader cl = lp.classLoader;
        Status.hookWrite(lp.processName);
        try {
            Clipboard.setup(cl);
        } catch (Throwable t) {
            Status.fail("clip", "init_failed|" + t.getClass().getSimpleName());
            XposedBridge.log(TAG + ": 剪贴板初始化失败");
            XposedBridge.log(t);
        }
        try {
            ThemeAccent.setup(cl);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": 主题强调色初始化失败");
            XposedBridge.log(t);
        }
        try {
            FlickHints.setup(cl);
        } catch (Throwable t) {
            Status.fail("ja_flick", "init_failed|" + t.getClass().getSimpleName());
            XposedBridge.log(TAG + ": 12 键划向提示初始化失败");
            XposedBridge.log(t);
        }
        try {
            BlindMode.setup(cl);
        } catch (Throwable t) {
            Status.fail("blind", "init_failed|" + t.getClass().getSimpleName());
            XposedBridge.log(TAG + ": 盲打模式初始化失败");
            XposedBridge.log(t);
        }
        try {
            KeyboardHeight.setup(cl);   // 要在 BlindMode 之后，共用它找到的字段
        } catch (Throwable t) {
            Status.fail("kb_height", "init_failed|" + t.getClass().getSimpleName());
            XposedBridge.log(TAG + ": 键盘高度初始化失败");
            XposedBridge.log(t);
        }
        try {
            NineKeyDigits.setup(cl);
        } catch (Throwable t) {
            Status.fail("nine_digits", "init_failed|" + t.getClass().getSimpleName());
            XposedBridge.log(TAG + ": 九键数字位置初始化失败");
            XposedBridge.log(t);
        }
        try {
            SettingsEntry.setup(cl);
        } catch (Throwable t) {
            Status.fail("gboard_entry", "init_failed|" + t.getClass().getSimpleName());
            XposedBridge.log(TAG + ": Gboard 设置入口初始化失败");
            XposedBridge.log(t);
        }
        try {
            JapaneseHalfWidth.setup(cl);
        } catch (Throwable t) {
            Status.fail("ja_halfwidth", "init_failed|" + t.getClass().getSimpleName());
            XposedBridge.log(TAG + ": 日文半角功能初始化失败");
            XposedBridge.log(t);
        }
        Class<?> hmm = XposedHelpers.findClassIfExists(HMM, cl);
        Class<?> chn = XposedHelpers.findClassIfExists(CHN, cl);
        qwerty = XposedHelpers.findClassIfExists(QWERTY, cl);
        trad = XposedHelpers.findClassIfExists(TRAD, cl);
        if (hmm == null || chn == null || qwerty == null) {
            XposedBridge.log(TAG + ": 拼音处理器类未找到，Gboard 版本不兼容");
            Status.fail("py_caps_filter", "pinyin_proc_not_found");
            return;
        }
        try {
            setup(hmm, chn);
        } catch (Throwable t) {
            Status.fail("py_caps_filter", "init_failed|" + t.getClass().getSimpleName());
            XposedBridge.log(TAG + ": 初始化失败，Gboard 版本可能不兼容");
            XposedBridge.log(t);
        }
    }

    private static void setup(Class<?> hmm, Class<?> chn) throws Throwable {
        Method au = null, b = null, z = null, ab = null;
        for (Method m : hmm.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("au") && p.length == 1 && p[0] == CharSequence.class && m.getReturnType() == void.class) au = m;
            if (m.getName().equals("aD") && p.length == 3 && p[0] == String.class && p[1] == int.class && p[2] == boolean.class) commit = m;
        }
        for (Method m : chn.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("B") && p.length == 0 && m.getReturnType() == Iterator.class) b = m;
            if (m.getName().equals("Z") && p.length == 2 && p[1] == boolean.class && m.getReturnType() == boolean.class) z = m;
            if (m.getName().equals("ab") && p.length == 1 && p[0] == String.class && m.getReturnType() == boolean.class) ab = m;
        }
        if (au == null || b == null || z == null || ab == null || commit == null) {
            XposedBridge.log(TAG + ": 方法未找到 au=" + au + " B=" + b + " Z=" + z + " ab=" + ab + " aD=" + commit);
            Status.fail("py_caps_filter", "internal_method_not_found");
            return;
        }
        commit.setAccessible(true);
        // 候选类 = Z 的第一个参数；Builder = 候选单参构造函数的参数；类型枚举 = 候选.e
        Class<?> cand = z.getParameterTypes()[0];
        candText = cand.getDeclaredField("a");
        candText.setAccessible(true);
        for (Constructor<?> c : cand.getDeclaredConstructors()) {
            if (c.getParameterTypes().length == 1) {
                candCtor = c;
                builderCls = c.getParameterTypes()[0];
            }
        }
        Class<?> typeCls = cand.getDeclaredField("e").getType();
        Object[] consts = typeCls.getEnumConstants();
        if (consts != null) {
            for (Object o : consts) {
                if ("RAW".equals(((Enum<?>) o).name())) rawType = o;
            }
        }
        if (candCtor == null || rawType == null) {
            XposedBridge.log(TAG + ": 候选类结构不符");
            Status.fail("py_caps_filter", "cand_class_mismatch");
            return;
        }
        candCtor.setAccessible(true);

        XposedBridge.hookMethod(au, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!isTarget(param.thisObject)) return;
                CharSequence cs = (CharSequence) param.args[0];
                composing = cs == null ? "" : cs.toString();
                // 含大写时，去掉 Gboard 按拼音音节插入的空格/撇号：
                //  - 简体：换成纯文本，整段颜色统一（简体本来就没有强调色，只有深浅不一的分段色）
                //  - 繁体：保留原有样式（繁体特有的"当前转换段"强调色），只删分隔字符，样式随文字自动收缩
                if (cs != null && hasUpper(composing) && Prefs.pinyin(param.thisObject, "caps_preview")) {
                    if (trad != null && trad.isInstance(param.thisObject)) {
                        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(cs);
                        for (int i = sb.length() - 1; i >= 0; i--) {
                            char c = sb.charAt(i);
                            if (c == ' ' || c == '\'' || c == ' ') sb.delete(i, i + 1);
                        }
                        param.args[0] = sb;
                    } else {
                        param.args[0] = literalOf(composing);
                    }
                }
            }
        });
        // 时间候选：记录 Gboard 取第几批候选（见 TimeCands.PinyinIter）
        int timeBatch = 0;
        for (Method m : hmm.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("aA") && p.length == 1 && p[0] == int.class && m.getReturnType() == boolean.class) {
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        TimeCands.batch++;
                    }
                });
                timeBatch++;
            }
        }
        Status.check("py_time", timeBatch > 0, timeBatch > 0 ? "" : "batch_method_not_found");
        XposedBridge.hookMethod(b, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!isTarget(param.thisObject)) return;
                Object r = param.getResult();
                if (!(r instanceof Iterator)) return;
                if (Prefs.pinyin(param.thisObject, "caps_filter")) r = new Filter((Iterator<?>) r);
                if (Prefs.pinyin(param.thisObject, "time")) {
                    r = new TimeCands.PinyinIter((Iterator<?>) r, trad != null && trad.isInstance(param.thisObject));
                }
                param.setResult(r);
            }
        });
        XposedBridge.hookMethod(z, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                Object c = param.args[0];
                if (c == null || (c != lastLiteral && !TimeCands.isOurs(c)) || !isTarget(param.thisObject)) return;
                if ((Boolean) param.args[1]) {
                    String t = String.valueOf(candText.get(c));
                    log("select literal -> " + t);
                    commitText(param.thisObject, t);
                }
                param.setResult(true);
            }
        });
        PunctCalc.install(hmm, chn, cand);
        XposedBridge.hookMethod(ab, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                if (!"SPACE".equals(param.args[0]) || !isTarget(param.thisObject) || !Prefs.pinyin(param.thisObject, "caps_filter")) return;
                if (!hasUpper(composing)) return;
                String t = literalOf(composing);
                if (t.isEmpty()) return;
                log("space literal -> " + t);
                commitText(param.thisObject, t);
                param.setResult(true);
            }
        });
        // 点符号 / 回车 / 离开输入框时，Gboard 会先把组字串按引擎默认候选（带分段空格）上屏。
        // 含大写时改为原样上屏：H(原因) 管符号等，aR("ENTER") 管回车。选中候选的 SELECT_CANDIDATE 不拦截。
        XC_MethodHook finish = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                Object reason = param.args[0];
                if ("SELECT_CANDIDATE".equals(reason) || !isTarget(param.thisObject) || !Prefs.pinyin(param.thisObject, "caps_commit")) return;
                if (!hasUpper(composing)) return;
                String t = literalOf(composing);
                if (t.isEmpty()) return;
                log(reason + " literal -> " + t);
                commitText(param.thisObject, t);
                Class<?> rt = ((Method) param.method).getReturnType();
                param.setResult(rt == boolean.class ? Boolean.TRUE : null);
            }
        };
        int fin = 0;
        for (Method m : chn.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 1 || p[0] != String.class) continue;
            if ((m.getName().equals("H") && m.getReturnType() == void.class)
                    || (m.getName().equals("aR") && m.getReturnType() == boolean.class)) {
                XposedBridge.hookMethod(m, finish);
                fin++;
            }
        }
        // 大写组字中点数字：让数字也交给引擎、进入预览（原逻辑只收字母，数字会被当符号直接上屏）
        int dig = 0;
        java.util.ArrayList<Method> nMethods = new java.util.ArrayList<>();
        Class<?> pinyinAbs = qwerty.getSuperclass();
        if (pinyinAbs != null) java.util.Collections.addAll(nMethods, pinyinAbs.getDeclaredMethods());
        if (trad != null) java.util.Collections.addAll(nMethods, trad.getDeclaredMethods());
        {
            for (Method m : nMethods) {
                if (!m.getName().equals("n") || m.getReturnType() != boolean.class
                        || m.getParameterTypes().length != 1 || Modifier.isStatic(m.getModifiers())) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!isTarget(param.thisObject) || !hasUpper(composing) || !Prefs.pinyin(param.thisObject, "caps_digits")) return;
                        String k = keyText(param.args[0]);
                        if (k != null && k.length() == 1 && k.charAt(0) >= '0' && k.charAt(0) <= '9') {
                            log("digit into composing: " + k);
                            param.setResult(true);
                        }
                    }
                });
                dig++;
            }
        }
        // 繁体拼音：按键入口 o(按键事件) 里写死了"只有字母进引擎"，数字要在这里拦截：
        // 大写组字中点数字 -> 和字母一样走 D() + U(事件) 进入组字
        int tdig = 0;
        if (trad != null) {
            Method mD = null, mU = null;
            for (Method m : chn.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().equals("D") && p.length == 0 && m.getReturnType() == void.class) mD = m;
                if (m.getName().equals("U") && p.length == 1 && m.getReturnType() == boolean.class) mU = m;
            }
            if (mD != null && mU != null) {
                mD.setAccessible(true);
                mU.setAccessible(true);
                final Method fD = mD, fU = mU;
                for (Method m : trad.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (!m.getName().equals("o") || p.length != 1 || p[0] != fU.getParameterTypes()[0]
                            || m.getReturnType() != boolean.class) continue;
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                            if (!hasUpper(composing) || !Prefs.on(Prefs.TRAD_CAPS_DIGITS)) return;
                            Object ev = param.args[0];
                            String k = keyText(firstKey(ev));
                            if (k != null && k.length() == 1 && k.charAt(0) >= '0' && k.charAt(0) <= '9') {
                                log("trad digit into composing: " + k);
                                fD.invoke(param.thisObject);
                                param.setResult(fU.invoke(param.thisObject, ev));
                            }
                        }
                    });
                    tdig++;
                }
            }
        }
        XposedBridge.log(TAG + ": 繁体拼音" + (trad == null ? "未找到" : "数字拦截 " + tdig + "/1"));
        Status.ok("py_caps_filter", "");
        Status.ok("py_preview_nospace", "");
        Status.check("py_caps_commit", fin == 2, "ratio|" + fin + "|2");
        Status.check("py_caps_digits", dig >= 1, "digit_hooks|" + dig);
        if (trad != null) Status.check("py_trad", tdig == 1, tdig == 1 ? "" : "trad_digit_not_hooked");
        else Status.fail("py_trad", "trad_proc_not_found");
        XposedBridge.log(TAG + ": 拼音挂钩完成，符号/回车拦截 " + fin + "/2，数字 " + dig + "/1");
    }

    /** 按键事件（混淆类）里取第一个按键：无参方法 g() 返回按键对象 */
    static Object firstKey(Object ev) {
        if (ev == null) return null;
        try {
            Method g = ev.getClass().getDeclaredMethod("g");
            g.setAccessible(true);
            return g.invoke(ev);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 按键对象（混淆类）里取文字：找值为 String 的实例字段 */
    static String keyText(Object key) {
        if (key == null) return null;
        try {
            for (Field f : key.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                Class<?> t = f.getType();
                if (t != Object.class && t != String.class && t != CharSequence.class) continue;
                f.setAccessible(true);
                Object v = f.get(key);
                if (v instanceof String) return (String) v;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    static void commitText(Object proc, String t) throws Throwable {
        lastLiteral = null;
        composing = "";
        commit.invoke(proc, t, 1, true);
    }

    static boolean hasUpper(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') return true;
        }
        return false;
    }

    /** 原样文本 = 组字串去掉 Gboard 自动插入的分隔（空格、撇号） */
    static String literalOf(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != ' ' && c != '\'' && c != ' ') b.append(c);
        }
        return b.toString();
    }

    static String letters(CharSequence s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) b.append(c);
        }
        return b.toString();
    }

    static String upperOnly(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) b.append(c);
        }
        return b.toString();
    }

    static Object makeLiteral(String text) {
        return makeCandidate(text, rawType);
    }

    static Object makeCandidate(String text, Object type) {
        try {
            Object bld = XposedHelpers.newInstance(builderCls);
            Field fa = builderCls.getDeclaredField("a");
            Field fd = builderCls.getDeclaredField("d");
            Field fe = builderCls.getDeclaredField("e");
            fa.setAccessible(true);
            fd.setAccessible(true);
            fe.setAccessible(true);
            fa.set(bld, text);
            fd.set(bld, text);
            fe.set(bld, type);
            return candCtor.newInstance(bld);
        } catch (Throwable t) {
            XposedBridge.log(t);
            return null;
        }
    }

    /** 懒过滤：第一次取候选时才读组字串（此时组字串已更新）。 */
    static final class Filter implements Iterator<Object> {
        private final Iterator<?> src;
        private boolean init, active;
        private String all, upper, literal;
        private Object next;

        Filter(Iterator<?> src) {
            this.src = src;
        }

        private void init() {
            init = true;
            String comp = composing;
            active = hasUpper(comp);
            if (!active) return;
            literal = literalOf(comp);
            all = letters(comp);
            upper = upperOnly(all);
            Object lit = makeLiteral(literal);
            lastLiteral = lit;
            next = lit;
            log("filter on, composing=\"" + comp + "\" literal=" + literal);
        }

        private boolean keep(Object c) {
            CharSequence t;
            try {
                t = (CharSequence) candText.get(c);
            } catch (Throwable e) {
                return false;
            }
            if (t == null) return false;
            String s = t.toString();
            if (s.equals(literal)) return false; // 已有原样候选，去重
            String l = letters(s);
            boolean k = l.equals(all) || l.equals(upper);
            log((k ? "  keep " : "  drop ") + s);
            return k;
        }

        @Override
        public boolean hasNext() {
            if (!init) init();
            if (!active) return src.hasNext();
            while (next == null && src.hasNext()) {
                Object c = src.next();
                if (c != null && keep(c)) next = c;
            }
            return next != null;
        }

        @Override
        public Object next() {
            if (!init) init();
            if (!active) return src.next();
            if (!hasNext()) throw new NoSuchElementException();
            Object r = next;
            next = null;
            return r;
        }
    }
}
