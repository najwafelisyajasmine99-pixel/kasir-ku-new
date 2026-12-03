package com.example

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.sync.SyncCoordinator
import com.example.sync.SyncNotificationHelper

class KasirApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        SyncNotificationHelper.ensureChannel(applicationContext)
        SyncCoordinator.ensurePeriodicBackgroundSync(applicationContext)

        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    SyncCoordinator.onAppForeground(applicationContext)
                }

                override fun onStop(owner: LifecycleOwner) {
                    SyncCoordinator.onAppBackground(applicationContext)
                }
            }
        )
    }

    companion object {
        @Volatile
        var isActiveProcessDemoSession: Boolean = false
    }
}
