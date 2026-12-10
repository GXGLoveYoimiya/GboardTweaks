package com.gxgloveyoimiya.gboardtweaks

import android.content.Context
import androidx.annotation.StringRes
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

object RootShell {
    const val GBOARD_PKG = "com.google.android.inputmethod.latin"
    @StringRes val MSG_RESTART_OK: Int = R.string.common_restart_ok
    @StringRes val MSG_RESTART_FAIL: Int = R.string.common_restart_fail

    fun suBytes(cmd: String): ByteArray {
        val r = su0(arrayOf("su", "--mount-master", "-c", cmd))
            ?: su0(arrayOf("su", "-c", cmd))
        return r ?: ByteArray(0)
    }

    fun restartGboard(): Boolean {
        val cmd = "am force-stop $GBOARD_PKG"
        if (execExitZero(arrayOf("su", "--mount-master", "-c", cmd))) return true
        return execExitZero(arrayOf("su", "-c", cmd))
    }

    fun readGboardStatus(): String {
        val dirs = arrayOf(
            "/data/user/0/$GBOARD_PKG",
            "/data/data/$GBOARD_PKG",
            "/data/user_de/0/$GBOARD_PKG",
        )
        for (dir in dirs) {
            val bytes = suBytes("cat '$dir/files/${Status.FILE}' 2>/dev/null")
            if (bytes.isNotEmpty()) {
                return String(bytes, StandardCharsets.UTF_8)
            }
        }
        return ""
    }

    fun loadImageBaseColor(context: Context): Pair<Int?, String> {
        val fallbackNote = context.getString(R.string.accent_image_fallback_note)
        return try {
            val bases = arrayOf("/data/user_de/0/$GBOARD_PKG", "/data/data/$GBOARD_PKG")
            val out = String(
                suBytes(
                    "grep -o 'name=\"additional_keyboard_theme\">[^<]*<' " +
                        "${bases[0]}/shared_prefs/*.xml ${bases[1]}/shared_prefs/*.xml 2>&1"
                ),
                StandardCharsets.UTF_8,
            )
            val mt = Pattern.compile("name=\"additional_keyboard_theme\">([^<]*)<").matcher(out)
            val theme = if (mt.find()) mt.group(1) else null
            var zip: ByteArray? = null
            if (theme != null && theme.startsWith("files:")) {
                for (base in bases) {
                    val data = suBytes("cat '$base/files/${theme.substring(6)}'")
                    if (data.isNotEmpty()) {
                        zip = data
                        break
                    }
                }
            }
            var c: Int? = null
            val msg = when {
                theme == null -> context.getString(R.string.accent_image_err_no_root)
                !theme.startsWith("files:") -> context.getString(R.string.accent_image_err_not_image)
                zip == null || zip.isEmpty() -> context.getString(R.string.accent_image_err_no_file)
                else -> {
                    val f = File(context.cacheDir, "theme.zip")
                    try {
                        FileOutputStream(f).use { it.write(zip) }
                        c = ThemeAccent.colorFromZip(f)
                    } finally {
                        f.delete()
                    }
                    if (c != null) "" else context.getString(R.string.accent_image_err_no_bg)
                }
            }
            c to (msg + if (c == null) "\n$fallbackNote" else "")
        } catch (t: Throwable) {
            val err = context.getString(R.string.accent_image_err_read, t.message ?: "")
            null to "$err\n$fallbackNote"
        }
    }

    private fun execExitZero(argv: Array<String>): Boolean {
        var p: Process? = null
        return try {
            p = ProcessBuilder(*argv).redirectErrorStream(true).start()
            runCatching { p.outputStream.close() }
            val buf = ByteArray(8192)
            p.inputStream.use { input ->
                while (input.read(buf) != -1) {
                }
            }
            p.waitFor() == 0
        } catch (_: Throwable) {
            p?.destroy()
            false
        } finally {
            if (p != null) closeStreams(p)
        }
    }

    private fun su0(argv: Array<String>): ByteArray? {
        var p: Process? = null
        return try {
            p = Runtime.getRuntime().exec(argv)
            runCatching { p.outputStream.close() }
            val errThread = Thread {
                runCatching {
                    val buf = ByteArray(8192)
                    while (p.errorStream.read(buf) != -1) {
                    }
                }
            }
            errThread.start()
            val bo = ByteArrayOutputStream()
            val buf = ByteArray(65536)
            while (true) {
                val n = p.inputStream.read(buf)
                if (n == -1) break
                if (n > 0) bo.write(buf, 0, n)
            }
            errThread.join()
            val code = p.waitFor()
            val out = bo.toByteArray()
            if (code != 0 && out.isEmpty()) null else out
        } catch (_: Throwable) {
            p?.destroy()
            null
        } finally {
            if (p != null) closeStreams(p)
        }
    }

    private fun closeStreams(p: Process) {
        runCatching { p.outputStream.close() }
        runCatching { p.inputStream.close() }
        runCatching { p.errorStream.close() }
    }
}
