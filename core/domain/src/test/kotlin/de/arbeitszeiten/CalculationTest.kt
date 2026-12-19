package de.arbeitszeiten

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class CalculationTest {
    private val d = LocalDate.of(2026, 12, 14)
    private val now = "2026-12-18T18:00+01:00"
    private val b = Book(Options(d.toString()))

    private fun span(a: String, z: String) = Span("${d}T$a+01:00", "${d}T$z+01:00")

    private fun result(day: Day, r: Rules = Rules()) =
        b.copy(versions = mapOf("1900-01-01" to r)).edit(d, day, now).result(d, now)

    private fun work(a: String, z: String) = Day(pairs = listOf(span(a, z)))

    @Test
    fun A2() {
        val x = result(work("07:30", "16:15"))
        assertEquals(listOf(525, 45, 480, 60), listOf(x.gross, x.pause, x.net, x.delta))
    }

    @Test
    fun A4() {
        val clock = Clock.fixed(Instant.parse("2026-12-14T07:30:25Z"), ZoneOffset.UTC)
        val first = b.stamp(clock, "PIN")
        assertSame(first, first.stamp(Clock.offset(clock, Duration.ofSeconds(59)), "PIN"))
        assertNull(first.stamp(Clock.offset(clock, Duration.ofSeconds(60)), "PIN").active)
    }

    @Test
    fun A6() {
        val x = result(Day(pairs = listOf(span("07:00", "11:00"), span("12:30", "16:30"))))
        assertEquals(listOf(480, 45, 435), listOf(x.gross, x.pause, x.net))
    }

    @Test
    fun A7_A8() {
        for ((start, hour, end, duration) in
            listOf(
                listOf("2026-12-14", "22", "06", "8"),
                listOf("2026-03-28", "23", "07", "7"),
                listOf("2026-10-24", "23", "07", "9"),
            )) {
            val zone = ZoneId.of("Europe/Berlin")
            fun at(date: LocalDate, h: String) =
                Clock.fixed(date.atTime(h.toInt(), 0).atZone(zone).toInstant(), zone)
            val book =
                b.stamp(at(start.date(), hour), "PIN")
                    .stamp(at(start.date().plusDays(1), end), "PIN")
            assertEquals(setOf(start), book.days.keys)
            assertEquals(duration.toInt() * 60, book.result(start.date(), now).gross)
        }
    }

    @Test
    fun A11_A12_A13_A17() {
        val day = work("07:00", "15:00")
        assertEquals(435, result(day).net)
        assertEquals(450, result(day.copy(override = 30)).net)
        val x = result(day.copy(breaks = listOf(span("12:00", "12:20"))))
        assertEquals(20, x.pause)
        assertTrue(x.warnings.single().contains("Mindestpause"))
        val short = result(work("07:00", "07:30"))
        assertEquals(0, short.net)
        assertEquals(30, short.pause)
    }

    @Test
    fun A14_A15_A16() {
        val day = work("08:00", "15:00").copy(location = "Homeoffice")
        val long =
            result(
                work("08:00", "17:00")
                    .copy(location = "Homeoffice", breaks = listOf(span("12:00", "12:45")))
            )
        assertEquals(495, long.net)
        assertTrue(long.warnings.isEmpty())
        assertEquals(420, result(day).net)
        assertTrue(result(day).warnings.single().startsWith("30 Min."))
        assertEquals(390, result(day, Rules(supplement = true)).net)
        assertFalse(result(day, Rules(supplement = true)).warnings.isEmpty())
    }

    @Test
    fun A18_A19_A22_A54() {
        val first = work("07:00", "15:00")
        val x = result(first.copy(pairs = listOf(first.pairs.first().copy(end = null))))
        assertEquals(listOf("17:15", "17:30", "17:45"), x.alarms.map { it.hm() })
        assertEquals("14:45", x.finish?.hm())
        assertTrue(result(first).alarms.isEmpty())
        assertEquals(
            "16:45",
            result(Day(pairs = listOf(span("06:00", "12:00"), span("13:00", "18:00"))))
                .deadline
                ?.hm(),
        )
    }

    @Test
    fun A23_A24_A25() {
        val sunday = d.minusDays(1)
        val prev =
            b.edit(
                sunday,
                Day(pairs = listOf(Span("${sunday}T12:00+01:00", "${sunday}T21:00+01:00"))),
                now,
            )
        assertTrue(prev.result(sunday, now).warnings.contains("Arbeit am Sonn-/Feiertag"))
        assertTrue(
            prev
                .edit(d, work("07:00", "15:00"), now)
                .result(d, now)
                .warnings
                .single()
                .contains("08:00")
        )
        assertNotNull(Rules().balanceWarning(216 * 60))
        assertNotNull(Rules().balanceWarning(-216 * 60))
        assertNull(Rules().balanceWarning(216 * 60 - 1))
    }

    @Test
    fun A28_A30() {
        assertThrows(IllegalArgumentException::class.java) { result(work("12:00", "11:00")) }
        assertThrows(IllegalArgumentException::class.java) {
            result(Day(pairs = listOf(span("07:00", "12:00"), span("11:00", "17:00"))))
        }
        assertThrows(IllegalArgumentException::class.java) {
            b.edit(d.plusDays(9), Day(note = "Test"), now)
        }
    }

    @Test
    fun A31_A32_A33_A36_A53() {
        var book = b.copy(options = b.options.copy(initial = 300))
        listOf("15:45", "14:15", "14:45", "15:00").forEachIndexed { i, end ->
            val day = d.plusDays(i.toLong())
            book =
                book.edit(
                    day,
                    Day(pairs = listOf(Span("${day}T07:00+01:00", "${day}T$end+01:00"))),
                    now,
                )
        }
        assertEquals(
            345,
            book.edit(d.plusDays(4), Day(absence = "Urlaub"), now).balance(d.plusDays(4), now),
        )
        assertEquals(-420, result(Day(absence = "Gleittag")).delta)
        assertEquals(
            1680,
            dates("2026-04-06".date(), "2026-04-12".date()).sumOf { Rules().target(it) },
        )
        val changed = b.copy(versions = b.versions + ("2026-07-01" to Rules(week = 1800)))
        assertEquals(420, changed.result("2026-06-30".date(), now).target)
        assertEquals(360, changed.result("2026-07-01".date(), now).target)
    }

    @Test
    fun A37_A39_A41_A42_A43() {
        val start = "2027-03-29".date()
        val days = (0L..4L).associate { start.plusDays(it).toString() to Day(absence = "Urlaub") }
        val book = b.copy(days = days)
        assertEquals(26.0, book.vacation(d, 2027).left, 0.0)
        val half = work("07:00", "11:15").copy(absence = "Urlaub", half = true)
        assertEquals(0, result(half).delta)
        assertEquals(0.5, b.edit(d, half, now).vacation(d).used, 0.0)
        for (n in listOf(24, 31)) assertEquals(0, Rules().target(d.withDayOfMonth(n)))
        assertTrue(b.bridges(2027).contains("2027-05-07".date() to 4))
        val limited = b.copy(options = b.options.copy(remaining = 5.0))
        assertEquals(
            "5 Urlaubstage verfallen am 31.12.",
            limited.vacation(d).reminder(d.withDayOfMonth(1)),
        )
        assertEquals(30.0, limited.vacation("2027-01-01".date()).left, 0.0)
    }

    @Test
    fun A40() {
        val fixed = "01-01 01-06 05-01 08-15 10-03 11-01 12-25 12-26"
        listOf(
                "03-29 04-01 05-09 05-20 05-30",
                "04-18 04-21 05-29 06-09 06-19",
                "04-03 04-06 05-14 05-25 06-04",
                "03-26 03-29 05-06 05-17 05-27",
                "04-14 04-17 05-25 06-05 06-15",
                "03-30 04-02 05-10 05-21 05-31",
                "04-19 04-22 05-30 06-10 06-20",
            )
            .forEachIndexed { i, moving ->
                val y = 2024 + i
                val actual =
                    dates(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31))
                        .filter { Rules().holiday(it) }
                        .toSet()
                assertEquals("$fixed $moving".split(" ").map { "$y-$it".date() }.toSet(), actual)
            }
    }

    @Test
    fun A64() {
        assertThrows(IllegalArgumentException::class.java) {
            Badge.learn("A", byteArrayOf(1), byteArrayOf(2))
        }
    }

    private fun at(date: String, time: String) =
        Clock.fixed(Instant.parse("${date}T$time:00Z"), ZoneOffset.UTC)

    @Test
    fun B1_vergessenes_Ausstempeln_braucht_Rueckfrage() {
        val entered = b.stamp(at("2026-12-22", "05:00"), "PIN")
        val next = "2026-12-23T07:00Z"
        assertTrue(entered.stale(next))
        assertFalse(entered.stale("2026-12-22T12:00Z"))
        assertThrows(IllegalStateException::class.java) {
            entered.stamp(at("2026-12-23", "07:00"), "PIN")
        }
        // Nach 16 Std. am selben Tag ebenfalls
        assertTrue(entered.stale("2026-12-22T21:01Z"))
        assertFalse(entered.stale("2026-12-22T20:59Z"))
        // Nach geklärter Gehzeit ist Stempeln wieder möglich
        val fixed =
            entered.edit(
                "2026-12-22".date(),
                Day(pairs = listOf(Span("2026-12-22T05:00Z", "2026-12-22T12:45Z"))),
                next,
            )
        assertFalse(fixed.stale(next))
        assertNotNull(fixed.stamp(at("2026-12-23", "07:00"), "PIN").active)
    }

    @Test
    fun B2_Saldo_zieht_Tagessoll_erst_nach_Beginn_ab() {
        val monday = "2026-12-21".date()
        val book = Book(Options("2026-12-14"), days = emptyMap())
        val worked =
            (14..18).fold(book) { acc, day ->
                val date = "2026-12-$day".date()
                acc.edit(
                    date,
                    Day(pairs = listOf(Span("${date}T07:00Z", "${date}T15:00Z"))),
                    "2026-12-21T07:00Z",
                )
            }
        val morning = "2026-12-21T07:30Z"
        val before = worked.balance(monday.minusDays(1), morning)
        assertEquals(before, worked.balance(monday, morning))
        assertFalse(worked.counts(monday, morning))
        val started = worked.stamp(at("2026-12-21", "07:30"), "PIN")
        assertEquals(before + (0 - 420), started.balance(monday, "2026-12-21T07:30Z"))
        // Am nächsten Tag zählt der leere Tag voll
        assertTrue(worked.counts(monday, "2026-12-22T07:00Z"))
        assertTrue(worked.empty(monday, "2026-12-22T07:00Z"))
        assertFalse(worked.empty(monday, morning))
    }

    @Test
    fun B7_Protokoll_lesbar_und_nur_fuer_vergangene_Tage() {
        val live = b.stamp(at("2026-12-14", "05:00"), "PIN")
        assertTrue(live.day(d).history.isEmpty())
        val edited =
            live.edit(d, live.day(d).copy(pairs = listOf(span("05:00", "12:45"))), "2026-12-18T10:00Z")
        val log = edited.day(d).history.single()
        assertEquals("Vor Ort · Arbeitszeit 05:00–offen", log.old)
        assertEquals("Vor Ort · Arbeitszeit 05:00–12:45", log.new)
    }

    @Test
    fun B11_Grenzwarnung_nur_solange_eingestempelt() {
        val open = b.stamp(at("2026-12-14", "07:45"), "PIN")
        assertTrue(open.result(d, "2026-12-14T18:45Z").warnings.any { it.endsWith("erreicht") })
        val closed =
            open.edit(d, open.day(d).copy(pairs = listOf(Span("2026-12-14T07:45Z", "2026-12-14T18:32Z"))), "2026-12-14T18:32Z")
        assertTrue(closed.result(d, "2026-12-14T18:45Z").warnings.none { it.endsWith("erreicht") })
    }
}
