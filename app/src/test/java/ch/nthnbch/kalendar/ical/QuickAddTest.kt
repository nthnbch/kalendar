package ch.nthnbch.kalendar.ical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class QuickAddTest {
    // Tuesday 1 December 2026, 09:00.
    private val today = LocalDate.of(2026, 12, 1)
    private val now = LocalDateTime.of(today, LocalTime.of(9, 0))
    private fun parse(s: String) = QuickAdd.parse(s, today, now)

    @Test fun frenchWeekdayAndHour() {
        val e = parse("Dentiste jeudi 14h")
        assertEquals("Dentiste", e.title)
        assertEquals(LocalDate.of(2026, 12, 3), e.date)
        assertEquals(LocalTime.of(14, 0), e.start)
    }

    @Test fun tomorrowWithMinutes() {
        val e = parse("Réunion demain 9h30")
        assertEquals("Réunion", e.title)
        assertEquals(today.plusDays(1), e.date)
        assertEquals(LocalTime.of(9, 30), e.start)
    }

    @Test fun englishAmPm() {
        val e = parse("Lunch with Sam tomorrow at 2pm")
        assertEquals("Lunch with Sam", e.title)
        assertEquals(LocalTime.of(14, 0), e.start)
        assertEquals(today.plusDays(1), e.date)
    }

    @Test fun rangeAndPlace() {
        val e = parse("Yoga vendredi 18h-19h30 à Studio Zen")
        assertEquals("Yoga", e.title)
        assertEquals(LocalDate.of(2026, 12, 4), e.date)
        assertEquals(LocalTime.of(18, 0), e.start)
        assertEquals(LocalTime.of(19, 30), e.end)
        assertEquals("Studio Zen", e.location)
    }

    @Test fun germanNumericDate() {
        val e = parse("Zahnarzt 12.03. um 14:30 Uhr")
        assertEquals("Zahnarzt", e.title)
        assertEquals(LocalDate.of(2027, 3, 12), e.date)
        assertEquals(LocalTime.of(14, 30), e.start)
    }

    @Test fun dayAndMonthName() {
        val e = parse("Anniversaire 3 mars toute la journée")
        assertEquals("Anniversaire", e.title)
        assertEquals(LocalDate.of(2027, 3, 3), e.date)
        assertEquals(true, e.allDay)
    }

    @Test fun spanishWeekdayAndDuration() {
        val e = parse("Cena el sábado a las 20h durante 2h")
        assertEquals("Cena", e.title)
        assertEquals(LocalDate.of(2026, 12, 5), e.date)
        assertEquals(LocalTime.of(20, 0), e.start)
        assertEquals(120, e.durationMinutes)
    }

    @Test fun inNDays() {
        val e = parse("Appeler Paul dans 3 jours")
        assertEquals("Appeler Paul", e.title)
        assertEquals(today.plusDays(3), e.date)
    }

    @Test fun italianDomani() {
        val e = parse("Cinema domani 21:00")
        assertEquals("Cinema", e.title)
        assertEquals(LocalTime.of(21, 0), e.start)
    }

    @Test fun tonightDefaultsToEvening() {
        val e = parse("Dîner ce soir")
        assertEquals(LocalTime.of(19, 0), e.start)
        assertEquals(today, e.date)
    }

    @Test fun passedTimeTodayMeansNextWeek() {
        // It is Tuesday 09:00: "mardi 8h" has gone by, "mardi 10h" has not.
        assertEquals(today.plusDays(7), parse("Test mardi 8h").date)
        assertEquals(today, parse("Test mardi 10h").date)
        assertEquals(today.plusDays(7), parse("Test mardi prochain").date)
    }

    @Test fun plainTextIsJustATitle() {
        val e = parse("Acheter du pain")
        assertEquals("Acheter du pain", e.title)
        assertFalse(e.understood)
        assertNull(e.date)
    }

    @Test fun numbersAloneAreNotTimes() {
        val e = parse("Appartement 24 rue de Lausanne")
        assertFalse(e.understood)
    }
}
