package com.uncamporojo.hipatia

import android.app.UiModeManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.uncamporojo.hipatia.data.local.HipatiaPreferencesManager
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import com.uncamporojo.hipatia.ui.HipatiaAppRoot
import com.uncamporojo.hipatia.ui.HipatiaAppShell
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        installFirebaseAppCheck()
        HipatiaHttpClient.init(applicationContext)
        com.uncamporojo.hipatia.data.network.BackgroundChallengeSolver.init(applicationContext)
        com.uncamporojo.hipatia.data.network.BackgroundChallengeSolver.attachHostActivity(this)
        val preferencesManager = HipatiaPreferencesManager(applicationContext)
        val initialThemeMode = preferencesManager.loadPreferences().themeMode
        syncApplicationNightMode(initialThemeMode)

        setContent {
            var themeMode by remember { mutableStateOf(initialThemeMode) }
            LaunchedEffect(themeMode) {
                syncApplicationNightMode(themeMode)
            }
            HipatiaTheme(themeMode = themeMode) {
                HipatiaAppRoot(
                    themeMode = themeMode,
                    onThemeModeChange = { nextMode ->
                        themeMode = nextMode
                        preferencesManager.saveThemeMode(nextMode)
                    }
                )
            }
        }
    }

    private fun installFirebaseAppCheck() {
        runCatching {
            FirebaseApp.initializeApp(applicationContext)
            val factory: AppCheckProviderFactory = if (BuildConfig.DEBUG) {
                val clazz = Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
                clazz.getMethod("getInstance").invoke(null) as AppCheckProviderFactory
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory)
        }
    }

    private fun syncApplicationNightMode(themeMode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
        val currentNightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val desiredNightMode = when (themeMode) {
            ThemeMode.LIGHT_PAPYRUS -> {
                if (currentNightMask == Configuration.UI_MODE_NIGHT_NO) return
                UiModeManager.MODE_NIGHT_NO
            }
            ThemeMode.DARK_LIBRARY -> {
                if (currentNightMask == Configuration.UI_MODE_NIGHT_YES) return
                UiModeManager.MODE_NIGHT_YES
            }
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        }
        runCatching { uiModeManager.setApplicationNightMode(desiredNightMode) }
    }

    override fun onDestroy() {
        com.uncamporojo.hipatia.data.network.BackgroundChallengeSolver.detachHostActivity(this)
        super.onDestroy()
    }
}

@Preview(showBackground = true)
@Composable
fun HipatiaAppPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        HipatiaAppShell(
            themeMode = ThemeMode.LIGHT_PAPYRUS,
            onThemeModeChange = {}
        )
    }
}
