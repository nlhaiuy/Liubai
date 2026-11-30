package com.liubai.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/** 开机 / 升级后按设置恢复遮罩。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AutoMode.evaluate(context)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Updater.cleanup(context)
        UpdateJobService.schedule(context, Updater.auto(context))
        // 等 Shizuku 连接就绪后自动补开无障碍
        val pending = goAsync()
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                ShizukuGrant.restoreAccessibility(app)
            } finally {
                pending.finish()
            }
        }, 4000)
    }
}
