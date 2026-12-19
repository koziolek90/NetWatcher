package pl.kozaps.netwatcher.monitor

import pl.kozaps.netwatcher.data.db.MonitorDao
import pl.kozaps.netwatcher.data.settings.SettingsRepository
import pl.kozaps.netwatcher.monitor.sampling.SampleProcessor
import pl.kozaps.netwatcher.monitor.sampling.SamplingScheduler
import javax.inject.Inject
import javax.inject.Singleton

/** Starts/stops monitoring and re-applies settings. Used by the UI layer. */
@Singleton
class MonitoringController @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val dao: MonitorDao,
    private val processor: SampleProcessor,
    private val scheduler: SamplingScheduler,
) {
    /**
     * Enables monitoring: resets the counter baseline (so traffic from while monitoring was off is
     * not attributed to the first window), stores a fresh baseline and schedules the chain and
     * safety net.
     */
    suspend fun start() {
        settingsRepository.setMonitoringEnabled(true)
        val settings = settingsRepository.current()
        dao.clearState()
        runCatching { processor.sample(settings) }
        scheduler.start(settings)
    }

    /** Disables monitoring and cancels all sampling work. */
    suspend fun stop() {
        settingsRepository.setMonitoringEnabled(false)
        scheduler.stop()
    }

    /** Reschedules with the current settings if monitoring is on (after a settings change). */
    suspend fun applySettings() {
        val settings = settingsRepository.current()
        if (settings.monitoringEnabled) scheduler.restart(settings)
    }
}
