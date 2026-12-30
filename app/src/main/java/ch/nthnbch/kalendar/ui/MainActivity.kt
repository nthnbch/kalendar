package ch.nthnbch.kalendar.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.nthnbch.kalendar.R
import ch.nthnbch.kalendar.data.InfomaniakAuth
import ch.nthnbch.kalendar.data.Repository
import ch.nthnbch.kalendar.data.Settings
import ch.nthnbch.kalendar.data.Updater

class MainActivity : AppCompatActivity() {

    /** Destination asked by a widget or a notification, until the screen has acted on it. */
    private var link by mutableStateOf<Link?>(null)

    /** Result of the Infomaniak sign-in page, until the login screen has acted on it. */
    private var redirect by mutableStateOf<InfomaniakAuth.Redirect?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            link = Links.parse(intent)
            if (intent.getBooleanExtra(Updater.EXTRA_SETTINGS, false)) Updater.openSettings.value = true
            redirect = InfomaniakAuth.redirectFrom(this, intent)
        }
        val repository = Repository.get(this)
        setContent {
            KalendiumTheme {
                val account by repository.account.collectAsStateWithLifecycle()
                when {
                    account == null -> LoginScreen(repository, redirect, onRedirectHandled = { redirect = null })
                    Settings.appLock(this) && !AppLock.unlocked -> LockScreen()
                    else -> HomeScreen(repository, link, onLinkHandled = { link = null })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // With the lock on, the app switcher must not show the calendar either.
        if (Settings.appLock(this)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStop() {
        super.onStop()
        // Rotating the screen stops the activity too, but must not ask for the fingerprint again.
        if (!isChangingConfigurations) AppLock.unlocked = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Links.parse(intent)?.let { link = it }
        if (intent.getBooleanExtra(Updater.EXTRA_SETTINGS, false)) Updater.openSettings.value = true
        InfomaniakAuth.redirectFrom(this, intent)?.let { redirect = it }
    }
}

/** The app name and the settings title, the only texts in DominiumFraktur. */
internal val BrandTitle = TextStyle(fontFamily = FontFamily(Font(R.font.dominiumfraktur_bold, FontWeight.Bold)), fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 36.sp)

@Composable
fun KalendiumTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFF8DC8FF), secondary = Color(0xFFFF8FB6))
        else -> lightColorScheme(primary = Color(0xFF0A5FD8), secondary = Color(0xFFD81B60))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
