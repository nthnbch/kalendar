package ch.nthnbch.kalendar.ical

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** What a sentence like "Dentiste jeudi 14h-15h chez Dr Martin" says about an event. Every field but the title may be missing. */
data class QuickEvent(
    val title: String,
    val date: LocalDate? = null,
    val start: LocalTime? = null,
    /** An explicit end time (for "14h-16h"), or null. */
    val end: LocalTime? = null,
    /** Length in minutes when given ("pendant 2h"), or null. */
    val durationMinutes: Int? = null,
    val allDay: Boolean = false,
    val location: String? = null,
) {
    /** True when the sentence told us anything besides the title. */
    val understood: Boolean get() = date != null || start != null || allDay || location != null || durationMinutes != null

    /** The end for an event starting at [from]: the explicit end, the duration, or [default]. */
    fun endFor(from: LocalDateTime, default: java.time.Duration): LocalDateTime = when {
        end != null -> from.toLocalDate().atTime(end).let { if (it.isBefore(from)) it.plusDays(1) else it }
        durationMinutes != null -> from.plusMinutes(durationMinutes.toLong())
        else -> from.plus(default)
    }
}

/**
 * A forgiving parser for typing an event as a sentence, in the app's five languages (fr, en, de, es, it) at once.
 * It looks for a time ("14h30", "2pm", "14-16h"), a date ("demain", "jeudi", "12.03", "3 mars"), a duration
 * ("pendant 2h") and a place ("à Lausanne", "@ Café"); whatever remains is the title.
 */
object QuickAdd {

    private val LANGS = listOf("fr", "en", "de", "es", "it").map { Locale.forLanguageTag(it) }

    /** Lower case, accents removed, one char in for one char out so that indices keep matching the original text. */
    private fun fold(text: String): String = buildString {
        for (c in text) {
            val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first()
            append(base.lowercaseChar().let { if (it == '’') '\'' else it })
        }
    }

    private val weekdays: Map<String, DayOfWeek> = buildMap {
        for (locale in LANGS) for (day in DayOfWeek.entries) put(fold(day.getDisplayName(TextStyle.FULL, locale)), day)
    }

    private val months: Map<String, Month> = buildMap {
        for (locale in LANGS) for (month in Month.entries) {
            put(fold(month.getDisplayName(TextStyle.FULL, locale)), month)
            val short = fold(month.getDisplayName(TextStyle.SHORT, locale)).trimEnd('.')
            if (short.length >= 3) putIfAbsent(short, month)
        }
        // Common abbreviations the locale data spells differently.
        for ((k, v) in mapOf("janv" to Month.JANUARY, "fevr" to Month.FEBRUARY, "sept" to Month.SEPTEMBER, "juil" to Month.JULY, "dec" to Month.DECEMBER, "mars" to Month.MARCH)) putIfAbsent(k, v)
    }

