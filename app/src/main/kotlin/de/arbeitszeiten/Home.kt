package de.arbeitszeiten

import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.*
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.*
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

val german =
    DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.GERMANY)
        .withResolverStyle(java.time.format.ResolverStyle.STRICT)

fun LocalDate.de() = format(german)

val green = Color(0xFF218360)
val amber = Color(0xFFC36A10)

@Composable
fun Page(title: String, body: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        body()
    }
}

@Composable
fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { change(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked, change, Modifier.semantics { contentDescription = label })
    }
}

@Composable
fun Field(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) })
}

@Composable
fun Confirm(title: String, close: () -> Unit, text: String? = null, yes: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = {
            Button(onClick = yes) { Text("Bestätigen") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Abbrechen") } },
    )
}

@Composable
fun Root(activity: MainActivity, vm: Model = viewModel()) {
    val book by vm.repo.book.collectAsState()
    val b = book
    var screen by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<LocalDate?>(null) }
    var home by remember(b?.options?.home) { mutableStateOf(b?.options?.home ?: false) }
    var now by remember { mutableStateOf(vm.clock.minute()) }
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumed++
        onPauseOrDispose {}
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = vm.clock.minute()
            delay(1000)
        }
    }
    val today = now.time().toLocalDate()
    if (vm.error.isNotEmpty())
        AlertDialog(
            onDismissRequest = { vm.error = "" },
            text = { Text(vm.error) },
            confirmButton = { TextButton(onClick = { vm.error = "" }) { Text("Schließen") } },
        )
    if (!vm.loaded) {
        CircularProgressIndicator()
        return
    }
    if (b == null) {
        Box(Modifier.safeDrawingPadding()) { Setup(activity, vm) }
        return
    }
    LaunchedEffect(b, resumed) { vm.run { activity.refresh(b, vm.clock) } }
    val active = b.active
    val forgot =
        active != null && (b.stale(now) || active < today || now.time().hm() == "23:59")
    var dismissed by remember(active) { mutableStateOf(false) }
    val req = activity.request
    if (req != null && req.first in listOf(ENTER, EXIT)) {
        val mismatch = (req.first == ENTER) != (active == null)
        if (forgot && (mismatch || b.stale(now))) {
            // Zuerst die Gehzeit klären, dann kann gestempelt werden. Nie still verwerfen.
            LaunchedEffect(req) {
                dismissed = false
                activity.request = null
            }
        } else if (mismatch) {
            LaunchedEffect(req) {
                activity.request = null
                vm.error =
                    if (req.first == ENTER) "Bereits eingestempelt" else "Nicht eingestempelt"
            }
            return
        } else {
            fun complete(method: String?) {
                activity.request = null
                if (method != null) vm.stamp(b, req.second, method, home)
            }
            if (!b.rules(today).confirm) LaunchedEffect(req) { complete("Ohne") }
            else Box(Modifier.safeDrawingPadding()) { Authenticate(activity, b, ::complete) }
            return
        }
    }
    if (activity.locked && b.options.lock) {
        Box(Modifier.safeDrawingPadding()) {
            Authenticate(activity, null) {
                if (it == null) activity.finish() else activity.locked = false
            }
        }
        return
    }
    LaunchedEffect(req) {
        if (req?.first == EDIT) {
            editing = b.active ?: today
            activity.request = null
        }
    }
    if (!dismissed && forgot && active != null && editing == null) {
        val open = b.day(active).open
        val proposal =
            b.result(active, now).finish?.let {
                // Nie in der Zukunft, sonst lehnt die Prüfung den Eintrag ab
                if (it.isAfter(now.time())) now.time() else it
            }
        Confirm(
            "Gehzeit vergessen? Vorschlag ${proposal?.hm()}",
            { dismissed = true },
            "Eingestempelt seit ${open?.start?.time()?.hm()}. Der Tag wird mit dieser Gehzeit abgeschlossen und zur Kontrolle geöffnet.",
        ) {
            dismissed = true
            if (open != null && proposal != null)
                vm.run {
                    val v = b.day(active)
                    val next =
                        b.edit(
                            active,
                            v.copy(
                                pairs =
                                    v.pairs.dropLast(1) +
                                        open.copy(end = proposal.toString(), exitVia = "Manuell")
                            ),
                            now,
                        )
                    vm.repo.save(b, next)
                    editing = active
                }
        }
    }
    val titles = listOf("Heute", "Kalender", "Auswertung", "Einstellungen")
    val density = androidx.compose.ui.platform.LocalDensity.current
    Scaffold(
        bottomBar = {
            Column {
                vm.undo
                    ?.takeIf { it.second == b }
                    ?.let { token ->
                        Button(
                            onClick = {
                                vm.run {
                                    vm.repo.save(b, token.first)
                                    vm.undo = null
                                }
                            }
                        ) {
                            Text("Rückgängig")
                        }
                    }
                if (editing == null)
                    Surface(tonalElevation = 4.dp) {
                        // Beschriftung bleibt einzeilig und vollständig sichtbar, auch bei 200 % Schrift
                        Row(Modifier.fillMaxWidth()) {
                            titles.forEachIndexed { i, title ->
                                TextButton(
                                    onClick = { screen = i },
                                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                                    contentPadding = PaddingValues(horizontal = 2.dp),
                                ) {
                                  CompositionLocalProvider(
                                    androidx.compose.ui.platform.LocalDensity provides
                                        androidx.compose.ui.unit.Density(density.density, 1f)
                                  ) {
                                    Text(
                                        title,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontSize = 12.sp,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                        color =
                                            if (screen == i) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                  }
                                }
                            }
                        }
                    }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            val date = editing
            if (date != null) {
                BackHandler { editing = null }
                Editor(b, date, now, { editing = null }) { next ->
                    vm.run {
                        vm.repo.save(b, next)
                        editing = null
                        val warnings = next.result(date, now).warnings
                        if (warnings.isNotEmpty()) vm.error = warnings.joinToString("\n")
                    }
                }
            } else
                key(screen) {
                    when (screen) {
                        0 ->
                            Today(b, now, home, { home = it }, { editing = it }) {
                                activity.request =
                                    (if (active == null) ENTER else EXIT) to
                                        Clock.fixed(vm.clock.instant(), vm.clock.zone)
                            }
                        1 ->
                            CalendarPage(b, today, now, { editing = it }) {
                                vm.run { vm.repo.save(b, it) }
                            }
                        2 -> Reports(b, now)
                        else -> Preferences(activity, vm, b, today)
                    }
                }
        }
    }
}

@Composable
fun Permissions() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose {}
    }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    key(tick) {
        if (!ctx.getSystemService(NotificationManager::class.java)!!.areNotificationsEnabled()) {
            Text("Benachrichtigungen fehlen. Ohne sie gibt es keine Stempelbuttons und Warnungen.")
            if (Build.VERSION.SDK_INT >= 33)
                Button(onClick = { ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text("Benachrichtigungen erlauben")
                }
            TextButton(
                onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    )
                }
            ) {
                Text("Benachrichtigungen einstellen")
            }
        }
        if (
            Build.VERSION.SDK_INT >= 31 && !ctx.getSystemService(AlarmManager::class.java)!!.exact()
        ) {
            Text("Warnungen können sich verspäten")
            TextButton(
                onClick = {
                    ctx.startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + ctx.packageName),
                        )
                    )
                }
            ) {
                Text("Exakte Alarme erlauben")
            }
        }
    }
}

