package com.aeronest.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.aeronest.app.MainActivity
import com.aeronest.app.data.repository.AirQualityRepository
import com.aeronest.app.domain.model.RiskLevel
import com.aeronest.app.domain.usecase.CalculateVentilationWindowUseCase
import com.aeronest.app.ui.theme.DeepSlate
import com.aeronest.app.ui.theme.accent
import com.aeronest.app.ui.theme.tint
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun airQualityRepository(): AirQualityRepository
    fun ventilationUseCase(): CalculateVentilationWindowUseCase
}

private data class WidgetState(val aqi: Int?, val risk: RiskLevel, val place: String, val nextWindow: String)

class AeroNestWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val ep = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
        val forecast = runCatching { ep.airQualityRepository().cachedForecast() }.getOrNull()
        val state = if (forecast == null) {
            WidgetState(null, RiskLevel.SAFE, "AeroNest", "Open the app to load air data")
        } else {
            val v = ep.ventilationUseCase()(forecast.hourly)
            WidgetState(
                forecast.current.usAqi, forecast.current.risk, forecast.locationName,
                if (v.isOpenNow) "Open now: ${v.safeLabel}" else "Next: ${v.safeLabel}",
            )
        }
        provideContent { Content(context, state) }
    }

    @androidx.compose.runtime.Composable
    private fun Content(context: Context, s: WidgetState) {
        val open = actionStartActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("aeronest://home"), context, MainActivity::class.java),
        )
        Column(
            modifier = GlanceModifier.fillMaxSize().background(ColorProvider(s.risk.tint())).cornerRadius(20.dp)
                .padding(14.dp).clickable(open),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.aqi?.toString() ?: "--",
                    style = TextStyle(color = ColorProvider(DeepSlate), fontSize = 36.sp, fontWeight = FontWeight.Bold),
                )
                Spacer(GlanceModifier.width(10.dp))
                Box(
                    modifier = GlanceModifier.background(ColorProvider(s.risk.accent())).cornerRadius(12.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        s.risk.label,
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }
            Text(s.place, style = TextStyle(color = ColorProvider(DeepSlate), fontSize = 12.sp))
            Spacer(GlanceModifier.width(4.dp))
            Text(
                "🌬 ${s.nextWindow}",
                style = TextStyle(color = ColorProvider(DeepSlate), fontSize = 14.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}
