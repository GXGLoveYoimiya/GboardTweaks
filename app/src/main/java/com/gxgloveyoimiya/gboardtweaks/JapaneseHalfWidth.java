package com.gxgloveyoimiya.gboardtweaks;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;

/**
 * Gboard 日文输入：字母、数字默认改为半角。
 *
 * 原理：Gboard 的日文引擎是 Mozc。Mozc 配置（mozc.config.Config）里有
 *   repeated CharacterFormRule character_form_rules = 54;
 *   CharacterFormRule { string group = 1; CharacterForm preedit_character_form = 2; CharacterForm conversion_character_form = 3; }
 *   enum CharacterForm { HALF_WIDTH = 0; FULL_WIDTH = 1; LAST_FORM = 2; NO_CONVERSION = 3; }
 * 原生引擎支持这些规则，但 Gboard 的 Java 端（精简版 proto）从不发送，所以默认全角。
 * 本模块在 Gboard 组装 Mozc 配置（iev.c(设置)，返回 Config 的 Builder）之后，
 * 把两条规则以"未知字段"的形式塞进 Config，序列化时会原样带给原生引擎：
 *   group "A"（字母）：输入中半角、转换后半角
 *   group "0"（数字）：输入中半角、转换后半角
 *
 * 混淆名（Gboard 18.6.3）：iev = 配置组装，aaee = Builder（字段 b = 消息），
 * aaej = 消息基类（字段 cG = 未知字段集合 aago），aadl = ByteString（静态 s(byte[])）。
 */
final class JapaneseHalfWidth {
    private static final String TAG = "GboardTweaks";
    private static final int FIELD_RULES = 54;
    private static final int HALF_WIDTH = 0;

    private JapaneseHalfWidth() {
    }

    /**
     * 各版本 Gboard 的混淆名：Mozc 配置构建类、protobuf 消息基类、基类里的未知字段、未知字段集类、ByteString 类。
     * 同一个短名在别的版本里可能是另一个类，整组一起试，字段对不上就换下一组。
     */
    private static final String[][] NAMES = {
            {"iev", "aaej", "cG", "aago", "aadl"}, // 18.6.x
            {"ilf", "aaxg", "cR", "aazl", "aawi"}, // 18.8.4
    };

    static void setup(ClassLoader cl) throws Throwable {
        Throwable last = null;
        for (String[] n : NAMES) {
            try {
                if (setup(cl, n)) return;
            } catch (NoSuchFieldException | NoSuchMethodException e) {
                last = e;
            }
        }
        if (last != null) throw last;
        XposedBridge.log(TAG + ": 日文半角：类未找到，Gboard 版本不兼容");
        Status.fail("ja_halfwidth", "class_not_found");
    }

    private static boolean setup(ClassLoader cl, String[] n) throws Throwable {
        Class<?> iev = XposedHelpers.findClassIfExists(n[0], cl);
        Class<?> msgBase = XposedHelpers.findClassIfExists(n[1], cl);
        Class<?> unknownCls = XposedHelpers.findClassIfExists(n[3], cl);
        Class<?> byteStringCls = XposedHelpers.findClassIfExists(n[4], cl);
        if (iev == null || msgBase == null || unknownCls == null || byteStringCls == null) return false;
        final Field unknownField = msgBase.getDeclaredField(n[2]);
        if (unknownField.getType() != unknownCls) throw new NoSuchFieldException(n[1] + "." + n[2]);
        unknownField.setAccessible(true);
        final Field fCount = unknownCls.getDeclaredField("b");
        final Field fTags = unknownCls.getDeclaredField("c");
        final Field fObjs = unknownCls.getDeclaredField("d");
        fCount.setAccessible(true);
        fTags.setAccessible(true);
        fObjs.setAccessible(true);
        final Constructor<?> unknownCtor = unknownCls.getDeclaredConstructor(int.class, int[].class, Object[].class, boolean.class);
        unknownCtor.setAccessible(true);
        Method bs = null;
        for (Method m : byteStringCls.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getName().equals("s") && Modifier.isStatic(m.getModifiers()) && p.length == 1 && p[0] == byte[].class
                    && byteStringCls.isAssignableFrom(m.getReturnType())) bs = m;
        }
        if (bs == null) {
            XposedBridge.log(TAG + ": 日文半角：ByteString 工厂方法未找到");
            Status.fail("ja_halfwidth", "bytestring_factory_not_found");
            return true;
        }
        final Object ruleAlpha = bs.invoke(null, (Object) rule("A", HALF_WIDTH, HALF_WIDTH));
        final Object ruleDigit = bs.invoke(null, (Object) rule("0", HALF_WIDTH, HALF_WIDTH));
        final int tag = (FIELD_RULES << 3) | 2;

        int hooked = 0;
        for (Method m : iev.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (!m.getName().equals("c") || !Modifier.isStatic(m.getModifiers()) || p.length != 1) continue;
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!Prefs.on(Prefs.JA_HALF)) return;
                        Object builder = param.getResult();
                        if (builder == null) return;
                        Object msg = XposedHelpers.getObjectField(builder, "b");
                        if (!msgBase.isInstance(msg)) return;
                        Object old = unknownField.get(msg);
                        int cnt = old == null ? 0 : fCount.getInt(old);
                        int[] tags = old == null ? new int[0] : (int[]) fTags.get(old);
                        Object[] objs = old == null ? new Object[0] : (Object[]) fObjs.get(old);
                        for (int i = 0; i < cnt; i++) {
                            if (tags[i] == tag) return; // 已经加过
                        }
                        int[] nt = new int[cnt + 2];
                        Object[] no = new Object[cnt + 2];
                        System.arraycopy(tags, 0, nt, 0, cnt);
                        System.arraycopy(objs, 0, no, 0, cnt);
                        nt[cnt] = tag;
                        no[cnt] = ruleAlpha;
                        nt[cnt + 1] = tag;
                        no[cnt + 1] = ruleDigit;
                        unknownField.set(msg, unknownCtor.newInstance(cnt + 2, nt, no, false));
                        Hook.log("mozc config: half-width rules injected");
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
            hooked++;
        }
        XposedBridge.log(TAG + ": 日文半角挂钩 " + hooked + "/1（" + n[0] + "）");
        Status.check("ja_halfwidth", hooked == 1, hooked == 1 ? "" : "config_builder_not_found");
        return true;
    }

    /** 序列化一条 CharacterFormRule */
    private static byte[] rule(String group, int preedit, int conversion) {
        byte[] g = group.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0x0A);          // field 1, length-delimited
        o.write(g.length);
        o.write(g, 0, g.length);
        o.write(0x10);          // field 2, varint
        o.write(preedit);
        o.write(0x18);          // field 3, varint
        o.write(conversion);
        return o.toByteArray();
    }
}