@Composable
fun Today(
    b: Book,
    now: String,
    home: Boolean,
    setHome: (Boolean) -> Unit,
    edit: (LocalDate) -> Unit,
    tap: () -> Unit,
) {
    val today = now.time().toLocalDate()
    val d = b.active ?: today
    val r = b.result(d, now)
    val balance = remember(b, now) { b.balance(today, now) }
    val rules = b.rules(d)
    val leave = b.vacation(today)
    Page("Heute") {
        Text(d.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)))
        val track = MaterialTheme.colorScheme.surfaceVariant
        val primary = MaterialTheme.colorScheme.primary
        val elapsed =
            b.day(d).pairs.firstOrNull()?.let {
                minutes(it.start, b.day(d).pairs.last().end ?: now)
            } ?: 0
        Box(
            Modifier.size(208.dp).align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                drawCircle(track, style = Stroke(5.dp.toPx()))
                drawArc(
                    if (elapsed >= rules.limit) Color.Red else amber,
                    -90f,
                    360f * (elapsed.toFloat() / rules.limit).coerceIn(0f, 1f),
                    false,
                    style = Stroke(5.dp.toPx()),
                )
            }
            Canvas(Modifier.fillMaxSize().padding(24.dp)) {
                drawCircle(track, style = Stroke(14.dp.toPx()))
                drawArc(
                    if (r.net >= r.target) green else primary,
                    -90f,
                    360f * (r.net.toFloat() / maxOf(1, r.target)).coerceIn(0f, 1f),
                    false,
                    style = Stroke(14.dp.toPx()),
                )
            }
            Text(r.net.hours(), style = MaterialTheme.typography.headlineLarge)
        }
        Text("Anwesenheit seit Ankunft ${elapsed.hours()} · Grenze ${rules.limit.hours()}")
        Text("Netto ${r.net.hours()} von ${r.target.hours()} · Pause ${r.pause.hours()}")
        if (b.active == null) Toggle("Homeoffice", home, setHome)
        else Text("Seit ${b.day(d).open?.start?.time()?.hm()} · ${b.day(d).location}")
        Button(tap, Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
            Text(if (b.active == null) "Einstempeln" else "Ausstempeln")
        }
        for (text in
            r.warnings + listOfNotNull(rules.balanceWarning(balance), leave.reminder(today))) Text(
            text,
            color = MaterialTheme.colorScheme.error,
        )
        listOf(
                "Soll erreicht um ${r.finish?.hm() ?: "–"}",
                "Spätestens gehen um ${r.deadline?.hm() ?: "–"}",
                "Gleitzeitsaldo ${balance.signed()}",
                "Resturlaub ${leave.left.daysText()}",
            )
            .forEach {
                Card(Modifier.fillMaxWidth()) {
                    Text(it, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
        OutlinedButton(onClick = { edit(d) }) { Text("Tag bearbeiten") }
        Permissions()
    }
}

fun Double.daysText() = "%.1f".format(Locale.GERMANY, this)
