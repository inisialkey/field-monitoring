package com.inisialkey.fieldmonitoring.auth.ui

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import com.inisialkey.fieldmonitoring.R
import com.inisialkey.fieldmonitoring.auth.data.AuthRepository
import com.inisialkey.fieldmonitoring.auth.data.SessionStore
import com.inisialkey.fieldmonitoring.core.ConnectivityMonitor
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val auth = mockk<AuthRepository>()
    private val sessionStore = mockk<SessionStore> { every { session } returns MutableStateFlow(null) }
    private val connectivity = mockk<ConnectivityMonitor> { every { isOnline } returns MutableStateFlow(true) }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun httpError(code: Int, retryAfter: String? = null): HttpException {
        val raw = okhttp3.Response.Builder()
            .code(code)
            .message("Error")
            .protocol(Protocol.HTTP_1_1)
            .request(Request.Builder().url("http://localhost/api/v1/auth/login").build())
            .apply { retryAfter?.let { header("Retry-After", it) } }
            .build()
        return HttpException(Response.error<Any>("{}".toResponseBody(), raw))
    }

    private fun signInFailingWith(error: HttpException): LoginUiState {
        coEvery { auth.login("rina", "wrong") } throws error
        val viewModel = LoginViewModel(auth, sessionStore, connectivity)
        viewModel.username.setTextAndPlaceCursorAtEnd("rina")
        viewModel.password.setTextAndPlaceCursorAtEnd("wrong")
        viewModel.signIn()
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel.state.value
    }

    @Test
    fun `a lockout shows the wait in whole minutes`() = runTest(dispatcher) {
        val state = signInFailingWith(httpError(429, retryAfter = "900"))
        assertEquals(R.string.login_too_many_attempts, state.error)
        assertEquals("15", state.errorArg)
        assertEquals(false, state.loading)
    }

    @Test
    fun `a lockout with part of a minute left rounds up`() = runTest(dispatcher) {
        val state = signInFailingWith(httpError(429, retryAfter = "61"))
        assertEquals(R.string.login_too_many_attempts, state.error)
        assertEquals("2", state.errorArg)
    }

    @Test
    fun `a huge Retry-After does not overflow into a negative wait`() = runTest(dispatcher) {
        val state = signInFailingWith(httpError(429, retryAfter = Long.MAX_VALUE.toString()))
        assertEquals(R.string.login_too_many_attempts, state.error)
        assertEquals((Long.MAX_VALUE / 60 + 1).toString(), state.errorArg)
    }

    @Test
    fun `a lockout without a usable Retry-After asks to try again later`() = runTest(dispatcher) {
        assertEquals(R.string.login_too_many_attempts_later, signInFailingWith(httpError(429)).error)
        assertEquals(R.string.login_too_many_attempts_later, signInFailingWith(httpError(429, retryAfter = "soon")).error)
    }

    @Test
    fun `a wrong password still says the credentials are wrong`() = runTest(dispatcher) {
        assertEquals(R.string.login_invalid_credentials, signInFailingWith(httpError(401)).error)
    }
}
