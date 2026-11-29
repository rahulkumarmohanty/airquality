package com.aeronest.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.aeronest.app.MainActivity
import com.aeronest.app.R
import com.aeronest.app.ui.theme.CoralSlate
import com.aeronest.app.ui.theme.MintGreen
import androidx.compose.ui.graphics.toArgb
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(@ApplicationContext private val context: Context) {

    fun createChannels() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_SMOG, "Smog inversion alerts", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "High-priority alerts when a smog inversion spike begins" },
                NotificationChannel(CH_VENT, "Ventilation windows", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Gentle nudges when it's a good time to air out your home" },
                NotificationChannel(CH_FAMILY, "Family health", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Daily family air-safety digests" },
            ),
        )
    }

    fun notifySevere(aqi: Int, pm25: Int) = post(
        ID_SMOG, CH_SMOG, "Smog inversion building — AQI $aqi",
        "PM2.5 is $pm25 µg/m³. Keep windows closed, run a purifier and postpone outdoor exercise.",
        CoralSlate.toArgb(), NotificationCompat.PRIORITY_HIGH,
    )

    fun notifyVentilationOpen(dropPercent: Int) = post(
        ID_VENT, CH_VENT, "Safe ventilation window is open",
        "Air is clearing (PM2.5 dropped $dropPercent%). Open windows for 20 mins now.",
        MintGreen.toArgb(), NotificationCompat.PRIORITY_DEFAULT,
    )

    private fun post(id: Int, channel: String, title: String, text: String, color: Int, priority: Int) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) return
        val open = PendingIntent.getActivity(
            context, id,
            Intent(Intent.ACTION_VIEW, Uri.parse("aeronest://home"), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(color)
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }

    companion object {
        const val CH_SMOG = "smog_inversion_alerts"
        const val CH_VENT = "ventilation_windows"
        const val CH_FAMILY = "family_health"
        private const val ID_SMOG = 1001
        private const val ID_VENT = 1002
    }
}
