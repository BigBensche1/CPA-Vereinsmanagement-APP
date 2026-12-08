package de.cpa.verein.feature.start

import de.cpa.verein.core.network.HealthResponse
import de.cpa.verein.core.network.VereinApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class StartViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun api(result: () -> HealthResponse) =
        object : VereinApi {
            override suspend fun health() = result()
        }

    @Test
    fun `starts in Checking and becomes Connected when the API is healthy`() =
        runTest(dispatcher) {
            val vm = StartViewModel(api { HealthResponse(ok = true, db = "up") })
            assertEquals(StartUiState.Checking, vm.state.value)
            advanceUntilIdle()
            assertEquals(StartUiState.Connected, vm.state.value)
        }

    @Test
    fun `shows Error when the API reports a problem`() =
        runTest(dispatcher) {
            val vm = StartViewModel(api { HealthResponse(ok = false, db = "down") })
            advanceUntilIdle()
            assertEquals(StartUiState.Error, vm.state.value)
        }

    @Test
    fun `shows Error when the server is unreachable and recovers on retry`() =
        runTest(dispatcher) {
            var reachable = false
            val vm =
                StartViewModel(
                    api {
                        if (!reachable) throw IOException("offline")
                        HealthResponse(ok = true, db = "up")
                    },
                )
            advanceUntilIdle()
            assertEquals(StartUiState.Error, vm.state.value)

            reachable = true
            vm.check()
            advanceUntilIdle()
            assertEquals(StartUiState.Connected, vm.state.value)
        }
}
