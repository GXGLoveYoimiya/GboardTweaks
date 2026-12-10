package com.gxgloveyoimiya.gboardtweaks;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Collections;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 拼音（简繁）里两个和数字有关的小功能：
 *  - 数字后「。」键变「.」：上一个按键是数字时，底栏「。」键整个换成「.」（键帽和输出一起变，见 KeySwap）
 *  - 算式结果：上屏 = 时，如果光标前是一段算式（如 12*3.5+8=），候选栏给出结果，点选后接在 = 后面上屏
 * 依据：标点键经 R(按键)/S(按键) 上屏（S 把半角转全角，R 直接上屏键上的全角字符），最终都走 ae(文字,文字,1,true)；
 * 按 = 不会触发联想，所以在 ae 之后主动 ax(迭代器) 把结果推到候选栏。没在组字时候选类型没有 Integer 数据的限制。
 */
final class PunctCalc {
    private PunctCalc() {}

    private static Method ae, ax, ay;
    private static Object predType;

    static void install(Class<?> hmm, Class<?> chn, Class<?> candCls) {
        try {
            for (Method m : chn.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().equals("ae") && p.length == 4 && p[0] == String.class && p[1] == String.class
                        && p[2] == int.class && p[3] == boolean.class) ae = m;
            }
            for (Method m : hmm.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().equals("ax") && p.length == 1 && p[0] == java.util.Iterator.class) ax = m;
            }
            ay = findNoArgBool(hmm, "ay");
            Object[] consts = candCls.getDeclaredField("e").getType().getEnumConstants();
            if (consts != null) for (Object o : consts) if ("PREDICTION".equals(((Enum<?>) o).name())) predType = o;
            if (ae == null || ax == null || ay == null) {
                XposedBridge.log(Hook.TAG + ": PunctCalc 方法未找到 ae=" + ae + " ax=" + ax + " ay=" + ay);
                Status.fail("py_dot", "internal_method_not_found");
                Status.fail("py_calc", "internal_method_not_found");
                return;
            }
            ae.setAccessible(true);
            ax.setAccessible(true);
            ay.setAccessible(true);
        } catch (Throwable t) {
            XposedBridge.log(t);
            Status.fail("py_dot", "init_failed_short");
            Status.fail("py_calc", "init_failed_short");
            return;
        }

        // 按键入口 o(按键事件)：简体在 AbstractHmmPinyinDecodeProcessor，繁体在 PinyinHmmDecodeProcessor；删除键也走这里
        XC_MethodHook keyTrack = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!Hook.isTarget(param.thisObject)) return;
                Object ev = param.args[0];
                try {
                    Object act = XposedHelpers.getObjectField(ev, "a");
                    if (act instanceof Enum && ("DOWN".equals(((Enum<?>) act).name()) || "UP".equals(((Enum<?>) act).name()))) return;
                } catch (Throwable ignored) {
                }
                Object key = Hook.firstKey(ev);
                if (key == null) return;
                boolean digit = false;
                try {
                    int code = XposedHelpers.getIntField(key, "c");
                    Object t = XposedHelpers.getObjectField(key, "e");
                    digit = (code >= 7 && code <= 16)
                            || (t instanceof String && ((String) t).length() == 1 && isDigit(((String) t).charAt(0)));
                } catch (Throwable ignored) {
                }
                KeySwap.setAfterDigit(digit && Prefs.pinyin(param.thisObject, "halfpunct"));
            }
        };
        java.util.List<Class<?>> keyCls = new java.util.ArrayList<>();
        if (Hook.qwerty != null && Hook.qwerty.getSuperclass() != null) keyCls.add(Hook.qwerty.getSuperclass());
        if (Hook.trad != null) keyCls.add(Hook.trad);
        int ko = 0;
        for (Class<?> k : keyCls) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals("o") && m.getReturnType() == boolean.class && m.getParameterTypes().length == 1
                        && !m.getParameterTypes()[0].isPrimitive()) {
                    XposedBridge.hookMethod(m, keyTrack);
                    ko++;
                }
            }
        }

        // 用户手动挪光标（不是输入法自己打字带动的）：M(选区变化, ...)，oxg.c(变化) 为 false 时就是手动挪的
        int mm = 0;
        for (Method m : chn.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (!m.getName().equals("M") || m.getReturnType() != void.class || p.length != 4 || p[0].isPrimitive()
                    || p[1] != int.class || p[2] != int.class || p[3] != int.class) continue;
            Method self = null;
            for (Method c : p[0].getDeclaredMethods()) {
                if (c.getName().equals("c") && java.lang.reflect.Modifier.isStatic(c.getModifiers())
                        && c.getReturnType() == boolean.class && c.getParameterTypes().length == 1 && c.getParameterTypes()[0] == p[0]) self = c;
            }
            if (self == null) continue;
            self.setAccessible(true);
            final Method byIme = self;
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                    if (!Hook.isTarget(param.thisObject)) return;
                    if (!(Boolean) byIme.invoke(null, param.args[0])) {
                        KeySwap.setAfterDigit(false);
                    }
                }
            });
            mm++;
        }
        String ks = KeySwap.install(chn.getClassLoader());
        boolean dotOk = ko >= keyCls.size() && ko > 0 && ks == null && mm > 0;
        String dotDetail = "";
        if (!dotOk) {
            if (ks != null) dotDetail = ks;
            else if (ko < keyCls.size() || ko == 0) dotDetail = "key_entry_not_found|" + ko + "|" + keyCls.size();
            else dotDetail = "cursor_method_not_found";
        }
        Status.check("py_dot", dotOk, dotDetail);

        // 算式结果：ae 上屏 = 之后
        XposedBridge.hookMethod(ae, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                Object proc = param.thisObject;
                Object s = param.args[0];
                if (!("=".equals(s) || "＝".equals(s)) || (Integer) param.args[2] != 1) return;
                if (!Hook.isTarget(proc) || !Prefs.pinyin(proc, "calc") || (Boolean) ay.invoke(proc)) return;
                CharSequence before = textBefore(proc, 80);
                if (before == null) return;
                String res = Calc.resultBeforeEquals(before.toString());
                if (res == null) return;
                Object cand = Hook.makeCandidate(res, predType != null ? predType : Hook.rawType);
                if (cand == null) return;
                TimeCands.markOurs(cand);
                Hook.log("calc " + before + " -> " + res);
                ax.invoke(proc, Collections.singletonList(cand).iterator());
            }
        });
        Status.ok("py_calc", "");
    }

    private static Method findNoArgBool(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterTypes().length == 0 && m.getReturnType() == boolean.class) return m;
            }
        }
        return null;
    }

    private static Field xField;

    /** BaseDecodeProcessor.x（输入框连接）.gk(n) = 光标前 n 个字符 */
    static CharSequence textBefore(Object proc, int n) {
        try {
            if (xField == null) {
                for (Class<?> k = proc.getClass(); k != null && xField == null; k = k.getSuperclass()) {
                    try {
                        Field f = k.getDeclaredField("x");
                        f.setAccessible(true);
                        xField = f;
                    } catch (NoSuchFieldException ignored) {
                    }
                }
            }
            Object x = xField == null ? null : xField.get(proc);
            if (x == null) return null;
            return (CharSequence) XposedHelpers.callMethod(x, "gk", n);
        } catch (Throwable t) {
            XposedBridge.log(t);
            return null;
        }
    }

    static boolean isDigit(char c) {
        return (c >= '0' && c <= '9') || (c >= '０' && c <= '９');
    }

    /** 简单四则运算（+ - * / × ÷ 括号 百分号），只算光标前紧挨着 = 的那段 */
    static final class Calc {
        private final String s;
        private int i;

        private Calc(String s) {
            this.s = s;
        }

        static String resultBeforeEquals(String text) {
            if (text.isEmpty()) return null;
            char e = text.charAt(text.length() - 1);
            if (e != '=' && e != '＝') return null;
            StringBuilder b = new StringBuilder();
            int k = text.length() - 2;
            for (; k >= 0; k--) {
                char c = norm(text.charAt(k));
                if ("0123456789.+-*/()% ".indexOf(c) < 0) break;
                b.append(c);
            }
            String expr = b.reverse().toString().replace(" ", "");
            // 去掉开头多余的运算符（例如 "共-3+2=" 里不会走到这，但 "+3*2=" 这种）
            while (!expr.isEmpty() && "*/%)".indexOf(expr.charAt(0)) >= 0) expr = expr.substring(1);
            if (expr.isEmpty()) return null;
            boolean op = false, dig = false;
            for (int j = 1; j < expr.length(); j++) if ("+-*/%".indexOf(expr.charAt(j)) >= 0) op = true;
            for (int j = 0; j < expr.length(); j++) if (Character.isDigit(expr.charAt(j))) dig = true;
            if (!op || !dig) return null; // 单个数字 "3=" 不算
            try {
                Calc c = new Calc(expr);
                BigDecimal v = c.sum();
                if (c.i != expr.length()) return null;
                v = v.round(new MathContext(12));
                String r = v.stripTrailingZeros().toPlainString();
                return "-0".equals(r) ? "0" : r;
            } catch (Throwable t) {
                return null;
            }
        }

        static char norm(char c) {
            if (c >= '０' && c <= '９') return (char) (c - '０' + '0');
            switch (c) {
                case '×': case '＊': case 'x': case 'X': return '*';
                case '÷': case '／': return '/';
                case '＋': return '+';
                case '－': case '−': case '—': return '-';
                case '（': return '(';
                case '）': return ')';
                case '．': case '。': return '.';
                case '％': return '%';
                default: return c;
            }
        }

        private BigDecimal sum() {
            BigDecimal v = prod();
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == '+') { i++; v = v.add(prod()); }
                else if (c == '-') { i++; v = v.subtract(prod()); }
                else break;
            }
            return v;
        }

        private BigDecimal prod() {
            BigDecimal v = unary();
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == '*') { i++; v = v.multiply(unary()); }
                else if (c == '/') { i++; v = v.divide(unary(), MathContext.DECIMAL64); }
                else break;
            }
            return v;
        }

        private BigDecimal unary() {
            if (i < s.length() && s.charAt(i) == '-') { i++; return unary().negate(); }
            if (i < s.length() && s.charAt(i) == '+') { i++; return unary(); }
            BigDecimal v;
            if (i < s.length() && s.charAt(i) == '(') {
                i++;
                v = sum();
                if (i >= s.length() || s.charAt(i) != ')') throw new IllegalArgumentException();
                i++;
            } else {
                int st = i;
                while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
                if (st == i) throw new IllegalArgumentException();
                v = new BigDecimal(s.substring(st, i));
            }
            while (i < s.length() && s.charAt(i) == '%') { i++; v = v.divide(BigDecimal.valueOf(100)); }
            return v;
        }
    }
}
