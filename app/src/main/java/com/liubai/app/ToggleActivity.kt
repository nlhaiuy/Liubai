package com.liubai.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/** 无界面的总开关（桌面长按菜单 / 控制中心磁贴用）。 */
class ToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when {
            AutoMode.isMaster(this) -> AutoMode.setMaster(this, false)
            Settings.canDrawOverlays(this) -> AutoMode.setMaster(this, true)
            else -> {
                Toast.makeText(this, "请先允许悬浮窗权限", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            }
        }
        finish()
    }
}
