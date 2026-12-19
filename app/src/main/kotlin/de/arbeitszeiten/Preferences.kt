package de.arbeitszeiten

import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.time.*
import kotlinx.serialization.json.*

@Composable
fun Cards(activity: MainActivity, options: Options, change: (Options) -> Unit) {
    var name by remember { mutableStateOf("Werksausweis") }
    var reading by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf<ByteArray?>(null) }
    var status by remember { mutableStateOf("") }
    options.badges.forEach { badge ->
        TextButton(onClick = { change(options.copy(badges = options.badges - badge)) }) {
            Text("${badge.name} löschen")
        }
    }
    Field("Ausweisname", name) { name = it }
    OutlinedButton(
        onClick = {
            reading = !reading
            first = null
            status = ""
        }
    ) {
        Text(if (reading) "Abbrechen" else "Ausweis anlernen")
    }
    if (reading && NfcAdapter.getDefaultAdapter(activity)?.isEnabled != true) {
        Text("NFC nicht verfügbar oder ausgeschaltet. Ausweise lassen sich so nicht anlernen.")
        TextButton(
            onClick = {
                activity.startActivity(Intent(android.provider.Settings.ACTION_NFC_SETTINGS))
            }
        ) {
            Text("NFC-Einstellungen")
        }
    }
    if (reading) {
        Text(if (first == null) "Ausweis anhalten" else "Ausweis entfernen und erneut anhalten")
        Reader(activity) { uid ->
            val previous = first
            if (previous == null) first = uid
            else {
                status =
                    try {
                        val badge = Badge.learn(name, previous, uid)
                        change(options.copy(badges = options.badges + badge))
                        "Ausweis gespeichert"
                    } catch (e: Exception) {
                        e.message.orEmpty()
                    }
                reading = false
                first = null
            }
        }
    }
    if (status.isNotEmpty()) Text(status)
}

@Composable
fun Setup(activity: MainActivity, vm: Model) {
    var step by remember { mutableIntStateOf(1) }
    var week by remember { mutableStateOf("35") }
    var leave by remember { mutableStateOf("30") }
    var start by remember { mutableStateOf(LocalDate.now(vm.clock).de()) }
    var initial by remember { mutableStateOf("0") }
    var remaining by remember { mutableStateOf("30") }
    var options by remember { mutableStateOf(Options(LocalDate.now(vm.clock).toString())) }
    var rules by remember { mutableStateOf(Rules()) }
    androidx.activity.compose.BackHandler(enabled = step > 1) { step-- }
    Page("Einrichtung · $step/4") {
        when (step) {
            1 -> {
                Text("Tarif · Bayern, Montag bis Freitag")
                Field("Wochenstunden", week) { week = it }
                Field("Jahresurlaub", leave) {
                    leave = it
                    remaining = it
                }
                Text(
                    "Vor Ort werden täglich 45 Minuten Pause abgezogen. Alle Regeln sind später änderbar."
                )
                Transfers(vm, null)
            }
            2 -> {
                Field("Startdatum · TT.MM.JJJJ", start) { start = it }
                Field("Anfangssaldo (± Min.)", initial) { initial = it }
                Field("Resturlaub", remaining) { remaining = it }
                Text(
                    "Jeder Arbeitstag ab dem Startdatum ohne Eintrag zählt mit dem vollen Tagessoll als Minus. Bei einem Startdatum in der Vergangenheit bitte Anfangssaldo oder Einträge anpassen."
                )
            }
            3 -> {
                Toggle("Stempeln bestätigen", rules.confirm) { rules = rules.copy(confirm = it) }
                Text("Fingerabdruck, Ausweis oder Geräte-PIN. Ausweise werden nur gelesen.")
                Cards(activity, options) { options = it }
            }
            4 -> {
                Text("Für Stempelbuttons und rechtzeitige Warnungen")
                Permissions()
            }
        }
        Button(
            onClick = {
                vm.run {
                    when (step) {
                        1 ->
                            rules =
                                rules.copy(
                                    week = (week.replace(',', '.').toDouble() * 60).toInt(),
                                    leave = leave.toInt(),
                                )
                        2 -> {
                            val date = LocalDate.parse(start, german)
                            require(date.year >= 1900 && date <= LocalDate.now(vm.clock)) {
                                "Startdatum prüfen"
                            }
                            options =
                                options.copy(
                                    start = date.toString(),
                                    initial = initial.toInt(),
                                    remaining = remaining.replace(',', '.').toDouble(),
                                )
                        }
                        4 -> {
                            vm.repo.save(null, Book(options, mapOf("1900-01-01" to rules)))
                            return@run
                        }
                    }
                    step++
                }
            }
        ) {
            Text(if (step == 4) "Los geht’s" else "Weiter")
        }
        if (step > 1) TextButton(onClick = { step-- }) { Text("Zurück") }
    }
}

