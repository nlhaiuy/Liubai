package com.liubai.app

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 判断某个软件此刻是不是在播放。用最准的那层，不可用就退到下一层：
 *  ① Shizuku 读 dumpsys audio；② 媒体会话（需通知使用权）；③ 系统音频（无需权限，不知道是谁）。
 */
object PlaybackDetector {
    private const val TAG = "LiubaiPlay"
    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    private const val SHIZUKU_REQ = 1001
    private const val SHELL_VERSION = 4   // 服务实现换成 Kotlin，升版本让 Shizuku 重启旧服务进程
    private val PLAYER_LINE = Regex("""u/pid:(\d+)/\d+\s+state:(\w+)""")
    private val USAGE = Regex("""usage=(\w+)""")
    private val MEDIA_USAGES = setOf("USAGE_MEDIA", "USAGE_GAME", "USAGE_UNKNOWN", "0", "1", "14")

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var app: Context? = null
    private var started = false

    @Volatile var onStateChanged: (() -> Unit)? = null

    // ③ 系统音频
    private var audio: AudioManager? = null
    @Volatile private var audioActive = false
    private val audioCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            audioActive = anyMedia(configs)
            refreshShizuku()
            notifyChanged()
        }
    }

    // ② 媒体会话
    private var sessions: MediaSessionManager? = null
    private var sessionListenerAdded = false
    @Volatile private var sessionsOk = false
    @Volatile private var sessionPkgs: Set<String> = emptySet()
    @Volatile private var sessionPlaying: Set<String> = emptySet()
    private val controllers = mutableListOf<MediaController>()
    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = recomputeSessions()
        override fun onSessionDestroyed() = refreshSessions()
    }
    private val sessionsCallback =
        MediaSessionManager.OnActiveSessionsChangedListener { setControllers(it) }

    // ① Shizuku
    @Volatile var connectedShell: IShellService? = null
        private set
    private var binding = false
    private var shizukuListeners = false
    private var permListenerAdded = false
    @Volatile private var shizukuBroken = false
    @Volatile private var shizukuPkgs: Set<String> = emptySet()
    private val queryPending = AtomicBoolean(false)

    private val binderReceived = Shizuku.OnBinderReceivedListener {
        tryBindShell()
        notifyChanged()
    }
    private val binderDead = Shizuku.OnBinderDeadListener {
        dropShell()
        notifyChanged()
    }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { _, _ ->
        tryBindShell()
        notifyChanged()
        main.post { onStateChanged?.invoke() }   // 检测没运行时也要让设置页刷新
    }
    private val shellConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binding = false
            connectedShell = IShellService.Stub.asInterface(service)
            refreshShizuku()
            notifyChanged()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            dropShell()
            notifyChanged()
        }
    }

    private fun dropShell() {
        connectedShell = null
        binding = false
        shizukuPkgs = emptySet()
    }

    @Synchronized
    fun sync(c: Context, wanted: Boolean) {
        if (wanted) start(c) else stop()
    }

    fun isPlaying(c: Context, pkg: String): Boolean {
        start(c)
        if (connectedShell != null && !shizukuBroken) return pkg in shizukuPkgs
        if (sessionsOk && pkg in sessionPkgs) return pkg in sessionPlaying
        return audioActive
    }

    /** 当前生效层：3 = Shizuku，2 = 媒体会话，1 = 系统音频。 */
    fun level(): Int = when {
        connectedShell != null && !shizukuBroken -> 3
        sessionsOk -> 2
        else -> 1
    }

    fun listenerEnabled(c: Context): Boolean = try {
        AutoMode.containsComponent(
            Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners"),
            ComponentName(c, PlaybackListenerService::class.java))
    } catch (e: Exception) {
        Log.w(TAG, "listenerEnabled failed", e)
        false
    }

    /** 0 没装，1 没运行，2 没授权，3 就绪。 */
    fun shizukuState(c: Context): Int {
        try {
            c.packageManager.getPackageInfo(SHIZUKU_PKG, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return 0
        } catch (ignored: Exception) {
        }
        return try {
            when {
                !Shizuku.pingBinder() || Shizuku.isPreV11() -> 1
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> 2
                else -> 3
            }
        } catch (t: Throwable) {
            1
        }
    }

    fun requestShizukuPermission(c: Context) {
        app = c.applicationContext
        try {
            if (!permListenerAdded) {
                Shizuku.addRequestPermissionResultListener(permissionResult)
                permListenerAdded = true
            }
            Shizuku.requestPermission(SHIZUKU_REQ)
        } catch (t: Throwable) {
            Log.w(TAG, "requestPermission failed", t)
        }
    }

    fun onListenerChanged() {
        main.post {
            if (!started) return@post
            refreshSessions()
            notifyChanged()
        }
    }

    @Synchronized
    private fun start(c: Context) {
        if (started) return
        val context = c.applicationContext
        app = context
        started = true
        try {
            val am = context.getSystemService(AudioManager::class.java)
            audio = am
            am.registerAudioPlaybackCallback(audioCallback, main)
            audioActive = anyMedia(am.activePlaybackConfigurations)
        } catch (e: Exception) {
            Log.w(TAG, "audio callback failed", e)
            audioActive = false
        }
        sessions = context.getSystemService(MediaSessionManager::class.java)
        refreshSessions()
        try {
            if (!shizukuListeners) {
                Shizuku.addBinderReceivedListenerSticky(binderReceived)
                Shizuku.addBinderDeadListener(binderDead)
                shizukuListeners = true
            }
            tryBindShell()
        } catch (t: Throwable) {
            Log.w(TAG, "shizuku init failed", t)
        }
    }

    @Synchronized
    private fun stop() {
        if (!started) return
        started = false
        runCatching { audio?.unregisterAudioPlaybackCallback(audioCallback) }
        audioActive = false
        if (sessionListenerAdded) {
            runCatching { sessions?.removeOnActiveSessionsChangedListener(sessionsCallback) }
        }
        sessionListenerAdded = false
        controllers.forEach { runCatching { it.unregisterCallback(controllerCallback) } }
        controllers.clear()
        sessionsOk = false
        sessionPkgs = emptySet()
        sessionPlaying = emptySet()
        runCatching {
            if (shizukuListeners) {
                Shizuku.removeBinderReceivedListener(binderReceived)
                Shizuku.removeBinderDeadListener(binderDead)
                shizukuListeners = false
            }
            val context = app
            if (context != null && (connectedShell != null || binding)) {
                Shizuku.unbindUserService(shellArgs(context), shellConnection, true)
            }
        }
        dropShell()
        shizukuBroken = false
    }

    private fun anyMedia(configs: List<AudioPlaybackConfiguration>?): Boolean =
        configs.orEmpty().any {
            val usage = it.audioAttributes.usage
            usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME ||
                usage == AudioAttributes.USAGE_UNKNOWN
        }

    private fun listenerComponent(): ComponentName? =
        app?.let { ComponentName(it, PlaybackListenerService::class.java) }

    private fun refreshSessions() {
        val manager = sessions ?: return
        val component = listenerComponent() ?: return
        try {
            if (!sessionListenerAdded) {
                manager.addOnActiveSessionsChangedListener(sessionsCallback, component, main)
                sessionListenerAdded = true
            }
            setControllers(manager.getActiveSessions(component))
            sessionsOk = true
        } catch (e: SecurityException) {
            sessionsOk = false
            sessionPkgs = emptySet()
            sessionPlaying = emptySet()
        } catch (e: Exception) {
            Log.w(TAG, "refreshSessions failed", e)
            sessionsOk = false
        }
    }

    private fun setControllers(list: List<MediaController>?) {
        controllers.forEach { runCatching { it.unregisterCallback(controllerCallback) } }
        controllers.clear()
        list.orEmpty().forEach {
            runCatching {
                it.registerCallback(controllerCallback, main)
                controllers.add(it)
            }
        }
        recomputeSessions()
    }

    private fun recomputeSessions() {
        sessionPkgs = controllers.map { it.packageName }.toSet()
        sessionPlaying = controllers.filter {
            when (it.playbackState?.state) {
                PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING,
                PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING -> true
                else -> false
            }
        }.map { it.packageName }.toSet()
        notifyChanged()
    }

    /** 播放检测和一键授权必须用同一份参数，才会连到同一个服务进程。 */
    fun shellArgs(c: Context): Shizuku.UserServiceArgs =
        Shizuku.UserServiceArgs(ComponentName(c.packageName, ShellService::class.java.name))
            .processNameSuffix("shell")
            .daemon(false)
            .debuggable(false)
            .version(SHELL_VERSION)

    private fun tryBindShell() {
        val context = app ?: return
        if (!started || connectedShell != null || binding) return
        try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return
            binding = true
            Shizuku.bindUserService(shellArgs(context), shellConnection)
        } catch (t: Throwable) {
            binding = false
            Log.w(TAG, "bind shell failed", t)
        }
    }

    private fun refreshShizuku() {
        val shell = connectedShell ?: return
        val context = app ?: return
        if (!audioActive) {
            shizukuPkgs = emptySet()
            return
        }
        if (queryPending.getAndSet(true)) return
        io.execute {
            queryPending.set(false)
            try {
                val players = shell.playbackDump().orEmpty().lineSequence()
                    .mapNotNull { line -> PLAYER_LINE.find(line)?.let { line to it } }
                    .toList()
                val pkgs = players
                    .filter { (line, m) -> m.groupValues[2] == "started" && isMediaLine(line) }
                    .flatMap { (_, m) ->
                        context.packageManager.getPackagesForUid(m.groupValues[1].toInt())
                            ?.toList().orEmpty()
                    }
                    .filter { it != context.packageName }
                    .toSet()
                val broken = players.isEmpty()   // 格式认不出：退回下一层
                main.post {
                    shizukuBroken = broken
                    shizukuPkgs = pkgs
                    if (broken) Log.w(TAG, "no player lines recognised, falling back")
                    notifyChanged()
                }
            } catch (t: Throwable) {
                Log.w(TAG, "playbackDump failed", t)
            }
        }
    }

    private fun isMediaLine(line: String): Boolean =
        USAGE.find(line)?.let { it.groupValues[1] in MEDIA_USAGES } ?: true

    private fun notifyChanged() {
        main.post {
            val context = app
            if (!started || context == null) return@post
            AutoMode.evaluate(context)
            onStateChanged?.invoke()
        }
    }
}
