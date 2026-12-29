package ch.nthnbch.kalendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.nthnbch.kalendar.BuildConfig
import ch.nthnbch.kalendar.R
import ch.nthnbch.kalendar.data.Settings
import ch.nthnbch.kalendar.data.Updater
import kotlinx.coroutines.launch
import ch.nthnbch.kalendar.data.Settings.Theme

/** DominiumFraktur, for the settings title. */
private val BrandTitle = TextStyle(fontFamily = FontFamily(Font(R.font.dominiumfraktur_bold, FontWeight.Bold)), fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 36.sp)

/** Native names: a language must stay recognisable whatever the app is currently set to. */
private val LANGUAGE_NAMES = mapOf("en" to "English", "fr" to "Français", "de" to "Deutsch", "es" to "Español", "it" to "Italiano")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var showChangelog by remember { mutableStateOf(false) }
    if (showChangelog) {
        ChangelogScreen(onClose = { showChangelog = false })
        return
    }
    BackHandler(onBack = onClose)

    var theme by remember { mutableStateOf(Settings.theme(context)) }
    var language by remember { mutableStateOf(Settings.language()) }
    var lock by remember { mutableStateOf(Settings.appLock(context)) }
    var lockUnavailable by remember { mutableStateOf(false) }
    var replies by remember { mutableStateOf(Settings.notifyReplies(context)) }
    var firstDay by remember { mutableStateOf(Settings.firstDayChoice()) }
    var weekNumbers by remember { mutableStateOf(Settings.weekNumbers()) }
    var autoUpdate by remember { mutableStateOf(Settings.updateCheck(context)) }

    val system = stringResource(R.string.settings_system)
    val uri = LocalUriHandler.current
    fun open(url: String) { runCatching { uri.openUri(url) } }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cancel)) } },
                title = { Text(stringResource(R.string.settings), style = BrandTitle) },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 21.dp).padding(bottom = 34.dp)) {
            SettingsGroup(stringResource(R.string.settings_appearance)) {
                SettingsInfo(stringResource(R.string.settings_theme))
                SettingsChips(Theme.entries.map { it to stringResource(themeName(it)) }, theme) {
                    theme = it
                    Settings.setTheme(context, it)
                }
                SettingsInfo(stringResource(R.string.settings_language))
                SettingsChips(listOf<Pair<String?, String>>(null to system) + Settings.LANGUAGES.map { it to LANGUAGE_NAMES.getValue(it) }, language) {
                    language = it
                    Settings.setLanguage(it)
                }
            }

            SettingsGroup(stringResource(R.string.settings_calendar)) {
                SettingsInfo(stringResource(R.string.settings_first_day))
                SettingsChips(listOf(0, 1, 6, 7).map { it to (if (it == 0) system else dayName(it)) }, firstDay) {
                    firstDay = it
                    Settings.setFirstDay(context, it)
                }
                SettingsToggle(stringResource(R.string.settings_week_numbers), stringResource(R.string.settings_week_numbers_hint), weekNumbers) {
                    weekNumbers = it
                    Settings.setWeekNumbers(context, it)
                }
                SettingsNav(stringResource(R.string.settings_sync_setup), Settings.SYNC_SETUP_URL.removePrefix("https://").trimEnd('/')) { open(Settings.SYNC_SETUP_URL) }
            }

            SettingsGroup(stringResource(R.string.settings_notifications)) {
                SettingsToggle(stringResource(R.string.settings_replies), stringResource(R.string.settings_replies_hint), replies) {
                    replies = it
                    Settings.setNotifyReplies(context, it)
                }
            }

            SettingsGroup(stringResource(R.string.settings_security)) {
                SettingsToggle(
                    stringResource(R.string.settings_lock),
                    if (lockUnavailable) stringResource(R.string.settings_lock_unavailable) else stringResource(R.string.settings_lock_hint),
                    lock,
                    error = lockUnavailable,
                ) { wanted ->
                    val activity = context.findActivity()
                    when {
                        !wanted -> {
                            lock = false
                            Settings.setAppLock(context, false)
                        }
                        activity == null || !AppLock.available(context) -> lockUnavailable = true
                        else -> {
                            lockUnavailable = false
                            // Prove it works before turning it on, so nobody locks themselves out.
                            AppLock.authenticate(activity, context.getString(R.string.lock_title)) {
                                lock = true
                                AppLock.unlocked = true
                                Settings.setAppLock(context, true)
                            }
                        }
                    }
                }
            }

            SettingsGroup(stringResource(R.string.settings_updates)) {
                UpdateRow()
                SettingsToggle(stringResource(R.string.settings_update_auto), stringResource(R.string.settings_update_auto_hint), autoUpdate) {
                    autoUpdate = it
                    Settings.setUpdateCheck(context, it)
                }
                SettingsNav(stringResource(R.string.settings_changelog)) { showChangelog = true }
                SettingsNav(stringResource(R.string.settings_source), Settings.REPO_URL.removePrefix("https://")) { open(Settings.REPO_URL) }
            }
        }
    }
}

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Updater.Release) : UpdateState
    data object Downloading : UpdateState
    data object Failed : UpdateState
}

/** "Check for updates", then "Download and install" when GitHub has a newer release. */
@Composable
private fun UpdateRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    val status = when (val s = state) {
        UpdateState.Idle -> null
        UpdateState.Checking -> stringResource(R.string.update_checking)
        UpdateState.UpToDate -> stringResource(R.string.update_uptodate)
        is UpdateState.Available -> stringResource(R.string.update_version_available, s.release.version)
        UpdateState.Downloading -> stringResource(R.string.update_downloading)
        UpdateState.Failed -> stringResource(R.string.update_error)
    }
    SettingsInfo {
        Text(stringResource(R.string.settings_version) + " " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodyLarge)
        if (status != null) SettingsNote(status, error = state is UpdateState.Failed)
        val below = Modifier.padding(top = 8.dp)
        when (val current = state) {
            UpdateState.Checking, UpdateState.Downloading -> LinearProgressIndicator(below.fillMaxWidth())
            is UpdateState.Available -> Button({
                scope.launch {
                    state = UpdateState.Downloading
                    state = runCatching { Updater.install(context, Updater.download(context, current.release)) }
                        .fold({ current }, { UpdateState.Failed })
                }
            }, below) { Text(stringResource(R.string.update_install)) }
            else -> OutlinedButton({
                scope.launch {
                    state = UpdateState.Checking
                    val latest = Updater.latest()
                    state = when {
                        latest == null -> UpdateState.Failed
                        Updater.isNewer(latest) -> UpdateState.Available(latest)
                        else -> UpdateState.UpToDate
                    }
                }
            }, below) { Text(stringResource(R.string.update_check)) }
        }
    }
}

private fun themeName(theme: Theme): Int = when (theme) {
    Theme.SYSTEM -> R.string.settings_system
    Theme.LIGHT -> R.string.settings_theme_light
    Theme.DARK -> R.string.settings_theme_dark
}

private fun dayName(isoDay: Int): String =
    java.time.DayOfWeek.of(isoDay).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
        .replaceFirstChar { it.titlecase(java.util.Locale.getDefault()) }
