package ch.nthnbch.kalendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.nthnbch.kalendar.BuildConfig
import ch.nthnbch.kalendar.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private class Release(val version: String, val date: LocalDate, val notes: Int)

/** Newest first. The notes are string arrays, so each language carries its own text. */
private val RELEASES = listOf(
    Release("1.6.5", LocalDate.of(2026, 12, 30), R.array.changelog_1_6_5),
    Release("1.6.4", LocalDate.of(2026, 12, 30), R.array.changelog_1_6_4),
    Release("1.6.3", LocalDate.of(2026, 12, 30), R.array.changelog_1_6_3),
    Release("1.6.2", LocalDate.of(2026, 12, 29), R.array.changelog_1_6_2),
    Release("1.6.0", LocalDate.of(2026, 12, 28), R.array.changelog_1_6_0),
    Release("1.5.2", LocalDate.of(2026, 12, 28), R.array.changelog_1_5_2),
    Release("1.5.0", LocalDate.of(2026, 12, 1), R.array.changelog_1_5_0),
    Release("1.4.2", LocalDate.of(2026, 12, 1), R.array.changelog_1_4_2),
    Release("1.4.1", LocalDate.of(2026, 12, 1), R.array.changelog_1_4_1),
    Release("1.4.0", LocalDate.of(2026, 11, 16), R.array.changelog_1_4_0),
    Release("1.3.0", LocalDate.of(2026, 11, 16), R.array.changelog_1_3_0),
    Release("1.2.1", LocalDate.of(2026, 11, 16), R.array.changelog_1_2_1),
    Release("1.2.0", LocalDate.of(2026, 11, 15), R.array.changelog_1_2_0),
    Release("1.1.1", LocalDate.of(2026, 11, 13), R.array.changelog_1_1_1),
    Release("1.1.0", LocalDate.of(2026, 11, 13), R.array.changelog_1_1_0),
    Release("1.0.0", LocalDate.of(2026, 11, 13), R.array.changelog_1_0_0),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose, Modifier.size(55.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cancel)) } },
                title = { Text(stringResource(R.string.settings_changelog), fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for (release in RELEASES) {
                val current = release.version == BuildConfig.VERSION_NAME
                Surface(
                    Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                    color = if (current) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(release.version, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(release.date.format(dateFormat), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        for (note in stringArrayResource(release.notes)) {
                            Row {
                                Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text(note, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
