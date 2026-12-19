package de.arbeitszeiten

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.Locale
import kotlinx.serialization.Serializable

fun String.date(): LocalDate = LocalDate.parse(this)

fun String.time(): OffsetDateTime = OffsetDateTime.parse(this)

fun OffsetDateTime.hm() = toLocalTime().truncatedTo(ChronoUnit.MINUTES).toString()

fun Int.hours() =
    (if (this < 0) "−" else "") +
        "%d:%02d".format(Locale.GERMANY, kotlin.math.abs(this / 60), kotlin.math.abs(this % 60))

fun Int.signed() = (if (this > 0) "+" else "") + hours()

fun minutes(a: String, b: String) = Duration.between(a.time(), b.time()).toMinutes().toInt()

fun Clock.minute() = OffsetDateTime.now(this).truncatedTo(ChronoUnit.MINUTES).toString()

@Serializable
data class Rules(
    val week: Int = 2100,
    val weekdays: List<Int> = listOf(-1, -1, -1, -1, -1, 0, 0),
    val leave: Int = 30,
    val plus: Int = 14400,
    val minus: Int = 14400,
    val percent: Int = 90,
    val pause: Int = 45,
    val limit: Int = 645,
    val maxNet: Int = 600,
    val rest: Int = 660,
    val first: Int = 360,
    val second: Int = 540,
    val shortBreak: Int = 30,
    val longBreak: Int = 45,
    val segment: Int = 15,
    val early: Int = 30,
    val late: Int = 15,
    val supplement: Boolean = false,
    val assumption: Boolean = true,
    val augsburg: Boolean = false,
    val special: List<String> = listOf("12-24", "12-31"),
    val coreFrom: String = "",
    val coreTo: String = "",
    val confirm: Boolean = true,
) {
    init {
        require(
            week in 1..10080 &&
                weekdays.size == 7 &&
                weekdays.any { it != 0 } &&
                weekdays.all { it in -1..1440 }
        )
        require(leave in 0..366 && percent in 1..100 && plus in 1..600000 && minus in 1..600000)
        require(
            listOf(
                    pause,
                    limit,
                    maxNet,
                    rest,
                    first,
                    second,
                    shortBreak,
                    longBreak,
                    segment,
                    early,
                    late,
                )
                .all { it in 0..1440 }
        )
        require(
            first < second &&
                late < early &&
                early < limit &&
                segment > 0 &&
                shortBreak <= longBreak
        )
        special.forEach { MonthDay.parse("--" + it) }
        if (coreFrom.isNotEmpty() || coreTo.isNotEmpty())
            require(LocalTime.parse(coreFrom) < LocalTime.parse(coreTo))
    }

    fun target(d: LocalDate): Int {
        if (holiday(d) || d.toString().takeLast(5) in special) return 0
        val value = weekdays[d.dayOfWeek.value - 1]
        return if (value == -1) week / weekdays.count { it != 0 } else value
    }

    fun holiday(d: LocalDate): Boolean {
        val md = d.monthValue * 100 + d.dayOfMonth
        if (
            md in listOf(101, 106, 501, 1003, 1101, 1225, 1226) ||
                md == 815 && assumption ||
                md == 808 && augsburg
        )
            return true
        // Gregorian Easter, Meeus/Jones/Butcher
        val y = d.year
        val a = y % 19
        val b = y / 100
        val c = y % 100
        val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
        val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
        val n = h + l - 7 * ((a + 11 * h + 22 * l) / 451) + 114
        val easter = LocalDate.of(y, n / 31, n % 31 + 1)
        return ChronoUnit.DAYS.between(easter, d).toInt() in listOf(-2, 1, 39, 50, 60)
    }
}

@Serializable
data class Span(
    val start: String,
    val end: String? = null,
    val via: String = "Manuell",
    val exitVia: String = "",
    val zone: String = ZoneId.systemDefault().id,
) {
    fun length(now: String) = minutes(start, end ?: now)
}

val locations = listOf("Vor Ort", "Homeoffice", "Dienstreise", "Schulung")
val absences = listOf("Urlaub", "Gleittag", "Krank", "Kind krank", "Sonderurlaub", "Freistellung")

@Serializable data class Change(val at: String, val old: String, val new: String)

