package com.gxgloveyoimiya.gboardtweaks

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** 设置页“检查更新”：查 GitHub 上最新的 Release（只在用户点了才查，不在后台跑）。 */
object UpdateCheck {
    private const val API = "https://api.github.com/repos/GXGLoveYoimiya/GboardTweaks/releases/latest"
    private const val RELEASES = MainActivity.REPO + "/releases/latest"

    class Release(val version: String, val url: String, val body: String)

    fun fetchLatest(): Release {
        val c = URL(API).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "GboardTweaks-UpdateCheck")
        val body = try {
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
        val j = JSONObject(body)
        val latest = j.optString("tag_name", "").replaceFirst(Regex("^[vV]"), "")
        if (latest.isEmpty()) throw IOException("Release 没有版本号")
        return Release(latest, j.optString("html_url", RELEASES), j.optString("body", ""))
    }

    /**
     * 从 Release 说明里取当前语言那一段，去掉 Markdown 记号。说明按
     * “**简体中文** / **繁體中文** / **日本語** / **English**”分段写；没有对应语言就用英文，没有分段就整段显示。
     */
    fun notes(body: String?, loc: Locale): String {
        if (body.isNullOrBlank()) return ""
        val hant = loc.language == "zh" && (loc.script == "Hant" || loc.country in setOf("TW", "HK", "MO"))
        val want = when {
            hant -> "zh_hant"
            loc.language == "zh" -> "zh"
            loc.language == "ja" -> "ja"
            else -> "en"
        }
        val parts = HashMap<String, StringBuilder>()
        var cur: StringBuilder? = null
        for (line in body.replace("\r", "").split("\n")) {
            val t = line.trim()
            if (t.startsWith("**") && t.endsWith("**") && t.length > 4) {
                val h = t.substring(2, t.length - 2)
                val k = when {
                    h.contains("繁體") -> "zh_hant"
                    h.contains("中文") -> "zh"
                    h.contains("日本語") -> "ja"
                    h.contains("English") -> "en"
                    else -> null
                }
                if (k != null) {
                    cur = StringBuilder().also { parts[k] = it }
                    continue
                }
            }
            cur?.append(line)?.append('\n')
        }
        val pick: CharSequence = parts[want] ?: (if (want == "zh_hant") parts["zh"] else null) ?: parts["en"] ?: body
        return pick.toString().replace(Regex("(?m)^\\s*[-*]\\s+"), "• ").replace("**", "").replace("`", "").trim()
    }

    /** 按点分的数字比较版本号（1.10 > 1.9）。 */
    fun compare(a: String, b: String): Int {
        val x = a.split("."); val y = b.split(".")
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = num(x.getOrElse(i) { "0" }); val q = num(y.getOrElse(i) { "0" })
            if (p != q) return p.compareTo(q)
        }
        return 0
    }

    private fun num(s: String): Int = s.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
}
