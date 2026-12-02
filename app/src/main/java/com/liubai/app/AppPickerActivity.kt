package com.liubai.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.liubai.app.ui.AppEntry
import com.liubai.app.ui.AppPickerScreen

/** 白名单：选择在哪些软件里显示（横屏、竖屏各一份）。 */
class AppPickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val portrait = intent.getBooleanExtra(EXTRA_PORTRAIT, false)
        val apps = mutableStateOf<List<AppEntry>?>(null)
        val initial = AutoMode.selectedApps(this, portrait)

        setContent {
            AppPickerScreen(
                title = if (portrait) "竖屏白名单" else "横屏白名单",
                apps = apps.value,
                initial = initial,
                onChange = { selected ->
                    prefs.edit()
                        .putStringSet(if (portrait) Prefs.APPS_P else Prefs.APPS, HashSet(selected))
                        .apply()
                },
                onBack = ::finish,
            )
        }

        Thread {
            val pm = packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = LinkedHashMap<String, AppEntry>()
            for (ri in pm.queryIntentActivities(main, 0)) {
                val pkg = ri.activityInfo.packageName
                if (pkg == packageName || pkg in list) continue
                list[pkg] = AppEntry(pkg, ri.loadLabel(pm).toString(), pkg in DefaultApps.all, ri)
            }
            runOnUiThread { apps.value = list.values.toList() }
        }.start()
    }

    companion object {
        /** true = 编辑竖屏白名单，缺省 / false = 横屏白名单。 */
        const val EXTRA_PORTRAIT = "portrait"
    }
}
