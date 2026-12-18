package de.arbeitszeiten

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.glance.*
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.*
import androidx.glance.text.Text
import java.time.*
import java.time.Clock

class ClockWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ClockWidget()
}

class ClockWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val b = (context.applicationContext as App).repo.load()
        val clock = Clock.systemDefaultZone()
        val today = LocalDate.now(clock)
        val r = b?.result(b.active ?: today, clock.minute())
        val active = b?.active != null
        val balance = b?.balance(today, clock.minute())
        provideContent {
            Column(
                GlanceModifier.fillMaxSize()
                    .background(
                        android.graphics.Color.WHITE.let { androidx.compose.ui.graphics.Color(it) }
                    )
                    .padding(8.dp)
            ) {
                Text(if (active) "Eingestempelt" else "Ausgestempelt")
                if (LocalSize.current.width >= 200.dp && r != null) {
                    Text("Netto ${r.net.hours()} · Saldo ${balance?.signed()}")
                    if (active) Text("Gehen um ${r.deadline?.hm()}")
                }
                Button(
                    if (active) "Ausstempeln" else "Einstempeln",
                    actionStartActivity(context.openApp(if (active) EXIT else ENTER)),
                )
            }
        }
    }
}
