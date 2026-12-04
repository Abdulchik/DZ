package com.namaz.app.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.namaz.app.MainActivity
import com.namaz.app.NamazApp
import com.namaz.app.domain.RuFormat
import com.namaz.app.domain.UpcomingPrayer
import java.time.LocalDate
import java.time.LocalDateTime

/** Виджет рабочего стола: ближайший намаз и его время. Обновляется после каждого срабатывания будильника. */
class NextPrayerWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as NamazApp).container.scheduleRepository
        val next = repo.nextPrayer(LocalDateTime.now())
        provideContent {
            GlanceTheme { Content(next) }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Content(next: UpcomingPrayer?) {
        Column(
            modifier = GlanceModifier.fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Ближайший намаз", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
            if (next == null) {
                Text("Нет расписания", style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp))
            } else {
                Text(
                    "${next.prayer.ru}  ${RuFormat.time(next.at.toLocalTime())}",
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                )
                val day = if (next.at.toLocalDate() == LocalDate.now()) "сегодня" else "завтра"
                Text(day, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
            }
        }
    }

    companion object {
        suspend fun refresh(context: Context) = NextPrayerWidget().updateAll(context)
    }
}

class NextPrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextPrayerWidget()
}
