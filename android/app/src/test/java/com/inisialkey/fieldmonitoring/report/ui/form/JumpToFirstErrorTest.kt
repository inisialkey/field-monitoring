package com.inisialkey.fieldmonitoring.report.ui.form

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import com.inisialkey.fieldmonitoring.report.domain.ReportField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class JumpToFirstErrorTest {

    @get:Rule
    val compose = createComposeRule()

    private val restoration by lazy { StateRestorationTester(compose) }
    private var submitAttempt by mutableIntStateOf(0)
    private var errors by mutableStateOf(emptySet<ReportField>())
    private val jumps = mutableListOf<ReportField>()

    private fun show() = restoration.setContent { JumpToFirstError(submitAttempt, errors) { jumps += it } }

    private fun submit(failing: Set<ReportField>) {
        errors = failing
        submitAttempt++
        compose.waitForIdle()
    }

    @Test
    fun `does not jump when the form first opens`() {
        submitAttempt = 3
        errors = setOf(ReportField.PHOTOS)
        show()
        compose.waitForIdle()

        assertEquals(emptyList<ReportField>(), jumps)
    }

    @Test
    fun `jumps to the first error after each failed submit`() {
        show()

        submit(linkedSetOf(ReportField.PHOTOS, ReportField.TITLE))
        submit(linkedSetOf(ReportField.TITLE))

        assertEquals(listOf(ReportField.PHOTOS, ReportField.TITLE), jumps)
    }

    @Test
    fun `does not jump again when the screen is recreated`() {
        show()
        submit(setOf(ReportField.CATEGORY))

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertEquals(listOf(ReportField.CATEGORY), jumps)
    }

    @Test
    fun `jumps after a submit that follows a recreation`() {
        show()
        submit(setOf(ReportField.CATEGORY))
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        submit(setOf(ReportField.DESCRIPTION))

        assertEquals(listOf(ReportField.CATEGORY, ReportField.DESCRIPTION), jumps)
    }

    @Test
    fun `does not jump when the new attempt has no errors`() {
        show()

        submit(emptySet())

        assertEquals(emptyList<ReportField>(), jumps)
    }
}