@Serializable
data class Day(
    val location: String = locations.first(),
    val pairs: List<Span> = emptyList(),
    val breaks: List<Span> = emptyList(),
    val override: Int? = null,
    val note: String = "",
    val absence: String = "",
    val half: Boolean = false,
    val adjustment: Int = 0,
    val reason: String = "",
    val history: List<Change> = emptyList(),
) {
    val open
        get() = pairs.lastOrNull()?.takeIf { it.end == null }

    /** Lesbare Kurzfassung für das Änderungsprotokoll. */
    fun describe(): String = buildList {
            add(if (absence.isEmpty()) location else absence + if (half) " (halb)" else "")
            fun list(spans: List<Span>) =
                spans.joinToString(", ") {
                    val end = it.end?.time()
                    it.start.time().hm() +
                        "–" +
                        (end?.let { e ->
                            e.hm() + if (e.toLocalDate() > it.start.time().toLocalDate()) "+1" else ""
                        } ?: "offen")
                }
            if (pairs.isNotEmpty()) add("Arbeitszeit " + list(pairs))
            if (breaks.isNotEmpty()) add("Pausen " + list(breaks))
            override?.let { add("Pause $it Min.") }
            if (adjustment != 0) add("Korrektur ${adjustment.signed()} ($reason)")
            if (note.isNotEmpty()) add("Notiz: $note")
        }
        .joinToString(" · ")

    fun validate(date: LocalDate, now: String) {
        require(location in locations && (absence.isEmpty() || absence in absences))
        require(override == null || override in 0..1440)
        require(adjustment == 0 || reason.isNotBlank()) { "Begründung fehlt" }
        require(
            date <= now.time().toLocalDate() ||
                pairs.isEmpty() && adjustment == 0 && breaks.isEmpty() && note.isEmpty()
        ) {
            "Eintrag in der Zukunft"
        }
        for (list in listOf(pairs, breaks)) {
            list.forEachIndexed { index, p ->
                ZoneId.of(p.zone)
                require(p.start.time().toLocalDate() == date || list === breaks) {
                    "Falsches Startdatum"
                }
                require(p.end != null || list === pairs && index == pairs.lastIndex) {
                    "Ende fehlt"
                }
                require(p.length(now) >= if (p.end == null) 0 else 1) {
                    "Ende muss nach Beginn liegen"
                }
                require(minutes(p.end ?: p.start, now) >= 0) { "Eintrag in der Zukunft" }
                if (index > 0)
                    require(minutes(list[index - 1].end!!, p.start) >= 0) {
                        "Zeiten überlappen sich"
                    }
            }
        }
        require(
            breaks.all { b ->
                pairs.any {
                    minutes(it.start, b.start) >= 0 && minutes(b.end!!, it.end ?: now) >= 0
                }
            }
        ) {
            "Pause außerhalb der Arbeitszeit"
        }
    }
}

fun ByteArray.sha256() =
    MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

@Serializable
data class Badge(val name: String, val salt: String, val hash: String) {
    fun matches(uid: ByteArray) = (Base64.getDecoder().decode(salt) + uid).sha256() == hash

    companion object {
        fun learn(name: String, a: ByteArray, b: ByteArray): Badge {
            require(a.isNotEmpty() && a.contentEquals(b)) {
                "Ausweis liefert keine feste Kennung, nicht nutzbar"
            }
            val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
            return Badge(name, Base64.getEncoder().encodeToString(salt), (salt + a).sha256())
        }
    }
}

@Serializable
data class Options(
    val start: String,
    val initial: Int = 0,
    val remaining: Double = 30.0,
    val home: Boolean = false,
    val lock: Boolean = false,
    val quick: Boolean = false,
    val badges: List<Badge> = emptyList(),
    val keep: Int = 10,
    val weekly: Boolean = false,
    val sound: Boolean = true,
    val vibrate: Boolean = true,
    val lastTap: Long? = null,
)

@Serializable
data class Book(
    val options: Options,
    val versions: Map<String, Rules> = mapOf("1900-01-01" to Rules()),
    val days: Map<String, Day> = emptyMap(),
) {
    fun rules(date: LocalDate) =
        versions.getValue(versions.keys.filter { it <= date.toString() }.max())

    fun day(date: LocalDate) = days[date.toString()] ?: Day()

    val active
        get() = days.entries.firstOrNull { it.value.open != null }?.key?.date()

    /** Offenes Paar länger als 16 Std.: Die Gehzeit muss erst geklärt werden (Nachtschichten bleiben möglich). */
    fun stale(now: String): Boolean {
        val open = active?.let { day(it).open } ?: return false
        return open.length(now) > 960
    }

    fun edit(
        d: LocalDate,
        value: Day,
        at: String,
        log: Boolean = d < at.time().toLocalDate(),
    ): Book {
        value.validate(d, at)
        val old = day(d)
        val history =
            if (!log || old.copy(history = emptyList()) == value.copy(history = emptyList()))
                old.history
            else
                old.history +
                    Change(
                        at,
                        old.describe(),
                        value.describe(),
                    )
        val changed = days + (d.toString() to value.copy(history = history))
        require(changed.values.count { it.open != null } <= 1) { "Bereits eingestempelt" }
        val ordered = changed.toSortedMap().values.flatMap { it.pairs }
        require(
            ordered.zipWithNext().all { (a, b) -> a.end != null && minutes(a.end, b.start) >= 0 }
        ) {
            "Zeiten überlappen sich"
        }
        return copy(days = changed)
    }

    fun stamp(clock: Clock, via: String, home: Boolean = options.home): Book {
        val tap = clock.millis()
        if (options.lastTap?.let { tap - it in 0..59999 } == true) return this
        check(!stale(clock.minute())) { "Gehzeit vergessen · bitte zuerst die Gehzeit klären" }
        val d = active ?: LocalDate.now(clock)
        val day = day(d)
        val open = day.open
        val changed =
            if (open == null)
                day.copy(
                    location = locations[if (home) 1 else 0],
                    pairs = day.pairs + Span(clock.minute(), via = via, zone = clock.zone.id),
                )
            else
                day.copy(
                    pairs = day.pairs.dropLast(1) + open.copy(end = clock.minute(), exitVia = via)
                )
        return edit(d, changed, clock.minute()).copy(options = options.copy(lastTap = tap))
    }
}
