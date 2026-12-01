package ch.nthnbch.kalendar.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.nthnbch.kalendar.R
import ch.nthnbch.kalendar.data.Settings
import ch.nthnbch.kalendar.data.Snapshot
import ch.nthnbch.kalendar.ical.Occurrence
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private const val GRID_PAGES = 2400
private const val GRID_HOME = GRID_PAGES / 2
private val HOUR_HEIGHT = 52.dp
private val GUTTER = 42.dp
/** An event shorter than this is still drawn this tall, so that it can be read and tapped. */
private const val MIN_MINUTES = 30

/**
 * Week (7 days) or day (1 day) as hours on a vertical axis. One page per period; the hour axis scrolls
 * with all pages together, so swiping sideways keeps the time of day in view.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimeGridView(
    snapshot: Snapshot, today: LocalDate, selected: LocalDate, days: Int,
    onSelect: (LocalDate) -> Unit, onOpen: (Occurrence) -> Unit,
) {
    val origin = remember(days) { if (days == 7) Format.weekStart(today) else today }
    fun startAt(page: Int): LocalDate = origin.plusDays(((page - GRID_HOME) * days).toLong())
    fun pageOf(date: LocalDate): Int {
        val from = if (days == 7) Format.weekStart(date) else date
        return GRID_HOME + Math.floorDiv(ChronoUnit.DAYS.between(origin, from), days.toLong()).toInt()
    }

    val pager = rememberPagerState(initialPage = pageOf(selected)) { GRID_PAGES }
    val scroll = rememberScrollState()
    val density = LocalDensity.current

    // Opens at the morning (or a little before now when looking at today) instead of at midnight.
    var positioned by remember { mutableStateOf(false) }
    LaunchedEffect(scroll.maxValue) {
        if (!positioned && scroll.maxValue > 0) {
            val hour = if (today == selected) (LocalTime.now().hour - 1).coerceAtLeast(0) else 7
            scroll.scrollTo(with(density) { (HOUR_HEIGHT * hour).roundToPx() }.coerceAtMost(scroll.maxValue))
            positioned = true
        }
    }

    LaunchedEffect(pager.settledPage) {
        val first = startAt(pager.settledPage)
        val last = first.plusDays(days - 1L)
        if (selected.isBefore(first) || selected.isAfter(last)) onSelect(if (today in first..last) today else first)
    }
    LaunchedEffect(selected) {
        val page = pageOf(selected)
        if (page != pager.currentPage && !pager.isScrollInProgress) pager.animateScrollToPage(page)
    }

    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
        GridPage(snapshot, startAt(page), days, today, selected, scroll, onSelect, onOpen)
    }
}

@Composable
private fun GridPage(
    snapshot: Snapshot, first: LocalDate, days: Int, today: LocalDate, selected: LocalDate,
    scroll: androidx.compose.foundation.ScrollState, onSelect: (LocalDate) -> Unit, onOpen: (Occurrence) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val occurrences = rememberOccurrences(snapshot, first, first.plusDays(days.toLong())).orEmpty()
    val dates = (0 until days).map { first.plusDays(it.toLong()) }

    Column(Modifier.fillMaxSize()) {
        // Day headers, with the week number above the hour axis.
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Box(Modifier.width(GUTTER).padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
                if (days == 7 && Settings.weekNumbers()) {
                    Text(
                        stringResource(R.string.week_short, Format.weekNumber(first)),
                        style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                    )
                }
            }
            for (day in dates) {
                val isToday = day == today
                Column(Modifier.weight(1f).clickable { onSelect(day) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        Format.weekdayShort(day.dayOfWeek).uppercase(), style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) colors.primary else colors.onSurfaceVariant,
                    )
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).then(
                            when {
                                isToday -> Modifier.background(colors.primary)
                                day == selected && days > 1 -> Modifier.border(1.5.dp, colors.primary, CircleShape)
                                else -> Modifier
                            },
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            day.dayOfMonth.toString(), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = if (isToday) colors.onPrimary else colors.onSurface,
                        )
                    }
                }
            }
        }

        // All-day events, above the hours.
        val allDay = occurrences.filter { it.allDay }
        if (allDay.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Box(Modifier.width(GUTTER))
                for (day in dates) {
                    val ofDay = allDay.filter { it.covers(day) }
                    Column(Modifier.weight(1f).padding(horizontal = 1.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (o in ofDay.take(3)) {
                            Text(
                                o.event.summary.ifBlank { stringResource(R.string.untitled) },
                                Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(4.dp))
                                    .background(snapshot.colorOf(o).copy(alpha = 0.85f)).clickable { onOpen(o) }
                                    .padding(horizontal = 4.dp),
                                fontSize = 11.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Clip, color = Color.White,
                            )
                        }
                        if (ofDay.size > 3) Text("+${ofDay.size - 3}", fontSize = 10.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
        HorizontalDivider()

        val lineColor = colors.outlineVariant
        Box(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)) {
            Row(
                Modifier.fillMaxWidth().height(HOUR_HEIGHT * 24).drawBehind {
                    val hour = HOUR_HEIGHT.toPx()
                    for (h in 0..23) drawLine(lineColor, Offset(GUTTER.toPx(), h * hour), Offset(size.width, h * hour), 1f)
                },
            ) {
                HourLabels()
                for (day in dates) {
                    DayColumn(snapshot, day, occurrences.filter { !it.allDay && it.covers(day) }, day == today, onOpen, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun HourLabels() {
    val context = LocalContext.current
    Box(Modifier.width(GUTTER).fillMaxHeight()) {
        for (h in 1..23) {
            Text(
                Format.time(context, LocalTime.of(h, 0)),
                Modifier.offset(y = HOUR_HEIGHT * h - 7.dp).width(GUTTER - 4.dp), fontSize = 9.sp, lineHeight = 12.sp,
                textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}

private class Placed(val o: Occurrence, val from: Int, val to: Int, var lane: Int = 0, var lanes: Int = 1)

/** Side-by-side lanes for events that overlap in time, so that none hides another. */
private fun place(day: LocalDate, occurrences: List<Occurrence>): List<Placed> {
    val zone = ZoneId.systemDefault()
    val dayStart = day.atStartOfDay(zone)
    val placed = occurrences.map { o ->
        val from = Duration.between(dayStart, o.start).toMinutes().toInt().coerceIn(0, 1439)
        val to = Duration.between(dayStart, o.end).toMinutes().toInt().coerceIn(0, 1440)
        Placed(o, from, maxOf(to, minOf(from + MIN_MINUTES, 1440)))
    }.sortedWith(compareBy({ it.from }, { -it.to }))

    var cluster = ArrayList<Placed>()
    var clusterEnd = 0
    val laneEnds = ArrayList<Int>()
    fun close() {
        cluster.forEach { it.lanes = laneEnds.size.coerceAtLeast(1) }
        cluster = ArrayList()
        laneEnds.clear()
    }
    for (p in placed) {
        if (cluster.isNotEmpty() && p.from >= clusterEnd) close()
        var lane = laneEnds.indexOfFirst { it <= p.from }
        if (lane < 0) {
            lane = laneEnds.size
            laneEnds.add(p.to)
        } else {
            laneEnds[lane] = p.to
        }
        p.lane = lane
        cluster.add(p)
        clusterEnd = maxOf(clusterEnd, p.to)
    }
    close()
    return placed
}

