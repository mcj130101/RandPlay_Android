package com.mcj130101.randplayer.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.shortcuts.RollActivity
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

class DiceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiceWidget()
}

class DiceWidget : GlanceAppWidget() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun settingsRepository(): SettingsRepository
    }

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            .settingsRepository().settingsFlow.first()
        val accentColor = runCatching { Color(settings.accentColorHex.toColorInt()) }.getOrDefault(Color(0xFF3B82F6))
        val label = context.getString(R.string.widget_roll)
        val rollIntent = android.content.Intent(context, RollActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)

        provideContent {
            val wide = LocalSize.current.width >= WIDE.width
            Box(
                modifier = GlanceModifier.fillMaxSize().padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(accentColor)
                        .cornerRadius(20.dp)
                        .clickable(actionStartActivity(rollIntent)),
                    contentAlignment = Alignment.Center
                ) {
                    if (wide) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.padding(horizontal = 12.dp)) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_launcher_foreground),
                                contentDescription = label,
                                modifier = GlanceModifier.size(72.dp),
                                contentScale = ContentScale.FillBounds
                            )
                            Spacer(GlanceModifier.width(4.dp))
                            Column {
                                Text(label, style = TextStyle(color = ColorProvider(Color.White), fontSize = 16.sp, fontWeight = FontWeight.Bold))
                                Text(
                                    context.getString(R.string.widget_roll_hint),
                                    style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.8f)), fontSize = 12.sp)
                                )
                            }
                        }
                    } else {
                        Image(
                            provider = ImageProvider(R.drawable.ic_launcher_foreground),
                            contentDescription = label,
                            modifier = GlanceModifier.size(110.dp),
                            contentScale = ContentScale.FillBounds
                        )
                    }
                }
            }
        }
    }

    private companion object {
        val SMALL = DpSize(57.dp, 57.dp)
        val WIDE = DpSize(180.dp, 57.dp)
    }
}