    private val weekdayAlt = weekdays.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    private val monthAlt = months.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }

    private const val T = """(\d{1,2})(?:\s*(?:h|:|uhr)\s*(\d{2})?|(?=\s*(?:am|pm)\b))\s*(am|pm)?"""
    private val NOW_WORDS = """(?:aujourd'?hui|today|heute|hoy|oggi)"""

    private val rangeRx = Regex("""(?<![\d:/.])$T\s*(?:-|–|a|to|bis|al|alle|hasta|until)\s*(\d{1,2})(?:\s*(?:h|:|uhr)\s*(\d{2})?)?\s*(am|pm)?(?:\s*uhr)?(?![\w:])""")
    private val timeRx = Regex("""(?<![\d:/.])$T(?:\s*uhr)?(?![\w:])""")
    private val fillerBeforeTimeRx = Regex("""(?:\b(?:a la|a las|alle ore|alle|a|at|um|ab|vers|kl|ore|a partir de)\s+)$""")
    private val noonRx = Regex("""\b(midi|noon|mittag|mediodia|mezzogiorno)\b""")
    private val durationRx = Regex("""\b(?:pendant|for|fur|durante|per|dauer)\s+(\d+(?:[.,]\d+)?)\s*(h\w*|std\w*|ore|ora|min\w*)(?:\s*(\d{1,2})\b)?""")
    private val allDayRx = Regex("""\b(?:toute la journee|toute journee|all[- ]day|ganztagig|todo el dia|tutto il giorno|journee entiere)\b""")
    private val isoRx = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
    private val numericDateRx = Regex("""(?<![\d:])(\d{1,2})[./](\d{1,2})(?:[./](\d{4}|\d{2}))?(?![\d:])\.?""")
    private val dayMonthRx = Regex("""\b(\d{1,2})(?:er|st|nd|rd|th|\.)?\s+(?:de\s+|of\s+|del\s+)?($monthAlt)\b\.?(?:\s+(\d{4}))?""")
    private val monthDayRx = Regex("""\b($monthAlt)\.?\s+(\d{1,2})(?:st|nd|rd|th)?\b(?:,?\s+(\d{4}))?""")
    private val relativeRx = Regex("""\b(?:dans|in|en|dentro de|fra|tra)\s+(\d+)\s+(jours?|days?|tage?n?|dias?|giorni|semaines?|weeks?|wochen?|semanas?|settimane)\b""")
    private val dayAfterRx = Regex("""\b(?:apres[- ]demain|day after tomorrow|ubermorgen|pasado manana|dopodomani)\b""")
    private val tomorrowRx = Regex("""\b(?:demain|tomorrow|morgen|manana|domani)\b""")
    private val todayRx = Regex("""\b$NOW_WORDS\b""")
    private val tonightRx = Regex("""\b(?:ce soir|tonight|heute abend|esta noche|stasera|stanotte)\b""")
    private val weekdayRx = Regex("""\b(?:(prochain|next|nachsten?|proximo|prossimo)\s+)?($weekdayAlt)(?:\s+(prochain|next|nachsten?|proximo|prossimo))?\b""")
    private val placeMarkers = setOf("@", "à", "at", "chez", "bei", "presso")
    private val dangling = setOf("le", "la", "on", "am", "el", "il", "um", "at", "à", "a", "ab", "vers", "ce", "this", "den", "dem", "du", "de", "of", "the", "für", "pour", "les", "los", "las", "lo", "al", "alle", "en", "in", "und", "et", "and", "y", "e", "-", "–", "@", "chez", "bei", "presso")

    fun parse(input: String, today: LocalDate, now: LocalDateTime = LocalDateTime.now()): QuickEvent {
        val original = input.trim()
        if (original.isEmpty()) return QuickEvent("")
        val folded = StringBuilder(fold(original))
        // Spans already understood are blanked out in both texts so the rest can be read as title and place.
        val keep = BooleanArray(original.length) { true }
        fun take(range: IntRange) {
            for (i in range) {
                keep[i] = false
                folded.setCharAt(i, ' ')
            }
        }
        fun text() = folded.toString()

        var allDay = false
        allDayRx.find(text())?.let { allDay = true; take(it.range) }

        var durationMinutes: Int? = null
        durationRx.find(text())?.let { m ->
            val amount = m.groupValues[1].replace(',', '.').toDouble()
            val unit = m.groupValues[2]
            durationMinutes = if (unit.startsWith("min")) amount.toInt()
            else (amount * 60).toInt() + (m.groupValues[3].toIntOrNull() ?: 0)
            take(m.range)
        }

        var start: LocalTime? = null
        var end: LocalTime? = null
        fun hour(h: Int, meridiem: String): Int? = when {
            meridiem == "pm" -> if (h in 1..11) h + 12 else if (h == 12) 12 else null
            meridiem == "am" -> if (h == 12) 0 else if (h in 1..11) h else null
            h in 0..23 -> h
            else -> null
        }
        fun time(h: String, m: String, meridiem: String): LocalTime? {
            val hh = hour(h.toInt(), meridiem) ?: return null
            val mm = if (m.isEmpty()) 0 else m.toInt()
            return if (mm in 0..59) LocalTime.of(hh, mm) else null
        }
        fun takeWithFiller(m: MatchResult) {
            val before = text().substring(0, m.range.first)
            val filler = fillerBeforeTimeRx.find(before)
            take((filler?.range?.first ?: m.range.first)..m.range.last)
        }

        val range = rangeRx.find(text())
        val single = if (range == null) timeRx.find(text()) else null
        if (range != null) {
            val g = range.groupValues
            // "2-4pm": the single marker covers both ends.
            val endMeridiem = g[6]
            val startMeridiem = g[3].ifEmpty { if (endMeridiem.isNotEmpty() && g[1].toInt() <= g[4].toInt()) endMeridiem else "" }
            // A bare "14-16h" is a range, but "14 - 3" would not be: require at least one h/: marker on either side.
            val marked = range.value.contains(Regex("""[h:]|uhr|am|pm"""))
            val s = time(g[1], g[2], startMeridiem)
            val e = time(g[4], g[5], endMeridiem.ifEmpty { startMeridiem })
            if (marked && s != null && e != null) {
                start = s
                end = e
                takeWithFiller(range)
            }
        }
        if (start == null) {
            val m = single ?: timeRx.find(text())
            if (m != null) {
                val g = m.groupValues
                // A lone number with no marker never reaches here: the regex needs h, ":" or am/pm.
                time(g[1], g[2], g[3])?.let {
                    start = it
                    takeWithFiller(m)
                }
            }
        }
        if (start == null) noonRx.find(text())?.let { start = LocalTime.NOON; take(it.range) }

        var date: LocalDate? = null
        fun yearOf(raw: String, month: Int, day: Int): Int {
            if (raw.isNotEmpty()) return raw.toInt().let { if (it < 100) 2000 + it else it }
            // No year given: the next time this date comes round.
            val thisYear = runCatching { LocalDate.of(today.year, month, day) }.getOrNull()
            return if (thisYear != null && thisYear.isBefore(today)) today.year + 1 else today.year
        }
        fun tryDate(year: Int, month: Int, day: Int): LocalDate? = runCatching { LocalDate.of(year, month, day) }.getOrNull()

        isoRx.find(text())?.let { m ->
            tryDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { date = it; take(m.range) }
        }
        if (date == null) numericDateRx.find(text())?.let { m ->
            val d = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            tryDate(yearOf(m.groupValues[3], mo, d), mo, d)?.let { date = it; take(m.range) }
        }
        if (date == null) dayMonthRx.find(text())?.let { m ->
            val d = m.groupValues[1].toInt()
            val mo = months.getValue(m.groupValues[2]).value
            tryDate(yearOf(m.groupValues[3], mo, d), mo, d)?.let { date = it; take(m.range) }
        }
        if (date == null) monthDayRx.find(text())?.let { m ->
            val d = m.groupValues[2].toInt()
            val mo = months.getValue(m.groupValues[1]).value
            tryDate(yearOf(m.groupValues[3], mo, d), mo, d)?.let { date = it; take(m.range) }
        }
        if (date == null) relativeRx.find(text())?.let { m ->
            val n = m.groupValues[1].toLong()
            val weeks = m.groupValues[2].let { it.startsWith("sem") || it.startsWith("week") || it.startsWith("woch") || it.startsWith("settim") }
            date = today.plusDays(if (weeks) n * 7 else n)
            take(m.range)
        }
        if (date == null) dayAfterRx.find(text())?.let { date = today.plusDays(2); take(it.range) }
        if (date == null) tomorrowRx.find(text())?.let { date = today.plusDays(1); take(it.range) }
        if (date == null) tonightRx.find(text())?.let {
            date = today
            if (start == null) start = LocalTime.of(19, 0)
            take(it.range)
        }
        if (date == null) todayRx.find(text())?.let { date = today; take(it.range) }
        if (date == null) weekdayRx.find(text())?.let { m ->
            val day = weekdays.getValue(m.groupValues[2])
            val next = m.groupValues[1].isNotEmpty() || m.groupValues[3].isNotEmpty()
            var ahead = (day.value - today.dayOfWeek.value + 7) % 7
            // "jeudi" said on a Thursday means today, unless it is "next Thursday" or the time has gone by.
            if (next && ahead == 0) ahead = 7
            else if (ahead == 0 && start != null && !LocalDateTime.of(today, start).isAfter(now)) ahead = 7
            date = today.plusDays(ahead.toLong())
            take(m.range)
        }

        // What is left: title, and maybe a place introduced by "à", "at", "chez", "@"…
        val rest = StringBuilder()
        for (i in original.indices) rest.append(if (keep[i]) original[i] else ' ')
        val words = rest.toString().split(Regex("""\s+""")).filter { it.isNotEmpty() }.toMutableList()
        // Spanish/Italian "a las 14h" fillers can leave a lone "a": dangling words are trimmed at both ends below.
        var place: String? = null
        val marker = words.indexOfFirst { it.lowercase() in placeMarkers || (it.startsWith("@") && it.length > 1) }
        if (marker > 0 || (marker == 0 && words.size > 1)) {
            val w = words[marker]
            val head = if (w.startsWith("@") && w.length > 1) listOf(w.substring(1)) else emptyList()
            place = (head + words.drop(marker + 1)).joinToString(" ").trim(' ', ',', '.', ';').ifEmpty { null }
            while (words.size > marker) words.removeAt(words.size - 1)
        }
        fun trimDangling(list: MutableList<String>) {
            while (list.isNotEmpty() && list.last().lowercase().trimEnd(',', '.') in dangling) list.removeAt(list.size - 1)
            while (list.size > 1 && list.first().lowercase() in setOf("-", "–", ",")) list.removeAt(0)
        }
        trimDangling(words)
        val title = words.joinToString(" ").trim(' ', ',', ';', '-', '–')
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

        return QuickEvent(title, date, start, end, durationMinutes, allDay, place)
    }
}
