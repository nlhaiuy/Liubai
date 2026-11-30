package com.liubai.app

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** 用 Shizuku 替留白开启权限、静默安装更新。回调总在主线程，空字符串表示命令成功。 */
object ShizukuGrant {
    private const val TAG = "LiubaiGrant"
    private const val BIND_TIMEOUT_MS = 6000L
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var lastRestore = 0L

    /** what：0 悬浮窗、1 通知、2 后台运行、3 无障碍、4 通知使用权。 */
    fun grant(c: Context, what: Int, done: (String) -> Unit) {
        val app = c.applicationContext
        val component = when (what) {
            3 -> ComponentName(app, AutoAccessibilityService::class.java).flattenToString()
            4 -> ComponentName(app, PlaybackListenerService::class.java).flattenToString()
            else -> ""
        }
        withShell(app, { it.grant(what, app.packageName, component) }, done)
    }

    /** 更新 / 重启后无障碍常常没连上：Shizuku 已授权时自动重开。15 秒内不重复。 */
    fun restoreAccessibility(c: Context, done: (() -> Unit)? = null) {
        val app = c.applicationContext
        if (!AutoMode.isMaster(app) || !AutoMode.isWhitelist(app)) return
        if (AutoAccessibilityService.connected) return
        if (PlaybackDetector.shizukuState(app) != 3) return
        val now = SystemClock.elapsedRealtime()
        if (lastRestore != 0L && now - lastRestore < 15_000) return
        lastRestore = now
        grant(app, 3) { error ->
            Log.i(TAG, "restore accessibility: " + error.ifEmpty { "ok" })
            done?.invoke()
        }
    }

    fun install(c: Context, path: String, done: (String) -> Unit) {
        withShell(c.applicationContext, { it.install(path) }, done)
    }

    private fun withShell(app: Context, op: (IShellService) -> String?, done: (String) -> Unit) {
        val existing = PlaybackDetector.connectedShell
        if (existing != null) {
            io.execute {
                val error = call(existing, op)
                main.post { done(error) }
            }
            return
        }
        val finished = AtomicBoolean(false)
        var timeout: Runnable? = null
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                timeout?.let { main.removeCallbacks(it) }
                if (finished.getAndSet(true)) return
                val shell = IShellService.Stub.asInterface(service)
                val self: ServiceConnection = this
                io.execute {
                    val error = call(shell, op)
                    main.post {
                        unbind(app, self)
                        done(error)
                    }
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        val onTimeout = Runnable {
            if (!finished.getAndSet(true)) {
                unbind(app, connection)
                done("Shizuku 服务连接超时")
            }
        }
        timeout = onTimeout
        try {
            Shizuku.bindUserService(PlaybackDetector.shellArgs(app), connection)
            main.postDelayed(onTimeout, BIND_TIMEOUT_MS)
        } catch (t: Throwable) {
            Log.w(TAG, "bind failed", t)
            if (!finished.getAndSet(true)) done(t.toString())
        }
    }

    private fun call(shell: IShellService, op: (IShellService) -> String?): String = try {
        op(shell)?.trim().orEmpty()
    } catch (t: Throwable) {
        Log.w(TAG, "shell call failed", t)
        t.toString()
    }

    private fun unbind(app: Context, connection: ServiceConnection) {
        runCatching {
            Shizuku.unbindUserService(PlaybackDetector.shellArgs(app), connection, false)
        }
    }
}
