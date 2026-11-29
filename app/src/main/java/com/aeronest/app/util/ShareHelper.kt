package com.aeronest.app.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.aeronest.app.domain.model.AirQualityForecast
import com.aeronest.app.domain.model.DailyBrief
import com.aeronest.app.domain.usecase.VentilationResult
import kotlin.math.roundToInt

object ShareHelper {

    fun buildDigest(f: AirQualityForecast, v: VentilationResult, brief: DailyBrief?): String = buildString {
        appendLine("🌿 AeroNest family air digest — ${f.locationName}")
        appendLine("AQI ${f.current.usAqi} · PM2.5 ${f.current.pm25.roundToInt()} µg/m³ · ${f.current.risk.label}")
        appendLine("⚠️ Peak pollution: ${v.inversionLabel}")
        appendLine("✅ Best time to open windows & run errands: ${v.safeLabel}")
        brief?.personaCards?.forEach { appendLine("• ${it.personaName}: ${it.headline}") }
        append("Stay safe, breathe easy!")
    }

    /** Opens the system share sheet (WhatsApp, SMS, etc. all appear as targets). */
    fun share(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Share to family").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Targets WhatsApp directly, falling back to the generic share sheet when it isn't installed. */
    fun shareToWhatsApp(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.whatsapp")
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try { context.startActivity(send) } catch (_: ActivityNotFoundException) { share(context, text) }
    }
}
