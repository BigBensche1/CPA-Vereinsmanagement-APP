package de.cpa.verein.feature.legal

import de.cpa.verein.R
import de.cpa.verein.core.network.AcceptTermsRequest
import de.cpa.verein.core.network.AcceptTermsResponse
import de.cpa.verein.core.network.LegalApi
import de.cpa.verein.core.network.LegalDocumentDto
import de.cpa.verein.core.network.LegalOverviewDto
import de.cpa.verein.core.network.LegalStatsDto
import de.cpa.verein.core.network.LegalVersionDto
import de.cpa.verein.core.network.PublishLegalRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class LegalViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun version(
        id: String,
        doc: String,
    ) = LegalVersionDto(id, doc, "Text $id", "2026-12-15T10:00:00Z")

    private class FakeLegal(
        var overview: LegalOverviewDto,
        val acceptCode: String? = null,
    ) : LegalApi {
        val accepted = mutableListOf<AcceptTermsRequest>()
        val published = mutableListOf<Pair<String, String>>()

        override suspend fun overview() = overview

        override suspend fun accept(body: AcceptTermsRequest): AcceptTermsResponse {
            acceptCode?.let {
                throw HttpException(
                    Response.error<Any>(409, """{"error":{"code":"$it","message":"x"}}""".toResponseBody()),
                )
            }
            accepted += body
            return AcceptTermsResponse(false)
        }

        override suspend fun stats() = LegalStatsDto(2, 1, emptyList())

        override suspend fun publish(
            doc: String,
            body: PublishLegalRequest,
        ): LegalVersionDto {
            published += doc to body.text
            return LegalVersionDto("new", doc, body.text, "2026-12-15T11:00:00Z")
        }

        override suspend fun public(doc: String): LegalVersionDto = error("unused")
    }

    private val required =
        LegalOverviewDto(
            listOf(
                LegalDocumentDto("AGB", version("a1", "AGB")),
                LegalDocumentDto("DATENSCHUTZ", version("d1", "DATENSCHUTZ")),
                LegalDocumentDto("IMPRESSUM", null),
            ),
            acceptanceRequired = true,
        )

    @Test
    fun acceptSendsTheShownVersionsAndContinues() {
        val api = FakeLegal(required)
        val vm = LegalViewModel(api)
        vm.load()
        var continued = false
        vm.accept { continued = true }
        assertEquals(listOf(AcceptTermsRequest("a1", "d1")), api.accepted)
        assertTrue(continued)
        assertFalse(
            vm.state.value.overview!!
                .acceptanceRequired,
        )
    }

    @Test
    fun changedTextsShowAnErrorAndReload() {
        val api = FakeLegal(required, acceptCode = "TERMS_CHANGED")
        val vm = LegalViewModel(api)
        vm.load()
        var continued = false
        vm.accept { continued = true }
        assertFalse(continued)
        assertEquals(R.string.legal_error_changed, vm.state.value.error)
    }

    @Test
    fun publishNeedsTextAndLoadsStats() {
        val api = FakeLegal(required)
        val vm = LegalViewModel(api)
        vm.publish(LegalDoc.IMPRESSUM, "  ") {}
        assertEquals(R.string.legal_error_empty, vm.state.value.error)
        assertTrue(api.published.isEmpty())

        var done = false
        vm.publish(LegalDoc.IMPRESSUM, " Impressum CPA ") { done = true }
        assertTrue(done)
        assertEquals(listOf("IMPRESSUM" to "Impressum CPA"), api.published)
        assertEquals(
            1,
            vm.state.value.stats
                ?.acceptedCurrent,
        )
        assertNull(vm.state.value.error)
    }
}
