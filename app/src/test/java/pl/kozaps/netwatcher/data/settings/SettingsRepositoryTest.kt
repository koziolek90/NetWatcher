package pl.kozaps.netwatcher.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun defaultsThenUpdatesAreClamped() = runTest(UnconfinedTestDispatcher()) {
        val store = PreferenceDataStoreFactory.create(
            scope = TestScope(UnconfinedTestDispatcher(testScheduler)).backgroundScope,
            produceFile = { File(tmp.root, "settings.preferences_pb") },
        )
        val repo = SettingsRepository(store)
        repo.settings.test {
            assertEquals(MonitorSettings(), awaitItem())
            repo.update(MonitorSettings(thresholdMb = 0, windowMinutes = 0, intervalMinutes = 0, notificationsEnabled = false))
            val s = awaitItem()
            assertEquals(1, s.thresholdMb)
            assertEquals(1, s.windowMinutes)
            assertEquals(1, s.intervalMinutes)
            assertEquals(false, s.notificationsEnabled)
            repo.setMonitoringEnabled(true)
            assertEquals(true, awaitItem().monitoringEnabled)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
