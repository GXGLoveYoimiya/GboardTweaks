package com.gxgloveyoimiya.gboardtweaks;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 时间与日期候选：简繁体拼音打全 shijian / riqi 时，
 * 在候选栏插入当前时间或今天日期的多种格式。点选后由模块直接上屏。
 */
final class TimeCands {
    static final String LANG_HANS = "hans";
    static final String LANG_HANT = "hant";

    /** 拼音触发词（组字串去掉分隔、转小写后完全相等）：shijian 给时间，riqi 给日期 */
    private static final String[] PINYIN_TRIGGERS = {"shijian", "riqi"};

    /** 我们插入的候选对象（按对象身份判断，弱引用不阻止回收） */
    private static final Set<Object> OURS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private TimeCands() {
    }

    static boolean isOurs(Object cand) {
        return cand != null && OURS.contains(cand);
    }

    static void markOurs(Object cand) {
        if (cand != null) OURS.add(cand);
    }

    /** 组字串命中的触发词，没命中返回 null */
    static String pinyinKey(String composing) {
        if (composing == null || composing.isEmpty() || Hook.hasUpper(composing)) return null;
        String k = Hook.letters(composing).toLowerCase(Locale.ROOT);
        for (String t : PINYIN_TRIGGERS) if (t.equals(k)) return t;
        return null;
    }

    /** 粗略显示宽度：汉字/全角算 2，其余算 1 */
    static int displayWidth(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += s.charAt(i) >= 0x2E80 ? 2 : 1;
        return w;
    }

    private static final String[] CN_DIGITS = {"零", "一", "二", "三", "四", "五", "六", "七", "八", "九"};

    /** 0~59 的中文读法：12 -> 十二，40 -> 四十，5 -> 五 */
    private static String cnNum(int n) {
        if (n < 10) return CN_DIGITS[n];
        int tens = n / 10, ones = n % 10;
        String s = (tens == 1 ? "" : CN_DIGITS[tens]) + "十";
        return ones == 0 ? s : s + CN_DIGITS[ones];
    }

    private static String cnPeriod(int h) {
        if (h < 5) return "凌晨";
        if (h < 12) return "上午";
        if (h < 13) return "中午";
        if (h < 18) return "下午";
        return "晚上";
    }

    private static String two(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    /** 今天日期的各种格式；第一个（放候选栏）最短 */
    static List<String> dateFormats() {
        Calendar c = Calendar.getInstance();
        int y = c.get(Calendar.YEAR), mo = c.get(Calendar.MONTH) + 1, d = c.get(Calendar.DAY_OF_MONTH);
        String week = "星期" + new String[]{"日", "一", "二", "三", "四", "五", "六"}[c.get(Calendar.DAY_OF_WEEK) - 1];
        List<String> out = new ArrayList<>();
        out.add(mo + "月" + d + "日");
        out.add(week);
        out.add(y + "-" + two(mo) + "-" + two(d));
        out.add(y + "/" + two(mo) + "/" + two(d));
        out.add(y + "年" + mo + "月" + d + "日");
        out.add(mo + "月" + d + "日 " + week);
        out.add(y + "年" + mo + "月" + d + "日 " + week);
        return out;
    }

    /** 当前时间的各种格式，按常用程度排序 */
    static List<String> formats(String lang) {
        Calendar c = Calendar.getInstance();
        int y = c.get(Calendar.YEAR), mo = c.get(Calendar.MONTH) + 1, d = c.get(Calendar.DAY_OF_MONTH);
        int h = c.get(Calendar.HOUR_OF_DAY), mi = c.get(Calendar.MINUTE), s = c.get(Calendar.SECOND);
        int h12 = h % 12 == 0 ? 12 : h % 12;
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1; // 0 = 周日
        String hm = h + ":" + two(mi);
        String hms = hm + ":" + two(s);
        String iso = y + "-" + two(mo) + "-" + two(d);
        List<String> out = new ArrayList<>();
        boolean t = LANG_HANT.equals(lang);
        String dian = t ? "點" : "点";
        String week = "星期" + new String[]{"日", "一", "二", "三", "四", "五", "六"}[dow];
        String p = cnPeriod(h);
        String spoken = p + cnNum(h12) + dian + (mi == 0 ? "整" : (mi < 10 ? "零" : "") + cnNum(mi) + "分");
        out.add(hm);
        out.add(p + h12 + ":" + two(mi));
        out.add(spoken);
        out.add(hms);
        out.add(y + "年" + mo + "月" + d + "日 " + hm);
        out.add(mo + "月" + d + "日 " + week + " " + hm);
        out.add(iso + " " + hm);
        return out;
    }

    /** Gboard 每取一批候选（AbstractHmmDecodeProcessor.aA）加一 */
    static volatile int batch;

    /** 候选栏前几个位置留给正常候选，时间放在它们之后，不影响正常打字 */
    private static final int HEAD_AFTER = 4;
    /** 展开面板里先放这么多个正常候选，再放其余时间格式 */
    private static final int REST_AFTER = 1;

    /**
     * 拼音候选迭代器：组字串是触发词时插入时间候选。
     * Gboard 分批取候选：第一批填候选栏，放不下的直接丢掉（展开面板从第二批开始显示），
     * 所以第一批只在前 HEAD_AFTER 个正常候选之后放一个短格式，其余格式放到展开面板里 REST_AFTER 个正常候选之后。
     * 懒判断：第一次取候选时才读组字串（此时组字串已更新）。
     */
    static final class PinyinIter implements Iterator<Object> {
        private final Iterator<?> src;
        private final boolean trad;
        private boolean init;
        private List<Object> head, rest;
        private int emitted;
        private int firstBatch = Integer.MIN_VALUE;
        private int laterStart = -1; // 进入第二批时已吐出的正常候选数

        PinyinIter(Iterator<?> src, boolean trad) {
            this.src = src;
            this.trad = trad;
        }

        private void init() {
            init = true;
            String key = pinyinKey(Hook.composing);
            if (key == null) return;
            head = new ArrayList<>();
            rest = new ArrayList<>();
            List<String> fs = "riqi".equals(key) ? dateFormats() : formats(trad ? LANG_HANT : LANG_HANS);
            // 第一个（最短的 HH:mm）放候选栏；其余按显示宽度从短到长排，短的挨在一起能和别的词共用一行
            List<String> others = new ArrayList<>(fs.subList(1, fs.size()));
            others.sort((x, y) -> Integer.compare(displayWidth(x), displayWidth(y)));
            List<String> ordered = new ArrayList<>();
            ordered.add(fs.get(0));
            ordered.addAll(others);
            for (String f : ordered) {
                Object cand = Hook.makeLiteral(f);
                if (cand == null) continue;
                markOurs(cand);
                (head.isEmpty() ? head : rest).add(cand);
            }
        }

        private List<Object> due() {
            if (head == null) return null;
            if (!head.isEmpty() && (emitted >= HEAD_AFTER || !src.hasNext())) return head;
            if (head.isEmpty() && !rest.isEmpty()
                    && ((laterStart >= 0 && emitted - laterStart >= REST_AFTER) || !src.hasNext())) return rest;
            return null;
        }

        @Override
        public boolean hasNext() {
            if (!init) init();
            return due() != null || src.hasNext();
        }

        @Override
        public Object next() {
            if (!init) init();
            if (firstBatch == Integer.MIN_VALUE) firstBatch = batch;
            else if (laterStart < 0 && batch != firstBatch) laterStart = emitted;
            List<Object> d = due();
            if (d != null) return d.remove(0);
            if (!src.hasNext()) throw new NoSuchElementException();
            emitted++;
            return src.next();
        }
    }
}
