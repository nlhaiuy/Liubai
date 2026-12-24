package com.liubai.app

import kotlin.system.exitProcess

/**
 * 运行在 Shizuku 拉起的 shell 身份进程里（拿不到 Context）。
 * 命令用参数数组直接执行（不经过 shell 解析），只接受包名 / 组件名这类安全字符。
 */
class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun playbackDump(): String = try {
        val p = ProcessBuilder("dumpsys", "audio").redirectErrorStream(true).start()
        try {
            val text = p.inputStream.bufferedReader().useLines { lines ->
                lines.filter { "u/pid:" in it && "state:" in it }
                    .joinToString("") { it.trim() + "\n" }
            }
            p.waitFor()
            text
        } finally {
            p.destroy()
        }
    } catch (e: Exception) {
        ""
    }

    override fun focusDump(): String = try {
        val p = ProcessBuilder("dumpsys", "activity", "activities").redirectErrorStream(true).start()
        try {
            p.inputStream.bufferedReader().useLines { lines ->
                val out = StringBuilder()
                for (raw in lines) {
                    val line = raw.trim()
                    val keep = (("ResumedActivity" in line) && "ActivityRecord{" in line) ||
                        (line.startsWith("Task{") && " mode=" in line)
                    if (keep) out.append(line.take(400)).append('\n')
                }
                out.toString()
            }.also { p.waitFor() }
        } finally {
            p.destroy()
        }
    } catch (e: Exception) {
        ""
    }

    override fun grant(what: Int, pkg: String?, component: String?): String {
        if (pkg == null || !SAFE.matches(pkg)) return "bad package"
        val comp = component.orEmpty()
        if ((what == 3 || what == 4) && !SAFE.matches(comp)) return "bad component"
        return try {
            when (what) {
                0 -> run("appops", "set", pkg, "SYSTEM_ALERT_WINDOW", "allow")
                1 -> run("pm", "grant", pkg, "android.permission.POST_NOTIFICATIONS")
                2 -> run("cmd", "deviceidle", "whitelist", "+$pkg")
                3 -> enableAccessibility(comp)
                4 -> run("cmd", "notification", "allow_listener", comp)
                else -> "unsupported"
            }
        } catch (e: Exception) {
            e.toString()
        }
    }

    override fun install(path: String?): String {
        if (path == null || ".." in path || !APK_PATH.matches(path)) return "bad path"
        return try {
            val output = exec("pm", "install", "-r", path).second
            if ("Success" in output) "" else output.ifEmpty { "pm install failed" }
        } catch (e: Exception) {
            e.toString()
        }
    }

    /** 已在列表里（开着但没连上）就先摘掉再加回去，让系统重新绑定。 */
    private fun enableAccessibility(component: String): String {
        val current = exec("settings", "get", "secure", A11Y_KEY).second
        val parts = if (current == "null") emptyList() else current.split(':').filter { it.isNotEmpty() }
        val others = parts.filter { it != component }
        if (others.size != parts.size) {
            val error = if (others.isEmpty()) run("settings", "delete", "secure", A11Y_KEY)
            else run("settings", "put", "secure", A11Y_KEY, others.joinToString(":"))
            if (error.isNotEmpty()) return error
            Thread.sleep(400)
        }
        val error = run("settings", "put", "secure", A11Y_KEY, (others + component).joinToString(":"))
        if (error.isNotEmpty()) return error
        return run("settings", "put", "secure", "accessibility_enabled", "1")
    }

    private fun exec(vararg argv: String): Pair<Int, String> {
        val p = ProcessBuilder(*argv).redirectErrorStream(true).start()
        val output = p.inputStream.bufferedReader().use { it.readText() }.trim()
        return p.waitFor() to output
    }

    /** 成功返回空字符串，失败返回原因。个别命令失败时退出码仍是 0。 */
    private fun run(vararg argv: String): String {
        val (code, output) = exec(*argv)
        return when {
            code != 0 -> output.ifEmpty { "exit $code" }
            "Exception" in output || output.startsWith("Error") -> output
            else -> ""
        }
    }

    private companion object {
        val SAFE = Regex("[A-Za-z0-9_.$/]+")
        const val A11Y_KEY = "enabled_accessibility_services"
        val APK_PATH = Regex(
            """/storage/emulated/[0-9]+/Android/data/com\.liubai\.app/files/update/[A-Za-z0-9_.-]+\.apk""")
    }
}
