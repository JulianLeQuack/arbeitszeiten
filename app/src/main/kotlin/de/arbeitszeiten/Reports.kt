package de.arbeitszeiten

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.temporal.TemporalAdjusters

@Composable
fun Reports(b: Book, now: String) {
    val today = now.time().toLocalDate()
    var filter by remember { mutableStateOf("Monat") }
    var cursor by remember { mutableStateOf(today) }
    val start =
        when (filter) {
            "Woche" -> cursor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            "Monat" -> cursor.withDayOfMonth(1)
            "Jahr" -> cursor.withDayOfYear(1)
            else -> b.options.start.date()
        }
    fun shift(n: Long) =
        when (filter) {
            "Woche" -> start.plusWeeks(n)
            "Monat" -> start.plusMonths(n)
            "Jahr" -> start.plusYears(n)
            else -> today.plusDays(1)
        }
    val end = minOf(today, shift(1).minusDays(1))
    val rows =
        remember(b, now, start, end) {
            dates(maxOf(start, b.options.start.date()), end)
                .filter { b.counts(it, now) }
                .map { b.result(it, now) }
                .toList()
        }
    val balances =
        remember(rows, b) {
            rows.runningFold(b.balance(start.minusDays(1), now)) { sum, r -> sum + r.delta }
        }
    val ink = MaterialTheme.colorScheme.primary
    val contrast = MaterialTheme.colorScheme.outline
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Auswertung", style = MaterialTheme.typography.headlineMedium)
            Choices(listOf("Woche", "Monat", "Jahr", "Alles"), filter) {
                filter = it
                cursor = today
            }
            if (filter != "Alles")
                Row {
                    TextButton(
                        onClick = { cursor = shift(-1) },
                        enabled = start > b.options.start.date(),
                    ) {
                        Text("Zurück")
                    }
                    Text("${start.de()} – ${end.de()}", Modifier.weight(1f))
                    TextButton(onClick = { cursor = shift(1) }, enabled = end < today) {
                        Text("Weiter")
                    }
                }
            Text(
                "Soll ${rows.sumOf { it.target }.hours()} · Ist ${rows.sumOf { it.net }.hours()} · Differenz ${rows.sumOf { it.delta }.signed()}"
            )
            Text(
                "Gleitzeit ${balances.last().signed()}",
                style = MaterialTheme.typography.titleLarge,
            )
            Canvas(Modifier.fillMaxWidth().height(116.dp).padding(vertical = 6.dp)) {
                val low = minOf(0, balances.min())
                val high = maxOf(1, balances.max())
                fun point(i: Int, v: Int) =
                    Offset(
                        size.width * i / maxOf(1, rows.size),
                        size.height * (high - v) / (high - low),
                    )
                drawLine(contrast, point(0, 0), point(rows.size, 0))
                balances.zipWithNext().forEachIndexed { i, (a, z) ->
                    drawLine(ink, point(i, a), point(i + 1, z), 4f)
                }
            }
            Text("Netto pro Tag · Strich = Soll")
            Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                val step = size.width / maxOf(1, rows.size)
                val scale =
                    size.height / maxOf(1, rows.maxOfOrNull { maxOf(it.net, it.target) } ?: 0)
                rows.forEachIndexed { i, r ->
                    drawRect(
                        ink,
                        Offset(step * i, size.height - r.net * scale),
                        Size(step * 0.85f, r.net * scale),
                    )
                    val y = size.height - r.target * scale
                    drawLine(contrast, Offset(step * i, y), Offset(step * (i + 1), y), 4f)
                }
            }
            val days = rows.map { b.day(it.date) }
            val worked = days.filter { it.pairs.isNotEmpty() }
            val home = worked.count { it.location == "Homeoffice" }
            val ratio = home.toFloat() / maxOf(1, worked.size)
            Text(
                "Vor Ort ${worked.count { it.location=="Vor Ort" }} · Homeoffice $home (${(100*ratio).toInt()} %)"
            )
            LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
            fun count(type: String) =
                days.filter { it.absence == type }.sumOf { if (it.half) 0.5 else 1.0 }.daysText()
            fun avg(values: List<String>) =
                if (values.isEmpty()) "–"
                else
                    values
                        .map { it.time().toLocalTime().toSecondOfDay() / 60 }
                        .average()
                        .toInt()
                        .hours()
            Text("Urlaub ${count("Urlaub")} · Krank ${count("Krank")}")
            Text(
                "Ø Beginn ${avg(worked.map { it.pairs.first().start })} · Ende ${avg(worked.mapNotNull { it.pairs.last().end })}"
            )
            Text(
                "${rows.count { it.warnings.isNotEmpty() }} Tage mit Hinweisen · ${rows.count { it.net>b.rules(it.date).maxNet }} über Höchstarbeitszeit"
            )
            Text(
                "Prognose Monatsende ${b.forecast(today,today.withDayOfMonth(today.lengthOfMonth()),now).signed()} · Jahresende ${b.forecast(today,today.withDayOfYear(today.lengthOfYear()),now).signed()}"
            )
        }
        itemsIndexed(rows) { i, r ->
            val day = b.day(r.date)
            HorizontalDivider()
            Text(
                "${r.date.de()} · ${day.absence.ifEmpty { if (r.gross>0) day.location else "–" }} · ${balances[i+1].signed()}"
            )
            Text("Soll ${r.target.hours()} · Ist ${r.net.hours()} · ${r.delta.signed()}")
            if (day.adjustment != 0) Text("${day.adjustment.signed()} · ${day.reason}")
            if (b.empty(r.date, now))
                Text("Kein Eintrag · zählt mit vollem Soll als Minus", color = MaterialTheme.colorScheme.error)
            r.warnings.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