@Composable
private fun DayColumn(
    snapshot: Snapshot, day: LocalDate, occurrences: List<Occurrence>, isToday: Boolean,
    onOpen: (Occurrence) -> Unit, modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val placed = remember(day, occurrences) { place(day, occurrences) }
    BoxWithConstraints(modifier.drawBehind { drawLine(colors.outlineVariant, Offset(0f, 0f), Offset(0f, size.height), 1f) }) {
        for (p in placed) {
            val color = snapshot.colorOf(p.o)
            val width = maxWidth / p.lanes
            Column(
                Modifier.offset(x = width * p.lane, y = HOUR_HEIGHT * (p.from / 60f))
                    .width(width - 1.dp).height(HOUR_HEIGHT * ((p.to - p.from) / 60f) - 1.dp)
                    .clip(RoundedCornerShape(5.dp)).background(colors.surface).background(color.copy(alpha = 0.28f))
                    .clickable { onOpen(p.o) }
                    .drawBehind { drawRect(color, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) }
                    .padding(start = 6.dp, end = 2.dp, top = 1.dp),
            ) {
                Text(
                    p.o.event.summary.ifBlank { stringResource(R.string.untitled) },
                    fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, color = colors.onSurface,
                    maxLines = if (p.to - p.from >= 60) 3 else 1, overflow = TextOverflow.Ellipsis,
                )
                if (p.to - p.from >= 60) {
                    Text(
                        Format.time(context, p.o.start), fontSize = 10.sp, lineHeight = 12.sp,
                        color = colors.onSurfaceVariant, maxLines = 1,
                    )
                }
            }
        }
        if (isToday) NowLine()
    }
}

@Composable
private fun NowLine() {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = LocalTime.now()
        }
    }
    val color = MaterialTheme.colorScheme.error
    val y = HOUR_HEIGHT * (now.toSecondOfDay() / 3600f)
    Box(Modifier.offset(y = y).fillMaxWidth().height(2.dp).background(color))
    Box(Modifier.offset(x = (-4).dp, y = y - 3.dp).size(8.dp).clip(CircleShape).background(color))
}
