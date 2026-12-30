package ch.nthnbch.kalendar.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.nthnbch.kalendar.R
import ch.nthnbch.kalendar.data.Network
import ch.nthnbch.kalendar.data.Repository
import ch.nthnbch.kalendar.data.Settings
import ch.nthnbch.kalendar.data.Updater
import ch.nthnbch.kalendar.data.Snapshot
import ch.nthnbch.kalendar.data.SyncOutcome
import ch.nthnbch.kalendar.dav.ConflictException
import ch.nthnbch.kalendar.ical.Occurrence
import ch.nthnbch.kalendar.ical.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** What the editor was opened for: a new event on [date], or a change to [occurrence]. */
data class EditorRequest(val date: LocalDate, val occurrence: Occurrence? = null, val scope: Scope = Scope.ALL, val quick: Boolean = false)

private val WEEK_GUTTER = 20.dp
private const val PAGES = 2400
private const val HOME_PAGE = PAGES / 2

fun Snapshot.colorOf(o: Occurrence): Color = Color(o.event.color ?: calendar(o.calendarUrl)?.color ?: 0xFF0098FF.toInt())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(repository: Repository, link: Link?, onLinkHandled: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by repository.state.collectAsStateWithLifecycle()
    val syncing by repository.syncing.collectAsStateWithLifecycle()
    val account by repository.account.collectAsStateWithLifecycle()
    val authFailed by repository.authFailed.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var today by remember { mutableStateOf(LocalDate.now()) }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedEpochDay)
    var viewName by rememberSaveable { mutableStateOf(Settings.view(context).name) }
    val view = Settings.View.valueOf(viewName)
    fun setView(value: Settings.View) {
        viewName = value.name
        Settings.setView(context, value)
    }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var showViews by remember { mutableStateOf(false) }
    var showCalendars by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Occurrence?>(null) }
    var editor by remember { mutableStateOf<EditorRequest?>(null) }
    var swipeEdit by remember { mutableStateOf<Occurrence?>(null) }
    var swipeDelete by remember { mutableStateOf<Occurrence?>(null) }

    suspend fun report(outcome: SyncOutcome) {
        when (outcome) {
            is SyncOutcome.Failed -> snackbar.showSnackbar(context.getString(R.string.sync_failed, outcome.message))
            SyncOutcome.Offline -> snackbar.showSnackbar(context.getString(R.string.offline))
            else -> Unit
        }
    }

    fun deleteOccurrence(occurrence: Occurrence, deleteScope: Scope) {
        scope.launch {
            try {
                repository.delete(occurrence, deleteScope)
            } catch (e: ConflictException) {
                snackbar.showSnackbar(context.getString(R.string.conflict))
            } catch (e: Exception) {
                snackbar.showSnackbar(
                    if (Network.isConnectivityFailure(e)) context.getString(R.string.offline_not_saved)
                    else context.getString(R.string.delete_failed, e.message ?: e.javaClass.simpleName),
                )
            }
        }
    }

    LaunchedEffect(Unit) { repository.ensureLoaded() }

    // Coming back to the app: the day may have changed and the server too.
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        if (System.currentTimeMillis() - repository.lastSync > 2 * 60_000) scope.launch { report(repository.sync()) }
        onPauseOrDispose { }
    }

    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(authFailed) {
        if (authFailed) {
            val result = snackbar.showSnackbar(
                context.getString(R.string.auth_expired), context.getString(R.string.sign_in_again), duration = androidx.compose.material3.SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) repository.signOut()
        }
    }

    LaunchedEffect(link, snapshot.loaded) {
        val target = link ?: return@LaunchedEffect
        if (!snapshot.loaded) return@LaunchedEffect
        when (target) {
            is Link.Day -> selectedEpochDay = target.date.toEpochDay()
            is Link.New -> {
                selectedEpochDay = target.date.toEpochDay()
                editor = EditorRequest(target.date, quick = target.quick)
            }
            Link.Search -> searching = true
            is Link.Event -> {
                val day = java.time.Instant.ofEpochSecond(target.startEpochSecond).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                selectedEpochDay = day.toEpochDay()
                detail = snapshot.occurrences(day.minusDays(1), day.plusDays(2))
                    .firstOrNull { it.href == target.href && it.startInstant.epochSecond == target.startEpochSecond }
            }
        }
        onLinkHandled()
    }

    if (Updater.openSettings.value) LaunchedEffect(Unit) { showSettings = true; showUpdate = true; Updater.openSettings.value = false }

    if (showSettings) {
        SettingsScreen(repository, showUpdate, onClose = { showSettings = false; showUpdate = false })
        return
    }

    val request = editor
    if (request != null) {
        EventEditor(
            snapshot = snapshot,
            request = request,
            myEmail = account?.email,
            onClose = { editor = null },
            onSave = { calendarUrl, draft, resource ->
                try {
                    repository.save(calendarUrl, draft, resource, request.scope, request.occurrence)
                    editor = null
                    null
                } catch (e: ConflictException) {
                    context.getString(R.string.conflict)
                } catch (e: Exception) {
                    if (Network.isConnectivityFailure(e)) context.getString(R.string.offline_not_saved)
                    else context.getString(R.string.save_failed, e.message ?: e.javaClass.simpleName)
                }
            },
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                if (searching) {
                    SearchBar(query, onQuery = { query = it }, onClose = { searching = false; query = "" })
                } else TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { showCalendars = true }) { Icon(Icons.Filled.Menu, stringResource(R.string.calendars)) }
                    },
                    title = {
                        Text(
                            Format.month(YearMonth.from(selected), withYear = selected.year != today.year, short = true),
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        IconButton(onClick = { searching = true }) {
                            Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search))
                        }
                        IconButton(onClick = { selectedEpochDay = today.toEpochDay() }) {
                            Icon(painterResource(R.drawable.ic_today), stringResource(R.string.today))
                        }
                        Box {
                            IconButton(onClick = { showViews = true }) {
                                Icon(
                                    painterResource(if (view == Settings.View.AGENDA) R.drawable.ic_agenda else R.drawable.ic_month),
                                    stringResource(R.string.view_menu),
                                )
                            }
                            DropdownMenu(expanded = showViews, onDismissRequest = { showViews = false }) {
                                for ((option, label) in listOf(
                                    Settings.View.MONTH to R.string.label_month, Settings.View.WEEK to R.string.label_week,
                                    Settings.View.DAY to R.string.label_day, Settings.View.AGENDA to R.string.label_agenda,
                                )) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(label), fontWeight = if (option == view) FontWeight.Bold else FontWeight.Normal) },
                                        onClick = { setView(option); showViews = false },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { showSettings = true }, Modifier.size(55.dp)) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
                    },
                )
                if (syncing) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp)) else Spacer(Modifier.height(2.dp))
            }
        },
        floatingActionButton = {
            if (!searching && snapshot.calendars.any { !it.readOnly }) {
                FloatingActionButton(onClick = { editor = EditorRequest(selected) }) { Icon(Icons.Filled.Add, stringResource(R.string.new_event)) }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val select = { date: LocalDate -> selectedEpochDay = date.toEpochDay() }
            when {
                searching -> SearchResults(snapshot, query, today, onOpen = { detail = it }, onSwipeEdit = { swipeEdit = it }, onSwipeDelete = { swipeDelete = it })
                view == Settings.View.AGENDA -> AgendaView(snapshot, today, selected, onSelect = select, onOpen = { detail = it }, onSwipeEdit = { swipeEdit = it }, onSwipeDelete = { swipeDelete = it })
                view == Settings.View.WEEK -> TimeGridView(snapshot, today, selected, 7, select, onOpen = { detail = it })
                view == Settings.View.DAY -> TimeGridView(snapshot, today, selected, 1, select, onOpen = { detail = it })
                else -> MonthView(snapshot, today, selected, onSelect = select, onOpen = { detail = it }, onSwipeEdit = { swipeEdit = it }, onSwipeDelete = { swipeDelete = it })
            }
        }
    }

    swipeEdit?.let { occurrence ->
        if (isRecurring(snapshot, occurrence)) {
            EditScopeDialog(onPick = { swipeEdit = null; editor = EditorRequest(occurrence.firstDay, occurrence, it) }, onCancel = { swipeEdit = null })
        } else {
            LaunchedEffect(occurrence) {
                swipeEdit = null
                editor = EditorRequest(occurrence.firstDay, occurrence, Scope.ALL)
            }
        }
    }
    swipeDelete?.let { occurrence ->
        DeleteDialog(
            title = occurrence.event.summary.ifBlank { stringResource(R.string.untitled) },
            recurring = isRecurring(snapshot, occurrence),
            onDelete = { swipeDelete = null; deleteOccurrence(occurrence, it) },
            onCancel = { swipeDelete = null },
        )
    }

    detail?.let { occurrence ->
        EventDetailSheet(
            snapshot = snapshot,
            occurrence = occurrence,
            onDismiss = { detail = null },
            myEmail = account?.email,
            onEdit = { editScope ->
                detail = null
                editor = EditorRequest(occurrence.firstDay, occurrence, editScope)
            },
            onRespond = { status ->
                scope.launch {
                    try {
                        repository.respond(occurrence.href, status)
                        snackbar.showSnackbar(context.getString(R.string.reply_sent))
                    } catch (e: ConflictException) {
                        snackbar.showSnackbar(context.getString(R.string.conflict))
                    } catch (e: Exception) {
                        snackbar.showSnackbar(
                            if (Network.isConnectivityFailure(e)) context.getString(R.string.offline_not_saved)
                            else context.getString(R.string.save_failed, e.message ?: e.javaClass.simpleName),
                        )
                    }
                }
            },
            onDelete = { deleteScope -> detail = null; deleteOccurrence(occurrence, deleteScope) },
        )
    }

    if (showCalendars) {
        CalendarsSheet(
            repository = repository,
            snapshot = snapshot,
            onDismiss = { showCalendars = false },
            onSync = { scope.launch { report(repository.sync(force = true)) } },
        )
    }

    BackHandler(enabled = searching) { searching = false; query = "" }
    BackHandler(enabled = !searching && view != Settings.View.MONTH) { setView(Settings.View.MONTH) }
}

