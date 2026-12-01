package com.liubai.app

import android.content.Context
import android.content.Intent

/** 设置变了：让正在显示的遮罩立刻刷新。 */
fun Context.applyToMask() {
    // 服务正在运行时让它原地更新（不重启、不重建），拖动微调才不会闪
    if (MaskService.running && !MaskService.refresh()) {
        startForegroundService(Intent(this, MaskService::class.java))
    }
    AutoMode.evaluate(this)
}
