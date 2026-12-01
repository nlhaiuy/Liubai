package com.liubai.app

import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.liubai.app.ui.AppEntry
import com.liubai.app.ui.AppPickerScreen
import com.liubai.app.ui.LiubaiTheme
import java.util.Locale

/** 白名单：选择在哪些软件里显示。 */
class AppPickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val portrait = intent.getBooleanExtra(EXTRA_PORTRAIT, false)
        setContent {
            LiubaiTheme {
                AppPickerScreen(
                    title = if (portrait) "竖屏白名单" else "横屏白名单",
                    load = { loadApps() },
                    initial = { AutoMode.selectedApps(this, portrait) },
                    save = { selected ->
                        prefs.edit()
                            .putStringSet(if (portrait) Prefs.APPS_P else Prefs.APPS, HashSet(selected))
                            .apply()
                        AutoMode.evaluate(this)
                    },
                    back = ::finish,
                )
            }
        }
    }

    private fun loadApps(): List<AppEntry> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val found: List<ResolveInfo> = packageManager.queryIntentActivities(launcher, 0)
        return found
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != packageName }
            .map {
                val pkg = it.activityInfo.packageName
                val label = it.loadLabel(packageManager).toString()
                AppEntry(pkg, label, "$label $pkg".lowercase(Locale.ROOT), pkg in DefaultApps.all, it)
            }
    }

    companion object {
        const val EXTRA_PORTRAIT = "portrait"
    }
}
