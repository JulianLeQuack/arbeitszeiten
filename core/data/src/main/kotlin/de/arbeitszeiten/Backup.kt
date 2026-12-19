package de.arbeitszeiten

import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.*

val codec = Json { encodeDefaults = true }

typealias Archive = Map<String, ByteArray>

private typealias Rows = List<List<String>>

object Backup {
    private val names =
        listOf(
            "tage",
            "stempel",
            "pausen",
            "abwesenheiten",
            "korrekturen",
            "aenderungsprotokoll",
            "tarif_versionen",
            "einstellungen",
            "feiertage_sonderfrei",
        )

    fun folder(now: OffsetDateTime) =
        "Arbeitszeiten_" + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))

    private fun csv(rows: Rows) =
        rows
            .joinToString("\r\n", "\uFEFF", "\r\n") { row ->
                row.joinToString(";") { "\"" + it.replace("\"", "\"\"") + "\"" }
            }
            .toByteArray()

    private fun read(bytes: ByteArray): Rows {
        val text = bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val ch = text[i++]
            when {
                ch == '"' && quoted && text.getOrNull(i) == '"' -> {
                    field.append(ch)
                    i++
                }
                ch == '"' -> quoted = !quoted
                quoted -> field.append(ch)
                ch == ';' -> {
                    row.add(field.toString())
                    field.clear()
                }
                ch == '\n' -> {
                    row.add(field.toString())
                    field.clear()
                    rows.add(row)
                    row = mutableListOf()
                }
                ch != '\r' -> field.append(ch)
            }
        }
        require(!quoted && row.isEmpty() && field.isEmpty() && rows.isNotEmpty())
        return rows
    }

    private fun tables(book: Book): Map<String, Rows> {
        val days = book.days.toSortedMap()
        fun spans(select: (Day) -> List<Span>) =
            listOf(listOf("Datum", "Beginn", "Ende", "Bestätigung", "Endbestätigung", "Zone")) +
                days.flatMap { (d, v) ->
                    select(v).map {
                        listOf(d, it.start, it.end.orEmpty(), it.via, it.exitVia, it.zone)
                    }
                }
        return mapOf(
            "tage" to
                listOf(listOf("Datum", "Art", "Pause", "Notiz")) +
                    days.map { (d, v) ->
                        listOf(d, v.location, v.override?.toString().orEmpty(), v.note)
                    },
            "stempel" to spans { it.pairs },
            "pausen" to spans { it.breaks },
            "abwesenheiten" to
                listOf(listOf("Datum", "Art", "Tage")) +
                    days
                        .filterValues { it.absence.isNotEmpty() }
                        .map { (d, v) -> listOf(d, v.absence, if (v.half) "0.5" else "1") },
            "korrekturen" to
                listOf(listOf("Datum", "Minuten", "Grund")) +
                    days
                        .filterValues { it.adjustment != 0 || it.reason.isNotEmpty() }
                        .map { (d, v) -> listOf(d, v.adjustment.toString(), v.reason) },
            "aenderungsprotokoll" to
                listOf(listOf("Datum", "Zeitpunkt", "Alt", "Neu")) +
                    days.flatMap { (d, v) -> v.history.map { listOf(d, it.at, it.old, it.new) } },
            "tarif_versionen" to
                listOf(listOf("Datum", "Regeln")) +
                    book.versions.toSortedMap().map { (d, v) ->
                        listOf(d, codec.encodeToString(v.copy(special = emptyList())))
                    },
            "einstellungen" to
                listOf(
                    listOf("Datum", "Optionen"),
                    listOf(book.options.start, codec.encodeToString(book.options)),
                ),
            "feiertage_sonderfrei" to
                listOf(listOf("Datum", "Monat-Tag")) +
                    book.versions.toSortedMap().flatMap { (d, v) ->
                        v.special.map { listOf(d, it) }
                    },
        )
    }

    fun export(book: Book, now: OffsetDateTime): Archive {
        val tables = tables(book)
        val files = mutableMapOf<String, ByteArray>()
        val manifest =
            listOf(listOf("Schema", "App", "Zeit", "Datei", "Zeilen", "SHA-256")) +
                tables.map { (name, rows) ->
                    val bytes = csv(rows)
                    files["$name.csv"] = bytes
                    listOf(
                        "1",
                        "1.0",
                        now.toString(),
                        "$name.csv",
                        rows.lastIndex.toString(),
                        bytes.sha256(),
                    )
                }
        files["manifest.csv"] = csv(manifest)
        return files
    }

    fun restore(load: (String) -> ByteArray): Book {
        fun rows(name: String, checksum: String? = null) =
            try {
                val bytes = load(name)
                require(checksum == null || bytes.sha256() == checksum) { "Prüfsumme falsch" }
                read(bytes)
            } catch (e: Exception) {
                error("$name: ${e.message}")
            }
        val manifest = rows("manifest.csv").drop(1)
        require(manifest.size == names.size && manifest.all { it.size == 6 }) {
            "manifest.csv ungültig"
        }
        require(manifest.none { it[0].toInt() > 1 }) { "Sicherung stammt aus neuerer App-Version" }
        val days = sortedMapOf<String, Day>()
        val versions = mutableMapOf<String, Rules>()
        var options: Options? = null
        val headers = tables(Book(Options("2000-01-01")))
        for (name in names) {
            val file = "$name.csv"
            val meta = manifest.singleOrNull { it[3] == file } ?: error("$file fehlt")
            val data = rows(file, meta[5])
            require(
                meta[0] == "1" &&
                    data.lastIndex.toString() == meta[4] &&
                    data.first() == headers.getValue(name).first()
            ) {
                "$file: Schema oder Zeilenzahl"
            }
            data.drop(1).forEachIndexed { index, r ->
                try {
                    require(r.size == data.first().size)
                    val d = r[0]
                    d.date()
                    val day = days[d]
                    when (name) {
                        "tage" -> {
                            require(day == null)
                            days[d] =
                                Day(
                                    location = r[1],
                                    override = r[2].ifBlank { null }?.toInt(),
                                    note = r[3],
                                )
                        }
                        "stempel",
                        "pausen" -> {
                            val p = Span(r[1], r[2].ifBlank { null }, r[3], r[4], r[5])
                            p.start.time()
                            p.end?.time()
                            days[d] =
                                if (name == "stempel") day!!.copy(pairs = day.pairs + p)
                                else day!!.copy(breaks = day.breaks + p)
                        }
                        "abwesenheiten" -> {
                            require(r[2] in listOf("0.5", "1"))
                            days[d] = day!!.copy(absence = r[1], half = r[2] == "0.5")
                        }
                        "korrekturen" ->
                            days[d] = day!!.copy(adjustment = r[1].toInt(), reason = r[2])
                        "aenderungsprotokoll" -> {
                            r[1].time()
                            days[d] = day!!.copy(history = day.history + Change(r[1], r[2], r[3]))
                        }
                        "tarif_versionen" -> {
                            require(d !in versions)
                            versions[d] = codec.decodeFromString<Rules>(r[1])
                        }
                        "feiertage_sonderfrei" ->
                            versions[d] =
                                versions.getValue(d).let { it.copy(special = it.special + r[1]) }
                        "einstellungen" -> {
                            require(options == null)
                            options =
                                codec.decodeFromString<Options>(r[1]).also {
                                    require(it.start == d && it.keep > 0)
                                }
                        }
                    }
                } catch (e: Exception) {
                    error("$file Zeile ${index+2}: ${e.message}")
                }
            }
        }
        require("1900-01-01" in versions && options != null) { "Tarif oder Einstellungen fehlen" }
        val now = manifest.first()[2]
        var last: Span? = null
        days.entries.forEachIndexed { i, (d, v) ->
            try {
                v.validate(d.date(), now)
                if (v.pairs.isNotEmpty()) {
                    last?.let { require(minutes(it.end!!, v.pairs.first().start) >= 0) }
                    last = v.pairs.last()
                }
            } catch (e: Exception) {
                error("tage.csv Zeile ${i+2}: ${e.message}")
            }
        }
        return Book(options, versions, days)
    }
}
