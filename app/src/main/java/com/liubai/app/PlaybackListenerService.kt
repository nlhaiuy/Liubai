package com.liubai.app

import android.service.notification.NotificationListenerService

/** 只为拿到通知使用权以读取播放状态；不读取、不处理任何通知内容。 */
class PlaybackListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        PlaybackDetector.onListenerChanged()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        PlaybackDetector.onListenerChanged()
    }
}
