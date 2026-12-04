package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.accessibility.AirplaneAccessibilityService
import com.example.engine.AttemptLogEntry
import com.example.engine.AttemptOutcome
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read string from context matches IP Hunter`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("IP Hunter", appName)
    }

    @Test
    fun `attempt log formatting matches specification`() {
        val noMatch = AttemptLogEntry(
            attemptNumber = 37,
            ip = "100.120.14.8",
            outcome = AttemptOutcome.NO_MATCH,
            detail = "Pattern 100.120.*.250",
        )
        assertEquals("#37 100.120.14.8 - no match", noMatch.formatLine())

        val matched = AttemptLogEntry(
            attemptNumber = 38,
            ip = "100.120.42.250",
            outcome = AttemptOutcome.MATCHED,
            detail = "Pattern 100.120.*.250",
        )
        assertEquals("#38 100.120.42.250 - MATCH!", matched.formatLine())
    }

    @Test
    fun `custom tile label override is prioritized before defaults`() {
        val labels = AirplaneAccessibilityService.buildCandidateLabels("My Flight Switch")
        assertEquals("My Flight Switch", labels.first())
        assertEquals(7, labels.size)
        assertEquals(4_000L, com.example.data.HuntSettings.MIN_CYCLE_TOTAL_MS)
    }
}
