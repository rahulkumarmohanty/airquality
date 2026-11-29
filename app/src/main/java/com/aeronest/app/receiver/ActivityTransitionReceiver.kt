package com.aeronest.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aeronest.app.data.repository.BreathBudgetRepository
import com.aeronest.app.util.ActivityTrackerHelper
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionResult
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Receives activity transitions and rolls the exposure log over to the newly entered activity. */
class ActivityTransitionReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps { fun breathBudgetRepository(): BreathBudgetRepository }

    override fun onReceive(context: Context, intent: Intent) {
        if (!ActivityTransitionResult.hasResult(intent)) return
        val result = ActivityTransitionResult.extractResult(intent) ?: return
        val entered = result.transitionEvents
            .filter { it.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER }
            .maxByOrNull { it.elapsedRealTimeNanos }
            ?.let { ActivityTrackerHelper.toActivityType(it.activityType) } ?: return

        val repository = EntryPointAccessors.fromApplication(context.applicationContext, Deps::class.java).breathBudgetRepository()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                repository.onActivityChange(entered)
            } finally {
                pending.finish()
            }
        }
    }
}
