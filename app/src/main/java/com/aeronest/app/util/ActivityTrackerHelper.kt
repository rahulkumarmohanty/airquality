package com.aeronest.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.aeronest.app.domain.model.ActivityType
import com.aeronest.app.receiver.ActivityTransitionReceiver
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.DetectedActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Subscribes to ENTER/EXIT activity transitions from Google Play services. */
@Singleton
class ActivityTrackerHelper @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun start(): Boolean {
        if (!hasPermission()) return false
        return runCatching {
            ActivityRecognition.getClient(context).requestActivityTransitionUpdates(request(), pendingIntent()).await()
        }.isSuccess
    }

    @SuppressLint("MissingPermission")
    suspend fun stop() {
        if (!hasPermission()) return
        runCatching { ActivityRecognition.getClient(context).removeActivityTransitionUpdates(pendingIntent()).await() }
    }

    private fun request(): ActivityTransitionRequest {
        val types = listOf(
            DetectedActivity.STILL, DetectedActivity.WALKING, DetectedActivity.RUNNING,
            DetectedActivity.ON_BICYCLE, DetectedActivity.IN_VEHICLE,
        )
        val transitions = types.flatMap { type ->
            listOf(ActivityTransition.ACTIVITY_TRANSITION_ENTER, ActivityTransition.ACTIVITY_TRANSITION_EXIT).map { kind ->
                ActivityTransition.Builder().setActivityType(type).setActivityTransition(kind).build()
            }
        }
        return ActivityTransitionRequest(transitions)
    }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, ActivityTransitionReceiver::class.java).setAction(ACTION)
        // Play services fills in the result extras, so the PendingIntent must be mutable on Android 12+.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    companion object {
        const val ACTION = "com.aeronest.app.ACTIVITY_TRANSITION"

        fun toActivityType(detected: Int): ActivityType? = when (detected) {
            DetectedActivity.STILL -> ActivityType.STILL_INDOOR
            DetectedActivity.WALKING -> ActivityType.WALKING
            DetectedActivity.RUNNING -> ActivityType.RUNNING
            DetectedActivity.ON_BICYCLE -> ActivityType.ON_BICYCLE
            DetectedActivity.IN_VEHICLE -> ActivityType.IN_VEHICLE
            else -> null
        }
    }
}
