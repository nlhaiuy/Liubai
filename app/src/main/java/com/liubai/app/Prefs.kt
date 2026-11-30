package com.liubai.app

import android.content.Context
import android.content.SharedPreferences

/** 偏好的键名与旧版完全一致，覆盖升级不丢设置。 */
object Prefs {
    const val NAME = "mask_prefs"
    const val RATIO = "ratio"          // 横屏视频宽高比
    const val OFFSET = "offset"        // 横屏微调(dp)，正数 = 遮罩变宽
    const val LAYERS = "layers"        // 每侧叠几层：1 = 标准，3 = 加强
    const val PORTRAIT = "portrait"    // 是否开启竖屏遮罩
    const val SHIFT_P = "shift_p"      // 竖屏微调(dp)，正数 = 视频往上移
    const val POS_P = "pos_p"          // 竖屏视频位置：0 贴顶，0.5 居中，-1 状态栏下
    const val MASTER = "master"        // 总开关
    const val WHITELIST = "auto"       // 白名单模式
    const val APPS = "auto_apps"       // 横屏白名单
    const val APPS_P = "auto_apps_p"   // 竖屏白名单，没单独设置过时沿用横屏
    const val PLAY_ONLY = "play_only"  // 仅播放时显示
    const val UPDATE_AUTO = "update_auto"
    const val UPDATE_LAST = "update_last_check"

    const val DEFAULT_RATIO = 16f / 9f
    const val RATIO_4_3 = 4f / 3f
    const val DEFAULT_LAYERS = 1
    const val MAX_LAYERS = 6
    const val POS_CENTER = 0.5f
    const val POS_TOP = 0.252f         // 视频顶边在屏幕高度约 19% 处（直播间布局）
    const val POS_STATUS = -1f         // 视频顶边紧贴状态栏下沿
    const val MAX_OFFSET = 100         // 横屏微调上限(dp)
}

val Context.prefs: SharedPreferences
    get() = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