@Composable
fun Transfers(vm: Model, b: Book?) {
    var action by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Pair<Uri, Book>?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null)
                vm.run {
                    when (action) {
                        "import" -> pending = uri to vm.repo.preview(uri)
                        "export" -> status = "Gesichert · " + vm.repo.export(uri, b!!)
                        "weekly" -> {
                            ctx.contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                            )
                            vm.repo.folder(uri)
                            vm.repo.save(b, b!!.copy(options = b.options.copy(weekly = true)))
                        }
                    }
                }
        }
    pending?.let { (uri, next) ->
        val keys = next.days.keys
        Confirm(
            "${next.days.values.sumOf { it.pairs.size }} Stempelpaare · ${keys.minOrNull() ?: "–"} bis ${keys.maxOrNull() ?: "–"}\nAlle Daten ersetzen? Der bisherige Stand wird zuvor im gewählten Ordner gesichert.",
            { pending = null },
        ) {
            pending = null
            vm.run {
                vm.repo.restore(uri, b, next)
                status = "Wiederhergestellt"
            }
        }
    }
    Text("Nur lokale Ordner wählen. CSV-Dateien enthalten persönliche Daten im Klartext.")
    OutlinedButton(
        onClick = {
            action = "import"
            pick.launch(null)
        }
    ) {
        Text("Sicherung wiederherstellen")
    }
    if (status != "") Text(status, color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
    if (b != null) {
        OutlinedButton(
            onClick = {
                action = "export"
                pick.launch(null)
            }
        ) {
            Text("CSV exportieren")
        }
        Toggle("Wöchentlich sichern", b.options.weekly) {
            if (it) {
                action = "weekly"
                pick.launch(null)
            } else vm.run { vm.repo.save(b, b.copy(options = b.options.copy(weekly = false))) }
        }
        var keep by remember { mutableStateOf(b.options.keep.toString()) }
        Field("Anzahl Sicherungen", keep) { keep = it }
        TextButton(
            onClick = {
                vm.run {
                    require(keep.toInt() > 0)
                    vm.repo.save(b, b.copy(options = b.options.copy(keep = keep.toInt())))
                }
            }
        ) {
            Text("Anzahl übernehmen")
        }
    }
}

private val labels =
    mapOf(
        "week" to "Wochensoll (Min.)",
        "weekdays" to "Mo–So in Min. · −1 automatisch, 0 frei",
        "leave" to "Urlaubstage",
        "plus" to "Plusgrenze (Min.)",
        "minus" to "Minusgrenze (Min.)",
        "percent" to "Warnschwelle (%)",
        "pause" to "Vor-Ort-Pause (Min.)",
        "limit" to "Anwesenheitsgrenze (Min.)",
        "maxNet" to "Netto maximal (Min.)",
        "rest" to "Ruhezeit (Min.)",
        "first" to "Erste Schwelle (Min.)",
        "second" to "Zweite Schwelle (Min.)",
        "shortBreak" to "Erste Mindestpause (Min.)",
        "longBreak" to "Zweite Mindestpause (Min.)",
        "segment" to "Pausenabschnitt (Min.)",
        "early" to "Erste Vorwarnung (Min.)",
        "late" to "Zweite Vorwarnung (Min.)",
        "supplement" to "Mindestpause im Homeoffice ergänzen",
        "assumption" to "Mariä Himmelfahrt",
        "augsburg" to "Augsburger Friedensfest",
        "special" to "Sonderfrei (MM-TT, durch Komma getrennt)",
        "coreFrom" to "Kernzeit ab (HH:mm)",
        "coreTo" to "Kernzeit bis (HH:mm)",
        "confirm" to "Stempeln bestätigen",
    )

