package ch.nthnbch.kalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The settings page of the Dominium apps: the same file in every app. Reference: tokens/android/SettingsCards.kt in the design system.

private val CARD = RoundedCornerShape(21.dp)
private val BUTTON = RoundedCornerShape(13.dp)
private val ROW = Modifier.fillMaxWidth().heightIn(min = 55.dp).padding(horizontal = 21.dp, vertical = 8.dp)

// The sizes are set here, not taken from the app's theme: the page must look the same in every app.
private val titleStyle: TextStyle @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = 0.sp).even()
private val noteStyle: TextStyle @Composable get() = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp).even()
private val labelStyle: TextStyle @Composable get() = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp).even()

private fun TextStyle.even() = copy(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None), platformStyle = PlatformTextStyle(includeFontPadding = false))

/** A titled card holding related settings. */
@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title, Modifier.padding(start = 21.dp, top = 34.dp, bottom = 8.dp).semantics { heading() },
        style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column(
        Modifier.fillMaxWidth().clip(CARD).background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CARD).padding(vertical = 8.dp),
        content = content,
    )
}

/** Free content, aligned with the rows. */
@Composable
internal fun SettingsInfo(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 21.dp, vertical = 8.dp), content = content)

@Composable
internal fun SettingsInfo(title: String, note: String? = null) = SettingsInfo {
    SettingsTitle(title)
    if (note != null) SettingsNote(note)
}

@Composable
internal fun SettingsTitle(text: String, danger: Boolean = false) =
    Text(text, style = titleStyle, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)

@Composable
internal fun SettingsNote(text: String, error: Boolean = false) =
    Text(text, style = noteStyle, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)

/** One choice among a few, always with its name above. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> SettingsChoice(title: String?, options: List<Pair<T, String>>, selected: T, note: String? = null, onSelect: (T) -> Unit) = SettingsInfo {
    if (title != null) SettingsTitle(title)
    if (note != null) SettingsNote(note)
    val colors = FilterChipDefaults.filterChipColors(
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer, selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> FilterChip(value == selected, { onSelect(value) }, { Text(label, style = labelStyle) }, shape = CircleShape, colors = colors,
            border = if (value == selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) }
    }
}

@Composable
internal fun SettingsToggle(title: String, note: String?, checked: Boolean, enabled: Boolean = true, error: Boolean = false, onChange: (Boolean) -> Unit) {
    // The whole row is the switch: a bigger target, and one single item for a screen reader.
    Row(Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange).then(ROW), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 13.dp)) {
            SettingsTitle(title)
            if (note != null) SettingsNote(note, error)
        }
        Switch(checked, null, enabled = enabled)
    }
}

/** Opens something ([arrow]) or acts at once. */
@Composable
internal fun SettingsNav(title: String, note: String? = null, arrow: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.clickable(role = Role.Button, onClick = onClick).then(ROW), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SettingsTitle(title, danger)
            if (note != null) SettingsNote(note)
        }
        if (arrow) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The only button of the page: outlined, or filled when it is the next thing to do ([primary]). */
@Composable
internal fun SettingsButton(text: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val place = Modifier.padding(top = 8.dp)
    if (primary) Button(onClick, place, enabled, BUTTON) { Text(text, style = labelStyle) }
    else OutlinedButton(onClick, place, enabled, BUTTON, ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) { Text(text, style = labelStyle) }
}

/** Work in progress; without a value, the length is unknown. */
@Composable
internal fun SettingsProgress(value: Float? = null) {
    val place = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    if (value == null) LinearProgressIndicator(place) else LinearProgressIndicator({ value }, place)
}
