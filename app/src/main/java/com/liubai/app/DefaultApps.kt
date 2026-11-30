package com.liubai.app

/** 默认白名单：常见视频 / 番剧 / 直播软件（没安装的会被忽略）。 */
object DefaultApps {
    val all: Set<String> = linkedSetOf(
        // —— 综合视频 ——
        "tv.danmaku.bili",               // 哔哩哔哩
        "com.bilibili.app.in",           // 哔哩哔哩国际版
        "com.bilibili.app.blue",         // 哔哩哔哩概念版
        "tv.danmaku.bilibilihd",         // 哔哩哔哩 HD
        "com.qiyi.video",                // 爱奇艺
        "com.tencent.qqlive",            // 腾讯视频
        "com.youku.phone",               // 优酷
        "com.hunantv.imgo.activity",     // 芒果TV
        "com.cmcc.cmvideo",              // 咪咕视频
        "com.ss.android.ugc.aweme",      // 抖音
        "com.ss.android.article.video",  // 西瓜视频
        "com.smile.gifmaker",            // 快手
        "com.meizu.media.video",         // 魅族视频
        "com.google.android.youtube",    // YouTube
        "com.netflix.mediaclient",       // Netflix
        // —— 本地播放器 ——
        "org.videolan.vlc",              // VLC
        "com.mxtech.videoplayer.ad",     // MX Player
        "com.mxtech.videoplayer.pro",    // MX Player 专业版
        // —— 看番 ——
        "me.him188.ani",                 // Animeko
        "app.anich",                     // AniCh
        "com.predidit.kazumi",           // Kazumi
        "tw.com.gamer.android.animad",   // 巴哈姆特动画疯
        // —— 直播 ——
        "com.xycz.simple_live",          // Simple Live
        "com.slotsun.slive",             // SLive
        "air.tv.douyu.android",          // 斗鱼
        "com.duowan.kiwi",               // 虎牙
        "com.netease.cc",                // 网易CC
        "tv.twitch.android.app",         // Twitch
        "net.quetta.browser",            // Quetta 浏览器
        // —— 更多国内视频 ——
        "com.sohu.sohuvideo",            // 搜狐视频
        "com.baidu.haokan",              // 好看视频
        "com.baidu.video",               // 百度视频
        "com.letv.android.client",       // 乐视视频
        "com.pplive.androidphone",       // PP视频
        "com.cctv.yangshipin.app.androidp", // 央视频
        "com.tencent.weishi",            // 微视
        "com.ss.android.ugc.aweme.lite", // 抖音极速版
        "com.ss.android.ugc.live",       // 抖音火山版
        "com.kuaishou.nebula",           // 快手极速版
        "com.tencent.qqlivepad",         // 腾讯视频 HD
        "com.qiyi.video.pad",            // 爱奇艺 HD
        // —— 海外 / 本地影音 ——
        "com.disney.disneyplus",         // Disney+
        "com.amazon.avod.thirdpartyclient", // Prime Video
        "com.plexapp.android",           // Plex
        "org.xbmc.kodi",                 // Kodi
        "org.jellyfin.mobile",           // Jellyfin
        "com.mb.android",                // Emby
        "org.schabi.newpipe",            // NewPipe
        "app.revanced.android.youtube",  // YouTube（ReVanced）
    )
}