@Composable
fun Tariff(vm: Model, b: Book, today: LocalDate) {
    var date by remember { mutableStateOf(today.de()) }
    var pending by remember { mutableStateOf<Book?>(null) }
    var base by remember(b.versions) { mutableStateOf(b.rules(today)) }
    val fields =
        remember(base) {
            mutableStateMapOf<String, String>().apply {
                codec.encodeToJsonElement(base).jsonObject.forEach { (k, v) ->
                    put(
                        k,
                        if (v is JsonArray) v.joinToString(",") { it.jsonPrimitive.content }
                        else v.jsonPrimitive.content,
                    )
                }
            }
        }
    pending?.let {
        Confirm("Ab $date rückwirkend neu berechnen?", { pending = null }) {
            pending = null
            vm.run { vm.repo.save(b, it) }
        }
    }
    b.versions.toSortedMap().forEach { (key, value) ->
        TextButton(
            onClick = {
                date = key.date().de()
                base = value
            }
        ) {
            Text("Version ab ${key.date().de()} · ${value.week.hours()} Std.")
        }
    }
    Field("Gültig ab", date) { date = it }
    labels.forEach { (key, label) ->
        val value = fields.getValue(key)
        if (key in listOf("supplement", "assumption", "augsburg", "confirm"))
            Toggle(label, value.toBoolean()) { fields[key] = it.toString() }
        else Field(label, value) { fields[key] = it }
    }
    Button(
        onClick = {
            vm.run {
                val d = LocalDate.parse(date, german)
                val rules =
                    codec.decodeFromJsonElement<Rules>(
                        buildJsonObject {
                            fields.forEach { (k, v) ->
                                put(
                                    k,
                                    when (k) {
                                        "weekdays" ->
                                            JsonArray(
                                                v.split(",").map {
                                                    JsonPrimitive(it.trim().toInt())
                                                }
                                            )
                                        "special" ->
                                            JsonArray(
                                                v.split(",")
                                                    .filter { it.isNotBlank() }
                                                    .map { JsonPrimitive(it.trim()) }
                                            )
                                        "coreFrom",
                                        "coreTo" -> JsonPrimitive(v)
                                        "supplement",
                                        "assumption",
                                        "augsburg",
                                        "confirm" -> JsonPrimitive(v.toBoolean())
                                        else -> JsonPrimitive(v.toInt())
                                    },
                                )
                            }
                        }
                    )
                val next = b.copy(versions = b.versions + (d.toString() to rules))
                if (d < today) pending = next else vm.repo.save(b, next)
            }
        }
    ) {
        Text("Tarif speichern")
    }
}

@Composable
fun Preferences(activity: MainActivity, vm: Model, b: Book, today: LocalDate) {
    val o = b.options
    fun update(next: Options) = vm.run { vm.repo.save(b, b.copy(options = next)) }
    Page("Einstellungen") {
        Toggle("Homeoffice als Standard", o.home) { update(o.copy(home = it)) }
        Toggle("App-Sperre", o.lock) {
            if (
                it &&
                    !activity
                        .getSystemService(android.app.KeyguardManager::class.java)!!
                        .isDeviceSecure
            )
                vm.error = "Bitte zuerst Geräte-PIN einrichten"
            else update(o.copy(lock = it))
        }
        Toggle("Schnellstempeln per Ausweis", o.quick) { update(o.copy(quick = it)) }
        Cards(activity, o, ::update)
        Toggle("Warnton", o.sound) { update(o.copy(sound = it)) }
        Toggle("Vibration", o.vibrate) { update(o.copy(vibrate = it)) }
        Permissions()
        OutlinedButton(onClick = { vm.run { activity.refresh(b, vm.clock) } }) {
            Text("Benachrichtigung wiederherstellen")
        }
        Transfers(vm, b)
        var initial by remember(o.initial) { mutableStateOf(o.initial.toString()) }
        Field("Anfangssaldo (± Min.)", initial) { initial = it }
        TextButton(onClick = { vm.run { update(o.copy(initial = initial.toInt())) } }) {
            Text("Saldo übernehmen")
        }
        if (BuildConfig.DEBUG) {
            var confirm by remember { mutableStateOf(false) }
            TextButton(onClick = { confirm = true }) { Text("3 Jahre Testdaten erzeugen") }
            if (confirm)
                Confirm("Alle Zeiteinträge durch Testdaten ersetzen?", { confirm = false }) {
                    confirm = false
                    vm.run { vm.repo.save(b, b.demo(today)) }
                }
        }
        Toggle("Stempeln bestätigen", b.rules(today).confirm) { confirm ->
            vm.run {
                vm.repo.save(
                    b,
                    // Gültige Tarifversion ändern statt jedes Mal eine neue anzulegen
                    b.copy(
                        versions =
                            b.versions +
                                (b.versions.keys.filter { it <= today.toString() }.max() to
                                    b.rules(today).copy(confirm = confirm))
                    ),
                )
            }
        }
        Text("Tarif und Gesetze", style = MaterialTheme.typography.titleLarge)
        Tariff(vm, b, today)
    }
}
