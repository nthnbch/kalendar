package ch.nthnbch.kalendar.ui

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.nthnbch.kalendar.data.SyncWorker
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import ch.nthnbch.kalendar.BuildConfig
import ch.nthnbch.kalendar.R
import ch.nthnbch.kalendar.data.Repository
import ch.nthnbch.kalendar.data.Settings
import ch.nthnbch.kalendar.data.Updater
import kotlinx.coroutines.launch
import ch.nthnbch.kalendar.data.Settings.Theme

/** Native names: a language must stay recognisable whatever the app is currently set to. */
private val LANGUAGE_NAMES = mapOf("en" to "English", "fr" to "Français", "de" to "Deutsch", "es" to "Español", "it" to "Italiano")

/** [showUpdate]: opened from the notification of a new version, so straight to the install button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(repository: Repository, showUpdate: Boolean, onClose: () -> Unit) {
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
    val account by repository.account.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmSignOut by remember { mutableStateOf(false) }
    var autoUpdate by remember { mutableStateOf(Settings.updateCheck(context)) }

    val system = stringResource(R.string.settings_system)
    val uri = LocalUriHandler.current
    fun open(url: String) { runCatching { uri.openUri(url) } }

    val scroll = rememberScrollState()
    LaunchedEffect(showUpdate) {
        if (!showUpdate) return@LaunchedEffect
        // Waits for the page to be measured, then goes to its last card.
        snapshotFlow { scroll.maxValue }.first { it in 1 until Int.MAX_VALUE }
        scroll.scrollTo(scroll.maxValue)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose, Modifier.size(55.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cancel)) } },
                title = { Text(stringResource(R.string.settings), style = BrandTitle) },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(horizontal = 21.dp).padding(bottom = 34.dp)) {
            SettingsGroup(stringResource(R.string.settings_appearance)) {
                SettingsChoice(stringResource(R.string.settings_theme), Theme.entries.map { it to stringResource(themeName(it)) }, theme) {
                    theme = it
                    Settings.setTheme(context, it)
                }
                SettingsChoice(stringResource(R.string.settings_language), listOf<Pair<String?, String>>(null to system) + Settings.LANGUAGES.map { it to LANGUAGE_NAMES.getValue(it) }, language) {
                    language = it
                    Settings.setLanguage(it)
                }
            }

            SettingsGroup(stringResource(R.string.settings_calendar)) {
                SettingsChoice(stringResource(R.string.settings_first_day), listOf(0, 1, 6, 7).map { it to (if (it == 0) system else dayName(it)) }, firstDay) {
                    firstDay = it
                    Settings.setFirstDay(context, it)
                }
                SettingsToggle(stringResource(R.string.settings_week_numbers), stringResource(R.string.settings_week_numbers_hint), weekNumbers) {
                    weekNumbers = it
                    Settings.setWeekNumbers(context, it)
                }
                SettingsToggle(stringResource(R.string.settings_replies), stringResource(R.string.settings_replies_hint), replies) {
                    replies = it
                    Settings.setNotifyReplies(context, it)
                }
                SettingsNav(stringResource(R.string.settings_sync_setup), Settings.SYNC_SETUP_URL.removePrefix("https://").trimEnd('/')) { open(Settings.SYNC_SETUP_URL) }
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

            SettingsGroup(stringResource(R.string.settings_account)) {
                account?.let { SettingsInfo(it.label, it.server.removePrefix("https://").trimEnd('/')) }
                SettingsNav(stringResource(R.string.sign_out), arrow = false, danger = true) { confirmSignOut = true }
            }

            SettingsGroup(stringResource(R.string.settings_updates)) {
                UpdateRow(showUpdate)
                SettingsToggle(stringResource(R.string.settings_update_auto), stringResource(R.string.settings_update_auto_hint), autoUpdate) {
                    autoUpdate = it
                    Settings.setUpdateCheck(context, it)
                }
                SettingsNav(stringResource(R.string.settings_changelog)) { showChangelog = true }
                SettingsNav(stringResource(R.string.settings_source), Settings.REPO_URL.removePrefix("https://")) { open(Settings.REPO_URL) }
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.sign_out_title)) },
            text = { Text(stringResource(R.string.sign_out_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    SyncWorker.cancel(context)
                    scope.launch { repository.signOut() }
                }) { Text(stringResource(R.string.sign_out)) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.cancel)) } },
        )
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
private fun UpdateRow(checkNow: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    suspend fun check() {
        state = UpdateState.Checking
        val latest = Updater.latest()
        state = when {
            latest == null -> UpdateState.Failed
            Updater.isNewer(latest) -> UpdateState.Available(latest)
            else -> UpdateState.UpToDate
        }
    }
    LaunchedEffect(checkNow) { if (checkNow) check() }
    val status = when (val s = state) {
        UpdateState.Idle -> null
        UpdateState.Checking -> stringResource(R.string.update_checking)
        UpdateState.UpToDate -> stringResource(R.string.update_uptodate)
        is UpdateState.Available -> stringResource(R.string.update_version_available, s.release.version)
        UpdateState.Downloading -> stringResource(R.string.update_downloading)
        UpdateState.Failed -> stringResource(R.string.update_error)
    }
    SettingsInfo {
        SettingsTitle(stringResource(R.string.settings_version) + " " + BuildConfig.VERSION_NAME)
        if (status != null) SettingsNote(status, error = state is UpdateState.Failed)
        when (val current = state) {
            UpdateState.Checking, UpdateState.Downloading -> SettingsProgress()
            is UpdateState.Available -> SettingsButton(stringResource(R.string.update_install), primary = true) {
                scope.launch {
                    state = UpdateState.Downloading
                    state = runCatching { Updater.install(context, Updater.download(context, current.release)) }
                        .fold({ current }, { UpdateState.Failed })
                }
            }
            else -> SettingsButton(stringResource(R.string.update_check)) { scope.launch { check() } }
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
