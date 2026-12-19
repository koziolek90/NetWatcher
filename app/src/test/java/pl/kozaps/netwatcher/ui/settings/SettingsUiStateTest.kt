package pl.kozaps.netwatcher.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsUiStateTest {
    private val valid = SettingsUiState(loaded = true, thresholdText = "50", windowText = "10", intervalText = "5")

    @Test fun validFormCanSave() {
        assertTrue(valid.canSave)
        assertFalse(valid.showBatteryWarning)
    }

    @Test fun thresholdMustBePositive() {
        assertEquals(FieldError.NOT_POSITIVE, valid.copy(thresholdText = "0").thresholdError)
        assertEquals(FieldError.NOT_POSITIVE, valid.copy(thresholdText = "").thresholdError)
        assertFalse(valid.copy(thresholdText = "0").canSave)
    }

    @Test fun intervalMinimumAndBatteryWarning() {
        assertEquals(FieldError.BELOW_MIN_INTERVAL, valid.copy(intervalText = "0").intervalError)
        val one = valid.copy(intervalText = "1")
        assertNull(one.intervalError)
        assertTrue(one.showBatteryWarning)
        assertFalse(valid.copy(intervalText = "0").showBatteryWarning)
    }

    @Test fun notLoadedCannotSave() = assertFalse(valid.copy(loaded = false).canSave)
}
