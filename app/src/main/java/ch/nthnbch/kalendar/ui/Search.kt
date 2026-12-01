package ch.nthnbch.kalendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.nthnbch.kalendar.R
import ch.nthnbch.kalendar.data.Snapshot
import ch.nthnbch.kalendar.ical.Occurrence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.time.LocalDate

/** Lower case without accents, so that "cafe" finds "Café". */
fun searchKey(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/**
 * Events of the visible calendars whose title, place, notes or guests contain every word of [query],
 * two years either side of today. A series appears once, at its occurrence nearest to today.
 */
fun searchEvents(snapshot: Snapshot, query: String, today: LocalDate): List<Occurrence> {
    val words = searchKey(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val hits = snapshot.occurrences(today.minusYears(2), today.plusYears(2)).filter { o ->
        val e = o.event
        val haystack = searchKey(
            buildString {
                append(e.summary).append(' ').append(e.location).append(' ').append(e.description).append(' ')
                e.attendees.forEach { append(it.name).append(' ').append(it.email).append(' ') }
                append(e.organizer.orEmpty()).append(' ').append(e.organizerEmail.orEmpty())
            },
        )
        words.all { it in haystack }
    }
    val nearest = hits.groupBy { it.href }.values.map { series ->
        series.filter { !it.lastDay.isBefore(today) }.minByOrNull { it.start } ?: series.maxBy { it.start }
    }
    // What is coming first, then what is over, most recent first.
    val (upcoming, past) = nearest.partition { !it.lastDay.isBefore(today) }
    return (upcoming.sortedBy { it.start } + past.sortedByDescending { it.start }).take(300)
}

@Composable
fun SearchResults(
    snapshot: Snapshot, query: String, today: LocalDate, onOpen: (Occurrence) -> Unit,
    onSwipeEdit: (Occurrence) -> Unit, onSwipeDelete: (Occurrence) -> Unit,
) {
    val results by produceState<List<Occurrence>?>(null, snapshot, query) {
        if (query.isBlank()) {
            value = null
            return@produceState
        }
        delay(200) // typing: wait for a pause
        value = withContext(Dispatchers.Default) { searchEvents(snapshot, query, today) }
    }
    val list = results
    when {
        query.isBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.search_prompt), Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        list != null && list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.search_none), Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(list.orEmpty(), key = { it.href + it.startInstant.epochSecond }) { o ->
              androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    Format.fullDate(o.firstDay, withYear = o.firstDay.year != today.year),
                    Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
                )
                EventRow(snapshot, o, o.firstDay, onOpen, onSwipeEdit, onSwipeDelete)
              }
            }
        }
    }
}
