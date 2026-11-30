# 应用自己的类全部保留：系统组件、Shizuku 按类名反射启动的 ShellService、AIDL 接口。
# 压缩只作用在依赖库上。
-keep class com.liubai.app.** { *; }
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**