@Composable
internal fun rememberOccurrences(snapshot: Snapshot, from: LocalDate, to: LocalDate): List<Occurrence>? {
    val result by produceState<List<Occurrence>?>(null, snapshot, from, to) {
        value = withContext(Dispatchers.Default) { snapshot.occurrences(from, to) }
    }
    return result
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TopAppBar(
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cancel)) } },
        title = {
            androidx.compose.material3.TextField(
                value = query, onValueChange = onQuery, singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                colors = androidx.compose.material3.TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            )
        },
        actions = {
            if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) }
        },
    )
}

/* ------------------------------------------------------------------ Month */

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthView(snapshot: Snapshot, today: LocalDate, selected: LocalDate, onSelect: (LocalDate) -> Unit, onOpen: (Occurrence) -> Unit, onSwipeEdit: (Occurrence) -> Unit, onSwipeDelete: (Occurrence) -> Unit) {
    val origin = remember { YearMonth.now() }
    fun monthAt(page: Int): YearMonth = origin.plusMonths((page - HOME_PAGE).toLong())
    fun pageOf(month: YearMonth): Int = HOME_PAGE + ChronoUnit.MONTHS.between(origin, month).toInt()

    val pager = rememberPagerState(initialPage = pageOf(YearMonth.from(selected))) { PAGES }

    // Swiping selects a day in the new month; selecting a day elsewhere brings its month into view.
    LaunchedEffect(pager.settledPage) {
        val month = monthAt(pager.settledPage)
        if (YearMonth.from(selected) != month) onSelect(if (month == YearMonth.from(today)) today else month.atDay(1))
    }
    LaunchedEffect(selected) {
        val page = pageOf(YearMonth.from(selected))
        if (page != pager.currentPage && !pager.isScrollInProgress) pager.animateScrollToPage(page)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
            if (Settings.weekNumbers()) Spacer(Modifier.width(WEEK_GUTTER))
            for (weekday in Format.weekdays()) {
                Text(
                    Format.weekdayShort(weekday),
                    Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalPager(pager, Modifier.fillMaxWidth().weight(1.3f), beyondViewportPageCount = 1) { page ->
            MonthGrid(snapshot, monthAt(page), today, selected, onSelect)
        }
        HorizontalDivider()
        DayList(snapshot, selected, today, onOpen, onSwipeEdit, onSwipeDelete, Modifier.fillMaxWidth().weight(1f))
    }
}

@Composable
private fun MonthGrid(snapshot: Snapshot, month: YearMonth, today: LocalDate, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val start = remember(month) { Format.gridStart(month) }
    val weeks = remember(month) { Format.gridWeeks(month) }
    val occurrences = rememberOccurrences(snapshot, start, start.plusDays(weeks * 7L)).orEmpty()

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        val cellHeight = maxHeight / weeks
        // A chip is 15dp high plus 2dp of spacing; the day number takes about 30dp.
        val chips = ((cellHeight - 30.dp) / 17.dp).toInt().coerceIn(0, 4)
        Column(Modifier.fillMaxSize()) {
            for (week in 0 until weeks) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    if (Settings.weekNumbers()) {
                        Text(
                            Format.weekNumber(start.plusDays(week * 7L)).toString(), Modifier.width(WEEK_GUTTER).padding(top = 8.dp),
                            textAlign = TextAlign.Center, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    for (d in 0 until 7) {
                        val day = start.plusDays((week * 7 + d).toLong())
                        val ofDay = occurrences.filter { it.covers(day) }
                        DayCell(
                            day = day, today = today, selected = day == selected, inMonth = YearMonth.from(day) == month,
                            occurrences = ofDay, chips = chips, snapshot = snapshot,
                            modifier = Modifier.weight(1f).fillMaxHeight().clickable { onSelect(day) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate, today: LocalDate, selected: Boolean, inMonth: Boolean,
    occurrences: List<Occurrence>, chips: Int, snapshot: Snapshot, modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isToday = day == today
    Column(modifier.padding(horizontal = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.padding(top = 2.dp, bottom = 2.dp).size(26.dp).clip(CircleShape)
                .then(
                    when {
                        isToday -> Modifier.background(colors.primary)
                        selected -> Modifier.border(1.5.dp, colors.primary, CircleShape)
                        else -> Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                fontSize = 13.sp,
                fontWeight = if (isToday || selected) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isToday -> colors.onPrimary
                    inMonth -> colors.onSurface
                    else -> colors.onSurface.copy(alpha = 0.38f)
                },
            )
        }
        if (chips == 0) {
            // Too small for titles: a row of dots still tells which days are busy.
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                occurrences.map { snapshot.colorOf(it) }.distinct().take(3).forEach { Box(Modifier.size(5.dp).clip(CircleShape).background(it)) }
            }
            return@Column
        }
        val overflow = occurrences.size > chips
        val shown = if (overflow) occurrences.take(chips - 1) else occurrences
        for (o in shown) {
            val color = snapshot.colorOf(o)
            Text(
                o.event.summary.ifBlank { stringResource(R.string.untitled) },
                Modifier.fillMaxWidth().padding(bottom = 2.dp).height(15.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (o.allDay) color.copy(alpha = if (inMonth) 0.85f else 0.4f) else color.copy(alpha = if (inMonth) 0.20f else 0.10f))
                    .padding(horizontal = 3.dp),
                fontSize = 10.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Clip, softWrap = false,
                color = if (o.allDay) Color.White else colors.onSurface.copy(alpha = if (inMonth) 1f else 0.5f),
            )
        }
        if (overflow) {
            Text("+${occurrences.size - shown.size}", fontSize = 10.sp, lineHeight = 14.sp, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun DayList(snapshot: Snapshot, day: LocalDate, today: LocalDate, onOpen: (Occurrence) -> Unit, onSwipeEdit: (Occurrence) -> Unit, onSwipeDelete: (Occurrence) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val occurrences = rememberOccurrences(snapshot, day, day.plusDays(1))
    LazyColumn(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Text(
                Format.dayTitle(context, day, today), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (occurrences != null && occurrences.isEmpty()) {
            item { Text(stringResource(R.string.nothing_planned), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        }
        items(occurrences.orEmpty(), key = { it.href + it.startInstant.epochSecond }) { o -> EventRow(snapshot, o, day, onOpen, onSwipeEdit, onSwipeDelete) }
    }
}

/**
 * One event. Swiping right opens its editor, swiping left deletes it; both only ask (the row springs back
 * and the usual scope / confirmation dialog follows), so a stray swipe never changes anything by itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventRow(
    snapshot: Snapshot, o: Occurrence, day: LocalDate, onOpen: (Occurrence) -> Unit,
    onSwipeEdit: (Occurrence) -> Unit, onSwipeDelete: (Occurrence) -> Unit, modifier: Modifier = Modifier,
) {
    val writable = snapshot.calendar(o.calendarUrl)?.readOnly == false
    if (!writable) {
        EventCard(snapshot, o, day, onOpen, modifier)
        return
    }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onSwipeEdit(o)
                SwipeToDismissBoxValue.EndToStart -> onSwipeDelete(o)
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
        positionalThreshold = { it * 0.35f },
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            val edit = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val delete = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            if (edit || delete) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                        .background(if (edit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (edit) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Icon(
                        if (edit) Icons.Filled.Edit else Icons.Filled.Delete,
                        stringResource(if (edit) R.string.edit else R.string.delete),
                        tint = if (edit) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onError,
                    )
                }
            }
        },
    ) {
        EventCard(snapshot, o, day, onOpen, Modifier)
    }
}

@Composable
internal fun EventCard(snapshot: Snapshot, o: Occurrence, day: LocalDate, onOpen: (Occurrence) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val color = snapshot.colorOf(o)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface)
            .background(color.copy(alpha = 0.14f)).clickable { onOpen(o) }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                o.event.summary.ifBlank { stringResource(R.string.untitled) },
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                Format.whenAndWhere(context, o, day),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* ----------------------------------------------------------------- Agenda */

private data class AgendaDay(val day: LocalDate, val occurrences: List<Occurrence>)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AgendaView(snapshot: Snapshot, today: LocalDate, selected: LocalDate, onSelect: (LocalDate) -> Unit, onOpen: (Occurrence) -> Unit, onSwipeEdit: (Occurrence) -> Unit, onSwipeDelete: (Occurrence) -> Unit) {
    val context = LocalContext.current
    // The window follows the selection so that any day reached from the month view or a widget is in it.
    val anchor = remember(selected.withDayOfMonth(1)) { selected }
    val from = minOf(anchor, today).minusDays(30)
    val to = maxOf(anchor, today).plusDays(366)
    val occurrences = rememberOccurrences(snapshot, from, to)
    val days = remember(occurrences, today) {
        val byDay = HashMap<LocalDate, MutableList<Occurrence>>()
        for (o in occurrences.orEmpty()) {
            var day = maxOf(o.firstDay, from)
            val last = minOf(o.lastDay, to.minusDays(1))
            while (!day.isAfter(last)) {
                byDay.getOrPut(day) { ArrayList() }.add(o)
                day = day.plusDays(1)
            }
        }
        if (today !in byDay) byDay[today] = ArrayList()
        byDay.entries.sortedBy { it.key }.map { AgendaDay(it.key, it.value) }
    }

    val list = rememberLazyListState()
    var positioned by remember { mutableStateOf<LocalDate?>(null) }
    LaunchedEffect(selected, occurrences != null) {
        if (occurrences == null || positioned == selected) return@LaunchedEffect
        val index = days.indexOfFirst { !it.day.isBefore(selected) }
        if (index >= 0) list.scrollToItem(index)
        positioned = selected
    }

    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 96.dp)) {
        for (entry in days) {
            item(key = entry.day.toEpochDay()) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
                    val isToday = entry.day == today
                    Column(Modifier.width(52.dp).clickable { onSelect(entry.day) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            Format.weekdayShort(entry.day.dayOfWeek).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).then(if (isToday) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                entry.day.dayOfMonth.toString(), fontWeight = FontWeight.Bold, fontSize = 16.sp,
                                color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (entry.day.dayOfMonth == 1 || entry == days.first()) {
                            Text(Format.month(YearMonth.from(entry.day), withYear = false).take(4), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (entry.occurrences.isEmpty()) {
                            Text(
                                context.getString(R.string.nothing_planned), Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        for (o in entry.occurrences) EventRow(snapshot, o, entry.day, onOpen, onSwipeEdit, onSwipeDelete)
                    }
                }
            }
        }
    }
}
