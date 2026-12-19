package pl.kozaps.netwatcher.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.work.WorkManager
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import pl.kozaps.netwatcher.data.db.MonitorDao
import pl.kozaps.netwatcher.data.db.NetWatcherDatabase
import pl.kozaps.netwatcher.monitor.domain.Clock
import pl.kozaps.netwatcher.monitor.sampling.CellularCounter
import pl.kozaps.netwatcher.monitor.sampling.ConnectivityWifiStateProvider
import pl.kozaps.netwatcher.monitor.sampling.TrafficStatsCellularCounter
import pl.kozaps.netwatcher.monitor.sampling.WifiStateProvider
import pl.kozaps.netwatcher.notify.AlertNotifier
import pl.kozaps.netwatcher.notify.SystemAlertNotifier
import javax.inject.Singleton

/** Provides singletons that need construction logic. */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): NetWatcherDatabase =
        Room.databaseBuilder(context, NetWatcherDatabase::class.java, NetWatcherDatabase.NAME).build()

    @Provides
    fun monitorDao(db: NetWatcherDatabase): MonitorDao = db.monitorDao()

    @Provides @Singleton
    fun settingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("settings") })

    @Provides @Singleton
    fun workManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)

    @Provides
    fun clock(): Clock = Clock.System
}

/** Binds interfaces to their Android implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun cellularCounter(impl: TrafficStatsCellularCounter): CellularCounter
    @Binds abstract fun wifiState(impl: ConnectivityWifiStateProvider): WifiStateProvider
    @Binds abstract fun alertNotifier(impl: SystemAlertNotifier): AlertNotifier
}
