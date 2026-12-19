package pl.kozaps.netwatcher.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** In-memory Room tests. Runs on the JVM (Robolectric) and on device (connectedAndroidTest). */
@RunWith(AndroidJUnit4::class)
class MonitorDaoTest {
    private lateinit var db: NetWatcherDatabase
    private lateinit var dao: MonitorDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NetWatcherDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = db.monitorDao()
    }

    @After fun tearDown() = db.close()

    @Test fun insertAndReadSamples() = runTest {
        dao.insertSample(SampleEntity(timestampMillis = 1_000, deltaRxTxBytes = 10, wifiActive = false))
        dao.insertSample(SampleEntity(timestampMillis = 2_000, deltaRxTxBytes = 20, wifiActive = true))
        val all = dao.samplesAfter(0)
        assertEquals(listOf(10L, 20L), all.map { it.deltaRxTxBytes })
        assertEquals(true, all[1].wifiActive)
        assertEquals(2, dao.sampleCount())
    }

    @Test fun windowQueryIsExclusiveOfStartAndSorted() = runTest {
        dao.insertSample(SampleEntity(timestampMillis = 5_000, deltaRxTxBytes = 3, wifiActive = false))
        dao.insertSample(SampleEntity(timestampMillis = 1_000, deltaRxTxBytes = 1, wifiActive = false))
        dao.insertSample(SampleEntity(timestampMillis = 3_000, deltaRxTxBytes = 2, wifiActive = false))
        val inWindow = dao.samplesAfter(1_000)
        assertEquals(listOf(3_000L, 5_000L), inWindow.map { it.timestampMillis })
    }

    @Test fun retentionDeletesOnlyOldRows() = runTest {
        val day = 24 * 60 * 60 * 1000L
        val now = 30 * day
        val cutoff = now - 7 * day
        dao.insertSample(SampleEntity(timestampMillis = cutoff - 1, deltaRxTxBytes = 1, wifiActive = false))
        dao.insertSample(SampleEntity(timestampMillis = cutoff, deltaRxTxBytes = 2, wifiActive = false))
        dao.insertSample(SampleEntity(timestampMillis = now, deltaRxTxBytes = 3, wifiActive = false))
        dao.insertAlert(AlertEntity(timestampMillis = cutoff - 1, totalBytes = 1, windowMinutes = 10, wifiActive = false))
        dao.insertAlert(AlertEntity(timestampMillis = now, totalBytes = 2, windowMinutes = 10, wifiActive = true))

        assertEquals(1, dao.deleteSamplesOlderThan(cutoff))
        assertEquals(1, dao.deleteAlertsOlderThan(cutoff))
        assertEquals(listOf(2L, 3L), dao.samplesAfter(0).map { it.deltaRxTxBytes })
        assertEquals(listOf(2L), dao.observeAlerts().first().map { it.totalBytes })
    }

    @Test fun latestAlertAndState() = runTest {
        assertNull(dao.latestAlert())
        dao.insertAlert(AlertEntity(timestampMillis = 10, totalBytes = 1, windowMinutes = 10, wifiActive = false))
        dao.insertAlert(AlertEntity(timestampMillis = 20, totalBytes = 2, windowMinutes = 10, wifiActive = false))
        assertEquals(20L, dao.latestAlert()?.timestampMillis)
        assertEquals(20L, dao.observeLatestAlert().first()?.timestampMillis)

        assertNull(dao.state())
        val state = MonitorStateEntity(
            lastCounterBytes = 100, lastSampleMillis = 5, lastWindowTotalBytes = 0,
            lastCleanupMillis = 0, counterAvailable = true,
        )
        dao.upsertState(state)
        dao.upsertState(state.copy(lastCounterBytes = 200))
        assertEquals(200L, dao.state()?.lastCounterBytes)
        dao.clearState()
        assertNull(dao.observeState().first())
    }
}
