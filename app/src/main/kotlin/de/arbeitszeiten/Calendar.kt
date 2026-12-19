package de.arbeitszeiten

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val codes =
    mapOf(
        "Leer" to "!",
        "Urlaub" to "U",
        "Gleittag" to "G",
        "Krank" to "K",
        "Kind krank" to "KK",
        "Sonderurlaub" to "SU",
        "Freistellung" to "FS",
        "Feiertag" to "FT",
        "Frei" to "·",
        "Vor Ort" to "VO",
        "Homeoffice" to "HO",
        "Dienstreise" to "DR",
        "Schulung" to "SC",
    )

private fun code(label: String) = codes[label].orEmpty()

@Composable
fun Choices(items: List<String>, selected: String, choose: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { item -> FilterChip(selected == item, { choose(item) }, { Text(item) }) }
    }
}

private fun spanText(d: LocalDate, spans: List<Span>) =
    spans.joinToString(", ") {
        it.start.time().hm() +
            "-" +
            (it.end?.time()?.let { e -> e.hm() + if (e.toLocalDate() > d) "+1" else "" } ?: "")
    }

private fun parseSpans(d: LocalDate, input: String, old: List<Span>): List<Span> {
    if (input.isBlank()) return emptyList()
    return input.split(",").map { part ->
        val text = part.trim()
        old.find { spanText(d, listOf(it)) == text }
            ?: run {
                val times = part.trim().split("-")
                require(times.size == 2 && times[1].isNotEmpty()) { "Beginn und Ende eingeben" }
                fun instant(text: String): String {
                    val date = if (text.endsWith("+1")) d.plusDays(1) else d
                    val local = date.atTime(LocalTime.parse(text.removeSuffix("+1")))
                    val zoned = local.atZone(ZoneId.systemDefault())
                    require(zoned.toLocalDateTime() == local) { "Uhrzeit existiert nicht" }
                    return zoned.toOffsetDateTime().toString()
                }
                val start = instant(times[0])
                val end = instant(times[1])
                // Bestätigungsart und Zone vorhandener Stempel bleiben erhalten
                val same = old.find { it.start.time().hm() == start.time().hm() }
                if (same == null) Span(start, end)
                else
                    same.copy(
                        end = end,
                        exitVia = if (same.end == null) "Manuell" else same.exitVia,
                    )
            }
    }
}

@Composable
fun Editor(b: Book, d: LocalDate, now: String, close: () -> Unit, save: (Book) -> Unit) {
    val old = b.day(d)
    var draft by remember { mutableStateOf(old) }
    var pairs by remember { mutableStateOf(spanText(d, old.pairs)) }
    var pauses by remember { mutableStateOf(spanText(d, old.breaks)) }
    var override by remember { mutableStateOf(old.override?.toString().orEmpty()) }
    var amount by remember { mutableStateOf(old.adjustment.toString()) }
    var error by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Book?>(null) }
    pending?.let { Confirm("Resturlaub reicht nicht", { pending = null }) { save(it) } }
    val r = b.result(d, now)
    Page(d.de()) {
        Text("Netto ${r.net.hours()} · Soll ${r.target.hours()} · Saldo ${r.delta.signed()}")
        r.warnings.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
        Choices(locations, draft.location) { draft = draft.copy(location = it) }
        Text("Mehrere Zeiten mit Komma trennen. Für den Folgetag +1 anhängen, z. B. 22:00-06:00+1.")
        Field("Arbeitszeiten · 07:00-16:00", pairs) { pairs = it }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
        old.pairs.forEach { Text("${it.start.time().hm()} · ${it.via} / ${it.exitVia}") }
        Field("Pausen · 12:00-12:45", pauses) { pauses = it }
        Field("Pause überschreiben (Min.)", override) { override = it }
        Choices(listOf("Keine") + absences, draft.absence.ifEmpty { "Keine" }) {
            draft = draft.copy(absence = if (it == "Keine") "" else it, half = false)
        }
        if (draft.absence != "") Toggle("Halber Tag", draft.half) { draft = draft.copy(half = it) }
        Field("Notiz", draft.note) { draft = draft.copy(note = it) }
        Field("Saldokorrektur (± Min.)", amount) { amount = it }
        Field("Begründung", draft.reason) { draft = draft.copy(reason = it) }
        Button(
            onClick = {
                try {
                    val value =
                        draft.copy(
                            pairs = parseSpans(d, pairs, old.pairs),
                            breaks = parseSpans(d, pauses, old.breaks),
                            override = override.takeIf { it.isNotBlank() }?.toInt(),
                            adjustment = amount.toInt(),
                        )
                    val next = b.edit(d, value, now)
                    if (
                        value.absence == "Urlaub" &&
                            next.vacation(now.time().toLocalDate(), d.year).left < 0
                    )
                        pending = next
                    else save(next)
                } catch (e: Exception) {
                    error = e.message ?: "Bitte Eingaben prüfen"
                }
            }
        ) {
            Text("Speichern")
        }
        TextButton(onClick = close) { Text("Abbrechen") }
        Text("Änderungsprotokoll", style = MaterialTheme.typography.titleLarge)
        old.history.asReversed().forEach { Text("${it.at}\nAlt: ${it.old}\nNeu: ${it.new}") }
    }
}

