package com.liubai.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException

/**
 * 查 GitHub 最新 Release（看 /releases/latest 跳到的标签 v1.0.N，N 即 versionCode）→ 下载 → 安装。
 * Shizuku 就绪时静默安装，否则走系统安装器。
 */
object Updater {
    private const val TAG = "LiubaiUpdate"
    private const val REPO = "nlhaiuy/liubai"
    private const val CHANNEL = "update"
    private const val CHECK_GAP_MS = 30L * 60 * 1000

    enum class State { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, INSTALLING, NEED_PERM, ERROR }

    @Volatile var state = State.IDLE
        private set
    @Volatile var percent = -1
        private set
    @Volatile var latestName = ""
        private set
    @Volatile var message = ""
        private set
    /** 状态变化回调（任意线程调用）。 */
    @Volatile var onChanged: (() -> Unit)? = null
    @Volatile var appVisible = false

    private val io = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    private var lastSession = -1

    fun auto(c: Context) = c.prefs.getBoolean(Prefs.UPDATE_AUTO, true)

    @Suppress("DEPRECATION")
    private fun codeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    private fun currentCode(c: Context): Long =
        runCatching { codeOf(c.packageManager.getPackageInfo(c.packageName, 0)) }.getOrDefault(0L)

    fun currentName(c: Context): String =
        runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }
            .getOrNull().orEmpty()

    fun maybeCheck(c: Context) {
        if (System.currentTimeMillis() - c.prefs.getLong(Prefs.UPDATE_LAST, 0L) >= CHECK_GAP_MS) {
            run(c, false)
        }
    }

    /** 同一时间只跑一个。manual = 用户主动点的，不管自动更新开没开都会更新。 */
    fun run(context: Context, manual: Boolean, done: (() -> Unit)? = null) {
        val c = context.applicationContext
        if (!busy.compareAndSet(false, true)) {
            done?.invoke()
            return
        }
        io.execute {
            try {
                doRun(c, manual)
            } catch (t: Throwable) {
                Log.w(TAG, "update failed", t)
                set(State.ERROR, message = "更新失败：" + why(t))
            } finally {
                busy.set(false)
                done?.invoke()
            }
        }
    }

    private fun why(t: Throwable): String = when (t) {
        is UnknownHostException -> "连不上 GitHub（检查网络 / 需要能访问 github.com）"
        is SocketTimeoutException -> "连接 GitHub 超时"
        is SSLException -> "与 GitHub 的安全连接失败"
        else -> t.message?.takeIf { it.isNotEmpty() } ?: t.javaClass.simpleName
    }

    private fun doRun(c: Context, manual: Boolean) {
        set(State.CHECKING)
        val tag = latestTag()
        c.prefs.edit().putLong(Prefs.UPDATE_LAST, System.currentTimeMillis()).apply()
        val code = tag?.substringAfterLast('.')?.toIntOrNull() ?: 0
        if (tag == null || code <= 0 || code <= currentCode(c)) {
            cleanup(c)
            set(State.UP_TO_DATE)
            return
        }
        latestName = tag.removePrefix("v")
        if (!manual && !auto(c)) {
            set(State.AVAILABLE)
            return
        }
        val file = File(dir(c), "Liubai-$code.apk")
        if (!valid(c, file, code)) {
            download("https://github.com/$REPO/releases/download/$tag/Liubai.apk", file)
            if (!valid(c, file, code)) {
                file.delete()
                throw IOException("下载的安装包不完整")
            }
        }
        if (PlaybackDetector.shizukuState(c) == 3) {
            set(State.INSTALLING)
            val error = installViaShizuku(c, file)
            if (error.isEmpty() || currentCode(c) >= code) return
            Log.w(TAG, "shizuku install failed: $error")   // 退回系统安装器
        }
        if (!c.packageManager.canRequestPackageInstalls()) {
            set(State.NEED_PERM)
            if (!appVisible) {
                notify(c, "留白 $latestName 已下载", "点这里，允许“安装未知应用”后就能自动更新",
                    PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            return
        }
        set(State.INSTALLING)
        install(c, file)
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Liubai-Updater")
        }

    private fun latestTag(): String? {
        val h = open("https://github.com/$REPO/releases/latest")
        return try {
            h.instanceFollowRedirects = false
            h.responseCode
            val location = h.getHeaderField("Location")
            if (location == null || "/tag/" !in location) null
            else location.substringAfterLast("/tag/").substringBefore('?')
        } finally {
            h.disconnect()
        }
    }

    /** 优先外部文件目录：Shizuku 的 shell 读不了应用私有目录。 */
    private fun dir(c: Context): File =
        File(c.getExternalFilesDir(null) ?: c.cacheDir, "update").apply { mkdirs() }

    fun cleanup(c: Context) {
        dir(c).listFiles()?.forEach { it.delete() }
    }

    private fun valid(c: Context, file: File, code: Int): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        return runCatching {
            val info = c.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            info != null && info.packageName == c.packageName && codeOf(info) >= code
        }.getOrDefault(false)
    }

    private fun download(url: String, dest: File) {
        set(State.DOWNLOADING, 0)
        val part = File(dest.path + ".part")
        val h = open(url)
        try {
            val rc = h.responseCode
            if (rc != 200) throw IOException("下载失败（HTTP $rc）")
            val total = h.contentLengthLong
            var got = 0L
            var last = -2
            h.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        output.write(buffer, 0, n)
                        got += n
                        val pct = if (total > 0) (got * 100 / total).toInt() else -1
                        if (pct != last) {
                            last = pct
                            set(State.DOWNLOADING, pct)
                        }
                    }
                }
            }
            if (total > 0 && got != total) throw IOException("下载不完整")
        } finally {
            h.disconnect()
        }
        dest.delete()
        if (!part.renameTo(dest)) throw IOException("保存安装包失败")
    }

    private fun installViaShizuku(c: Context, apk: File): String {
        var result = "Shizuku 没有返回结果"
        val latch = CountDownLatch(1)
        ShizukuGrant.install(c, apk.absolutePath) {
            result = it
            latch.countDown()
        }
        try {
            latch.await(120, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        return result
    }

    private fun install(c: Context, apk: File) {
        val installer = c.packageManager.packageInstaller
        if (lastSession >= 0) {
            runCatching { installer.abandonSession(lastSession) }
            lastSession = -1
        }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(c.packageName)
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        lastSession = id
        try {
            installer.openSession(id).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("liubai.apk", 0, apk.length()).use { output ->
                        input.copyTo(output, 64 * 1024)
                        session.fsync(output)
                    }
                }
                // 安装器要往里塞结果，Android 12+ 必须 mutable
                val result = Intent(c, UpdateReceiver::class.java)
                    .setAction("com.liubai.app.UPDATE_RESULT")
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(c, id, result, flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            lastSession = -1
            throw e
        }
    }

    fun onInstalled(c: Context) {
        lastSession = -1
        cleanup(c)
        set(State.UP_TO_DATE)
    }

    fun onFailed(c: Context, cancelled: Boolean, reason: String?) {
        lastSession = -1
        if (cancelled) {
            set(State.AVAILABLE)
        } else {
            cleanup(c)
            set(State.ERROR, message = "安装失败" + if (reason.isNullOrEmpty()) "" else "：$reason")
        }
    }

    fun onNeedConfirm(c: Context, confirm: Intent) {
        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (appVisible) {
            try {
                c.startActivity(confirm)
                return
            } catch (e: Exception) {
                Log.w(TAG, "start confirm failed", e)
            }
        }
        notify(c, "留白有新版本 $latestName", "点这里完成更新",
            PendingIntent.getActivity(c, 1, confirm,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    }

    private fun notify(c: Context, title: String, text: String, intent: PendingIntent) {
        try {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "软件更新", NotificationManager.IMPORTANCE_DEFAULT))
            nm.notify(7301, Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(intent)
                .setAutoCancel(true)
                .build())
        } catch (e: Exception) {
            Log.w(TAG, "notify failed", e)
        }
    }

    private fun set(s: State, pct: Int = -1, message: String = "") {
        state = s
        percent = pct
        this.message = message
        onChanged?.invoke()
    }
}
