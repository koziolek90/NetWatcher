package pl.kozaps.netwatcher

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import pl.kozaps.netwatcher.notify.SystemAlertNotifier
import javax.inject.Inject

/**
 * Application: supplies WorkManager with the Hilt worker factory (on-demand initialization; the
 * default initializer is removed in the manifest) and creates the notification channel.
 */
@HiltAndroidApp
class NetWatcherApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var notifier: SystemAlertNotifier

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        notifier.ensureChannel()
    }
}