@Composable
fun CalendarPage(
    b: Book,
    today: LocalDate,
    now: String,
    edit: (LocalDate) -> Unit,
    save: (Book) -> Unit,
) {
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var from by remember { mutableStateOf(today.de()) }
    var to by remember { mutableStateOf(today.de()) }
    var kind by remember { mutableStateOf("Urlaub") }
    var half by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Book?>(null) }
    var error by remember { mutableStateOf("") }
    pending?.let {
        Confirm("Resturlaub reicht nicht", { pending = null }) {
            save(it)
            pending = null
        }
    }
    Page("Kalender") {
        Row {
            TextButton(onClick = { month = month.minusMonths(1) }) { Text("Zurück") }
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMANY)),
                Modifier.weight(1f),
            )
            TextButton(onClick = { month = month.plusMonths(1) }) { Text("Weiter") }
        }
        val offset = month.atDay(1).dayOfWeek.value - 1
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                for (label in listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")) Text(
                    label,
                    Modifier.width(50.dp),
                )
            }
            for (week in 0..(offset + month.lengthOfMonth() - 1) / 7) Row {
                for (i in 1..7) {
                    val n = 7 * week + i - offset
                    if (n !in 1..month.lengthOfMonth()) Spacer(Modifier.width(50.dp))
                    else {
                        val d = month.atDay(n)
                        val v = b.day(d)
                        val label =
                            when {
                                b.empty(d, now) -> "Leer"
                                v.absence.isNotEmpty() -> v.absence
                                v.pairs.isNotEmpty() -> v.location
                                b.rules(d).holiday(d) -> "Feiertag"
                                b.rules(d).target(d) == 0 -> "Frei"
                                else -> ""
                            }
                        val color =
                            when (label) {
                                "Urlaub" -> green
                                "Leer" -> MaterialTheme.colorScheme.error
                                "Feiertag",
                                "Frei" -> amber
                                "" -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.primary
                            }
                        TextButton(
                            onClick = { edit(d) },
                            modifier =
                                Modifier.width(50.dp).heightIn(min = 52.dp).semantics {
                                    contentDescription = d.de() + " " + label
                                },
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Text("$n\n${code(label)}", color = color)
                        }
                    }
                }
            }
        }
        Text(
            "Zeichen: " +
                listOf("Leer", "Urlaub", "Gleittag", "Krank", "Kind krank", "Sonderurlaub", "Freistellung", "Feiertag", "Frei", "Vor Ort", "Homeoffice", "Dienstreise", "Schulung")
                    .joinToString(" · ") { "${code(it)} = $it" } +
                ". „Leer“: Arbeitstag ohne Eintrag, zählt als Minus."
        )
        val v = b.vacation(today, month.year)
        Text(
            "Anspruch ${v.allowance} · genommen ${v.used.daysText()} · geplant ${v.planned.daysText()} · Rest ${v.left.daysText()}"
        )
        Text("Abwesenheit planen", style = MaterialTheme.typography.titleLarge)
        Field("Von · TT.MM.JJJJ", from) { from = it }
        Field("Bis · TT.MM.JJJJ", to) { to = it }
        Choices(absences, kind) { kind = it }
        Toggle("Halbe Tage", half) { half = it }
        Button(
            onClick = {
                try {
                    val start = LocalDate.parse(from, german)
                    val end = LocalDate.parse(to, german)
                    require(end >= start && end < start.plusYears(1)) { "Zeitraum prüfen" }
                    val next =
                        dates(start, end)
                            .filter { b.rules(it).target(it) > 0 }
                            .fold(b) { acc, d ->
                                acc.edit(d, acc.day(d).copy(absence = kind, half = half), now)
                            }
                    if (
                        kind == "Urlaub" &&
                            (start.year..end.year).any { next.vacation(today, it).left < 0 }
                    )
                        pending = next
                    else save(next)
                    error = ""
                } catch (e: Exception) {
                    error = e.message ?: "Datum prüfen"
                }
            }
        ) {
            Text("Zeitraum speichern")
        }
        if (error != "") Text(error)
        Text("Brückentage", style = MaterialTheme.typography.titleLarge)
        remember(b, month.year) { b.bridges(month.year).filter { it.first >= today } }
            .forEach { (d, count) ->
                TextButton(
                    onClick = {
                        from = d.de()
                        to = from
                    }
                ) {
                    Text("${d.de()} · 1 Tag Urlaub → $count Tage frei")
                }
            }
    }
}
