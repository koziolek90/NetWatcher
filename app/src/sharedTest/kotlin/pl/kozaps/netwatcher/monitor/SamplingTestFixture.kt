package pl.kozaps.netwatcher.monitor

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import pl.kozaps.netwatcher.data.db.NetWatcherDatabase
import pl.kozaps.netwatcher.data.settings.MonitorSettings
import pl.kozaps.netwatcher.data.settings.SettingsRepository
import pl.kozaps.netwatcher.monitor.domain.Clock
import pl.kozaps.netwatcher.monitor.sampling.CellularCounter
import pl.kozaps.netwatcher.monitor.sampling.CounterReading
import pl.kozaps.netwatcher.monitor.sampling.SampleProcessor
import pl.kozaps.netwatcher.monitor.sampling.SamplingScheduler
import pl.kozaps.netwatcher.notify.AlertNotifier
import pl.kozaps.netwatcher.monitor.worker.SampleWorker
import java.io.File
import java.util.UUID

class FakeClock(var now: Long = 1_700_000_000_000L) : Clock {
    override fun nowMillis() = now
    fun advanceMinutes(m: Int) { now += m * 60_000L }
}

class FakeCounter(var reading: CounterReading = CounterReading.Available(0)) : CellularCounter {
    var error: Exception? = null
    var onRead: () -> Unit = {}
    override fun read(): CounterReading { onRead(); error?.let { throw it }; return reading }
    fun set(bytes: Long) { reading = CounterReading.Available(bytes) }
}

class FakeNotifier : AlertNotifier {
    data class Call(val totalBytes: Long, val windowMinutes: Int, val wifiActive: Boolean)
    val calls = mutableListOf<Call>()
    override fun notifyHighUsage(totalBytes: Long, windowMinutes: Int, wifiActive: Boolean): Boolean {
        calls += Call(totalBytes, windowMinutes, wifiActive)
        return true
    }
}

/** Wires the real processor/scheduler/worker with fakes, an in-memory DB and a test WorkManager. */
class SamplingTestFixture {
    val context: Context = ApplicationProvider.getApplicationContext()
    val clock = FakeClock()
    val counter = FakeCounter()
    val notifier = FakeNotifier()
    var wifi = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val storeFile = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")

    val db: NetWatcherDatabase = Room.inMemoryDatabaseBuilder(context, NetWatcherDatabase::class.java).build()
    val dao = db.monitorDao()
    val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = { storeFile }))
    val processor = SampleProcessor(db, counter, { wifi }, notifier, clock)

    val workManager: WorkManager
    val scheduler: SamplingScheduler

    private val factory: WorkerFactory = object : WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
            SampleWorker(appContext, workerParameters, processor, settings, scheduler)
    }

    init {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).setWorkerFactory(factory).build(),
        )
        workManager = WorkManager.getInstance(context)
        scheduler = SamplingScheduler(workManager)
        runBlocking {
            settings.setMonitoringEnabled(true)
        }
    }

    /** Hook invoked while the processor reads the counter (i.e. mid-run). */
    var onSample: () -> Unit
        get() = counter.onRead
        set(value) { counter.onRead = value }

    fun updateSettings(block: (MonitorSettings) -> MonitorSettings) = runBlocking {
        settings.update(block(settings.current()))
    }

    /** Builds and runs one SampleWorker via work-testing's TestListenableWorkerBuilder. */
    fun runWorker(origin: String = SampleWorker.ORIGIN_CHAIN, attempt: Int = 0): ListenableWorker.Result =
        runBlocking {
            TestListenableWorkerBuilder<SampleWorker>(context)
                .setWorkerFactory(factory)
                .setInputData(workDataOf(SampleWorker.KEY_ORIGIN to origin))
                .setRunAttemptCount(attempt)
                .build()
                .doWork()
        }

    /** Drives real WorkManager execution (delays/constraints met on demand). */
    val testDriver get() = requireNotNull(WorkManagerTestInitHelper.getTestDriver(context))

    fun uniqueWork(name: String): List<WorkInfo> = workManager.getWorkInfosForUniqueWork(name).get()

    fun pending(name: String): List<WorkInfo> = uniqueWork(name).filter { !it.state.isFinished }

    fun close() {
        db.close()
        scope.cancel()
        storeFile.delete()
    }
}
