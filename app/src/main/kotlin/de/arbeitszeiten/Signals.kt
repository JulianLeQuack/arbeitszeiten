package de.arbeitszeiten

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.*
import androidx.glance.appwidget.updateAll
import androidx.work.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.*
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.*
import kotlinx.coroutines.*

@Module
@InstallIn(SingletonComponent::class)
object Dependencies {
    @Provides fun clock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    fun repository(@ApplicationContext ctx: Context, clock: Clock) = Repository(ctx, clock)
}

@HiltAndroidApp
class App : Application() {
    @Inject lateinit var repo: Repository
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

const val ENTER = "de.arbeitszeiten.enter"
const val EXIT = "de.arbeitszeiten.exit"
const val EDIT = "de.arbeitszeiten.edit"

fun Context.openApp(action: String) =
    Intent(this, MainActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

fun Context.intentFor(action: String) =
    PendingIntent.getActivity(this, 0, openApp(action), PendingIntent.FLAG_IMMUTABLE)

fun AlarmManager.exact() = Build.VERSION.SDK_INT < 31 || canScheduleExactAlarms()

class Signals : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as App
        app.scope.launch {
            try {
                val b = app.repo.load() ?: return@launch
                val clock = Clock.systemDefaultZone()
                val today = LocalDate.now(clock)
                val message =
                    when (intent.action) {
                        "0",
                        "1",
                        "2" -> if (b.active != null) intent.getStringExtra("text") else null
                        "3" -> if (b.active != null) "Noch eingestempelt · Gehzeit prüfen" else null
                        "4" -> b.vacation(today).reminder(today)
                        else -> null
                    }
                if (intent.action == "5") app.refresh(b, clock, updateOnly = true)
                else app.refresh(b, clock, message)
            } finally {
                pending.finish()
            }
        }
    }
}

@SuppressLint("MissingPermission", "ScheduleExactAlarm")
suspend fun Context.refresh(
    b: Book,
    clock: Clock,
    message: String? = null,
    updateOnly: Boolean = false,
) =
    withContext(Dispatchers.IO) {
        val now = clock.minute()
        val today = LocalDate.now(clock)
        val d = b.active ?: today
        val result = b.result(d, now)
        val open = b.day(d).open
        val action = if (open == null) ENTER else EXIT
        val mgr = getSystemService(NotificationManager::class.java)!!
        val alarms = getSystemService(AlarmManager::class.java)!!
        val channel = "warn-${b.options.sound}-${b.options.vibrate}"
        mgr.createNotificationChannel(
            NotificationChannel("status", "Zeiterfassung", NotificationManager.IMPORTANCE_LOW)
        )
        mgr.createNotificationChannel(
            NotificationChannel(channel, "Warnungen", NotificationManager.IMPORTANCE_HIGH).apply {
                if (!b.options.sound) setSound(null, null)
                enableVibration(b.options.vibrate)
            }
        )
        if (mgr.areNotificationsEnabled()) {
            val title =
                if (open == null) "Ausgestempelt"
                else "Eingestempelt seit ${open.start.time().hm()}"
            val detail =
                if (b.stale(now)) "Gehzeit vergessen · bitte prüfen"
                else
                    "Netto ${result.net.hours()} · Saldo ${b.balance(today,now).signed()}" +
                        if (open != null) " · Spätestens gehen um ${result.deadline?.hm()}" else ""
            mgr.notify(
                1,
                Notification.Builder(this@refresh, "status")
                    .setSmallIcon(R.drawable.clock)
                    .setContentTitle(title)
                    .setContentText(detail)
                    .setStyle(Notification.BigTextStyle().bigText(detail))
                    .setOnlyAlertOnce(true)
                    .setOngoing(true)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setContentIntent(intentFor("show"))
                    .addAction(
                        Notification.Action.Builder(
                                null,
                                if (open == null) "Einstempeln" else "Ausstempeln",
                                intentFor(action),
                            )
                            .build()
                    )
                    .build(),
            )
            if (message != null)
                mgr.notify(
                    2,
                    Notification.Builder(this@refresh, channel)
                        .setSmallIcon(R.drawable.clock)
                        .setContentTitle("Arbeitszeiten")
                        .setContentText(message)
                        .setContentIntent(intentFor(EDIT))
                        .setAutoCancel(true)
                        .build(),
                )
        }
        val r = b.rules(d)
        val schedule =
            result.alarms
                .mapIndexed { i, time ->
                    i to
                        (time.toInstant() to
                            when (i) {
                                0 -> "Noch ${r.early} Min. bis zur Grenze (${result.deadline?.hm()})"
                                1 -> "Noch ${r.late} Min. bis zur Grenze (${result.deadline?.hm()})"
                                else -> "${r.limit.hours()} erreicht"
                            })
                }
                .toMap()
                .toMutableMap()
        if (open != null) schedule[3] = d.atTime(23, 59).atZone(clock.zone).toInstant() to ""
        val next =
            listOf(
                    today.withDayOfYear(1).withMonth(10),
                    today.withDayOfYear(1).withMonth(12),
                    today.plusYears(1).withDayOfYear(1).withMonth(10),
                )
                .map { it.atTime(9, 0).atZone(clock.zone).toInstant() }
                .first { it > clock.instant() }
        schedule[4] = next to ""
        if (open != null) schedule[5] = clock.instant().plusSeconds(60) to ""
        for (i in (if (updateOnly) 5..5 else 0..5)) {
            val event = schedule[i]
            val pi =
                PendingIntent.getBroadcast(
                    this@refresh,
                    i,
                    Intent(this@refresh, Signals::class.java)
                        .setAction(i.toString())
                        .putExtra("text", event?.second),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            if (event == null || event.first <= clock.instant()) alarms.cancel(pi)
            else if (i == 5) alarms.set(AlarmManager.RTC, event.first.toEpochMilli(), pi)
            else if (alarms.exact())
                alarms.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    event.first.toEpochMilli(),
                    pi,
                )
            else
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.first.toEpochMilli(), pi)
        }
        TileService.requestListeningState(
            this@refresh,
            ComponentName(this@refresh, ClockTile::class.java),
        )
        ClockWidget().updateAll(this@refresh)
        if (updateOnly) return@withContext
        val component = ComponentName(this@refresh, ScanActivity::class.java)
        val status =
            if (b.options.quick) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (packageManager.getComponentEnabledSetting(component) != status)
            packageManager.setComponentEnabledSetting(
                component,
                status,
                PackageManager.DONT_KILL_APP,
            )
        val work = WorkManager.getInstance(this@refresh)
        if (b.options.weekly)
            work.enqueueUniquePeriodicWork(
                "backup",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<Weekly>(7, TimeUnit.DAYS)
                    .setInitialDelay(7, TimeUnit.DAYS)
                    .build(),
            )
        else work.cancelUniqueWork("backup")
    }

class Weekly(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork() =
        try {
            (applicationContext as App).repo.weekly()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
}

class ClockTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val app = application as App
        app.scope.launch {
            val active = app.repo.load()?.active != null
            withContext(Dispatchers.Main) {
                qsTile?.apply {
                    state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                    label = if (active) "Ausstempeln" else "Einstempeln"
                    updateTile()
                }
            }
        }
    }

    // The PendingIntent overload is unavailable before API 34.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    override fun onClick() {
        val action = if (qsTile?.state == Tile.STATE_ACTIVE) EXIT else ENTER
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(intentFor(action))
        else startActivityAndCollapse(openApp(action))
    }
}
