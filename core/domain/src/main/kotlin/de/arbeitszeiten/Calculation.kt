package de.arbeitszeiten

import java.time.*

data class ResultDay(
    val date: LocalDate,
    val gross: Int,
    val pause: Int,
    val net: Int,
    val target: Int,
    val delta: Int,
    val deadline: OffsetDateTime?,
    val finish: OffsetDateTime?,
    val warnings: List<String>,
    val alarms: List<OffsetDateTime>,
)

fun Book.result(d: LocalDate, now: String): ResultDay {
    val r = rules(d)
    val day = day(d)
    val first = day.pairs.firstOrNull()?.start?.time()
    val gross = day.pairs.sumOf { it.length(now) }.coerceAtLeast(0)
    val home = day.location == "Homeoffice"
    val manual = day.breaks.isNotEmpty()
    val requested =
        if (manual) day.breaks.sumOf { it.length(now) }
        else day.override ?: if (home) 0 else r.pause
    val valid =
        if (manual) day.breaks.sumOf { it.length(now).takeIf { m -> m >= r.segment } ?: 0 }
        else requested
    val minimum =
        when {
            gross - requested > r.second -> r.longBreak
            gross - requested > r.first -> r.shortBreak
            else -> 0
        }
    val missing = (minimum - valid).coerceAtLeast(0)
    val extra = if (home && r.supplement) missing else 0
    val pause = minOf(gross, requested + extra)
    val target = r.target(d)
    val credit =
        when {
            day.absence == "" || day.absence == "Gleittag" -> 0
            day.half -> target / 2
            else -> target
        }
    val deadline = first?.plusMinutes(r.limit.toLong())
    val completed = day.pairs.filter { it.end != null }.sumOf { it.length(now) }
    val finish =
        day.open
            ?.start
            ?.time()
            ?.plusMinutes(
                (target - credit + requested + extra - completed).coerceAtLeast(0).toLong()
            )
    val warnings = buildList {
        if (missing > 0)
            add(
                if (extra > 0) "Mindestpause um $extra Min. ergänzt"
                else
                    "$minimum Min. Pause gesetzlich vorgeschrieben · unter gesetzlicher Mindestpause"
            )
        if (gross - pause > r.maxNet) add("Höchstarbeitszeit überschritten")
        if (first != null) {
            if (r.holiday(d) || d.dayOfWeek == DayOfWeek.SUNDAY) add("Arbeit am Sonn-/Feiertag")
            if (day.open?.length(now)?.let { it > 960 } == true)
                add("Ungültig · seit über 16 Std. offen")
            if (day.open != null && !now.time().isBefore(deadline))
                add("${r.limit.hours()} erreicht")
            if (
                r.coreFrom.isNotEmpty() &&
                    (first.toLocalTime() > LocalTime.parse(r.coreFrom) ||
                        day.pairs
                            .last()
                            .end
                            ?.time()
                            ?.toLocalTime()
                            ?.isBefore(LocalTime.parse(r.coreTo)) == true)
            )
                add("Kernzeit verfehlt")
            val previous =
                day(d.minusDays(1)).pairs.lastOrNull()?.end?.time()
                    ?: day(d.minusDays(2)).pairs.lastOrNull()?.end?.time()
            if (previous != null && previous.plusMinutes(r.rest.toLong()).isAfter(first)) {
                val gap = Duration.between(previous, first).toMinutes().toInt()
                add(
                    "Ruhezeit nur ${gap.hours()} Std., ${r.rest.hours()} Std. erreicht um ${previous.plusMinutes(r.rest.toLong()).hm()}"
                )
            }
        }
    }
    val alarms =
        if (deadline != null && day.open != null)
            listOf(r.early, r.late, 0).map { deadline.minusMinutes(it.toLong()) }
        else emptyList()
    return ResultDay(
        d,
        gross,
        pause,
        gross - pause,
        target,
        gross - pause + credit - target + day.adjustment,
        deadline,
        finish,
        warnings,
        alarms,
    )
}

fun dates(from: LocalDate, to: LocalDate) =
    generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }

/** Der heutige Tag zählt erst, wenn er begonnen hat. Sonst würde das Tagessoll schon morgens fehlen. */
fun Book.counts(d: LocalDate, now: String): Boolean {
    if (d < now.time().toLocalDate()) return true
    val v = day(d)
    return v.pairs.isNotEmpty() ||
        v.absence.isNotEmpty() ||
        v.adjustment != 0 ||
        v.breaks.isNotEmpty()
}

fun Book.balance(d: LocalDate, now: String) =
    options.initial +
        dates(options.start.date(), d).filter { counts(it, now) }.sumOf { result(it, now).delta }

/** Vergangene Arbeitstage ohne Eintrag: zählen mit dem vollen Soll als Minus. */
fun Book.empty(d: LocalDate, now: String): Boolean {
    val v = day(d)
    return d < now.time().toLocalDate() &&
        d >= options.start.date() &&
        rules(d).target(d) > 0 &&
        v.pairs.isEmpty() &&
        v.absence.isEmpty() &&
        v.adjustment == 0 &&
        v.breaks.isEmpty()
}

fun Rules.balanceWarning(balance: Int): String? {
    val boundary = if (balance >= 0) plus else -minus
    return if (kotlin.math.abs(balance.toLong()) * 100 >= kotlin.math.abs(boundary) * percent)
        "Gleitzeit ${balance.signed()} · Grenze ${boundary.signed()}"
    else null
}

fun Book.forecast(today: LocalDate, end: LocalDate, now: String) =
    balance(today, now) +
        dates(today.plusDays(1), end).sumOf {
            if (day(it).absence == "Gleittag") -rules(it).target(it) / (if (day(it).half) 2 else 1)
            else 0
        }

data class Vacation(val allowance: Int, val used: Double, val planned: Double) {
    val left
        get() = allowance - used - planned

    fun reminder(d: LocalDate) =
        if (d.monthValue in listOf(10, 12) && d.dayOfMonth == 1 && left > 0)
            "${left.toString().removeSuffix(".0")} Urlaubstage verfallen am 31.12."
        else null
}

fun Book.vacation(today: LocalDate, year: Int = today.year): Vacation {
    val ref = if (today.year == year) today else LocalDate.of(year, 12, 31)
    val allowance = rules(ref).leave
    val start = options.start.date()
    var used = if (year == start.year) rules(start).leave - options.remaining else 0.0
    var planned = 0.0
    for ((key, value) in days) {
        if (value.absence != "Urlaub") continue
        val d = key.date()
        if (d.year != year || d < start || rules(d).target(d) == 0) continue
        val amount = if (value.half) 0.5 else 1.0
        if (d <= today) used += amount else planned += amount
    }
    return Vacation(allowance, used, planned)
}

fun Book.bridges(year: Int): List<Pair<LocalDate, Int>> {
    fun free(d: LocalDate) = rules(d).target(d) == 0
    return dates(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
        .mapNotNull { d ->
            if (free(d) || !free(d.minusDays(1)) || !free(d.plusDays(1))) null
            else {
                val count =
                    1 +
                        listOf(-1L, 1L).sumOf { step ->
                            generateSequence(d.plusDays(step)) { it.plusDays(step) }
                                .take(31)
                                .takeWhile(::free)
                                .count()
                        }
                d to count
            }
        }
        .toList()
}
