package com.inisialkey.fieldmonitoring.report.ui.form

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import com.inisialkey.fieldmonitoring.ReportForm
import com.inisialkey.fieldmonitoring.auth.data.SessionStore
import com.inisialkey.fieldmonitoring.core.ConnectivityMonitor
import com.inisialkey.fieldmonitoring.core.UserMessages
import com.inisialkey.fieldmonitoring.report.data.ReportRepository
import com.inisialkey.fieldmonitoring.report.domain.Category
import com.inisialkey.fieldmonitoring.report.domain.Photo
import com.inisialkey.fieldmonitoring.report.domain.Report
import com.inisialkey.fieldmonitoring.report.domain.SyncState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.time.Instant
import java.util.TimeZone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReportFormViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val reports = mockk<ReportRepository>(relaxed = true)
    private val importing = CompletableDeferred<Photo?>()
    private val deviceZone = TimeZone.getDefault()

    private val draft = Report(
        id = "r1",
        ownerId = "",
        title = "Penanaman mangrove",
        category = Category.MANGROVE,
        description = "Bibit sudah ditanam",
        incidentAt = Instant.EPOCH,
        incidentOffsetMinutes = 420,
        location = null,
        locationNote = "Blok B",
        syncState = SyncState.DRAFT,
        lastError = null,
        createdAt = Instant.EPOCH,
        receivedAt = null,
        photos = listOf(Photo("p1", "/photos/p1.jpg", uploaded = false)),
        evaluation = null,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
        mockkStatic("androidx.navigation.SavedStateHandleKt")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        TimeZone.setDefault(deviceZone)
        unmockkAll()
    }

    private fun viewModel(existing: Report = draft): ReportFormViewModel {
        coEvery { reports.getReport("r1", any()) } returns existing
        coEvery { reports.addPhoto(any(), any()) } coAnswers { importing.await() }
        val handle = SavedStateHandle()
        every { handle.toRoute(ReportForm::class, any()) } returns ReportForm("r1")
        val sessionStore = mockk<SessionStore> { every { session } returns MutableStateFlow(null) }
        val connectivity = mockk<ConnectivityMonitor> { every { isOnline } returns MutableStateFlow(false) }
        return ReportFormViewModel(
            savedStateHandle = handle,
            sessionStore = sessionStore,
            reports = reports,
            photos = mockk(relaxed = true),
            locationProvider = mockk(relaxed = true),
            placeNames = mockk(relaxed = true),
            connectivity = connectivity,
            userMessages = UserMessages(),
            appScope = CoroutineScope(dispatcher),
        )
    }

    @Test
    fun `does not submit while a photo is still being processed`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onPhotoPicked(mockk<Uri>())
        advanceUntilIdle()
        assertTrue(vm.state.value.processingPhoto)

        vm.onSubmitClick()
        vm.onSubmitConfirmed()
        advanceUntilIdle()

        assertFalse(vm.state.value.confirmingSubmit)
        coVerify(exactly = 0) { reports.submit(any()) }
    }

    @Test
    fun `submits once the photo has been processed`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onPhotoPicked(mockk<Uri>())
        importing.complete(Photo("p2", "/photos/p2.jpg", uploaded = false))
        advanceUntilIdle()
        assertFalse(vm.state.value.processingPhoto)

        vm.onSubmitClick()
        assertTrue(vm.state.value.confirmingSubmit)
        vm.onSubmitConfirmed()
        advanceUntilIdle()

        coVerify(exactly = 1) { reports.submit(match { it.photos.map(Photo::id) == listOf("p1", "p2") }) }
    }

    @Test
    fun `keeps the draft offset when the incident time is edited in another zone`() = runTest(dispatcher) {
        val vm = viewModel(draft.copy(incidentOffsetMinutes = 480))
        advanceUntilIdle()
        val edited = Instant.parse("2026-11-29T02:00:00Z")

        vm.onIncidentTimeChange(edited)
        advanceUntilIdle()

        assertEquals(edited, vm.state.value.report.incidentAt)
        assertEquals(480, vm.state.value.report.incidentOffsetMinutes)
        coVerify { reports.saveDraft(match { it.incidentAt == edited && it.incidentOffsetMinutes == 480 }) }
    }
}
