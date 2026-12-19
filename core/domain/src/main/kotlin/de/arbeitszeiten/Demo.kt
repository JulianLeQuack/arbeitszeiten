package de.arbeitszeiten

import java.time.*

fun Book.demo(today: LocalDate): Book {
    val start = today.minusYears(3)
    val entries =
        dates(start, today.minusDays(1))
            .filter { rules(it).target(it) > 0 }
            .associate { d ->
                val morning = d.atTime(7, d.dayOfYear % 50).atZone(ZoneId.systemDefault())
                val end = morning.plusMinutes(450L + d.dayOfYear % 31)
                d.toString() to
                    when {
                        d.dayOfYear % 17 == 0 -> Day(absence = "Urlaub")
                        d.dayOfYear % 41 == 0 -> Day(absence = "Krank")
                        else ->
                            Day(
                                location = locations[d.dayOfYear % 2],
                                override = 45,
                                pairs =
                                    listOf(
                                        Span(
                                            morning.toOffsetDateTime().toString(),
                                            end.toOffsetDateTime().toString(),
                                        )
                                    ),
                            )
                    }
            }
    return copy(options = options.copy(start = start.toString()), days = entries)
}
