package de.cpa.verein.feature.members

import de.cpa.verein.R
import de.cpa.verein.core.network.BookingRequest
import de.cpa.verein.core.network.CodeResponse
import de.cpa.verein.core.network.IdResponse
import de.cpa.verein.core.network.InviteRequest
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.core.network.MemberTokensDto
import de.cpa.verein.core.network.MembersApi
import de.cpa.verein.core.network.RolesRequest
import de.cpa.verein.core.network.RolesResponse
import de.cpa.verein.core.network.StatusRequest
import de.cpa.verein.core.network.StatusResponse
import de.cpa.verein.core.network.TokenBalancesDto
import de.cpa.verein.core.network.TokenOverviewDto
import de.cpa.verein.core.network.TokenTotalsDto
import de.cpa.verein.core.network.TokensApi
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class MembersViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val anna = MemberDto("1", "anna@cpa.example", "Anna", "active", listOf("MITGLIED", "VORSTAND"))

    private class FakeTokens(
        val balances: List<MemberTokensDto> = emptyList(),
        val fail: Boolean = false,
    ) : TokensApi {
        override suspend fun mine(): TokenOverviewDto = error("unused")

        override suspend fun overview(): TokenBalancesDto {
            if (fail) throw IOException("offline")
            return TokenBalancesDto(TokenTotalsDto(0, 0, 0), balances)
        }

        override suspend fun member(id: String): TokenOverviewDto = error("unused")

        override suspend fun book(
            memberId: String,
            body: BookingRequest,
        ): IdResponse = error("unused")

        override suspend fun cancel(id: String) = error("unused")
    }

    @Test
    fun loadsTokenBalancesPerMember() {
        val vm =
            MembersViewModel(
                FakeApi(listOf(anna)),
                FakeTokens(listOf(MemberTokensDto("1", "Anna", "active", 9, 2, 0, 7))),
            )
        assertEquals(mapOf("1" to 7), vm.state.value.tokenBalances)
        assertEquals(listOf(anna), vm.state.value.members)
    }

    @Test
    fun membersStillLoadWhenBalancesFail() {
        val vm = MembersViewModel(FakeApi(listOf(anna)), FakeTokens(fail = true))
        assertNull(vm.state.value.tokenBalances)
        assertNull(vm.state.value.error)
        assertEquals(listOf(anna), vm.state.value.members)
    }

    private class FakeApi(
        var members: List<MemberDto>,
    ) : MembersApi {
        var failWith: Exception? = null
        val invites = mutableListOf<InviteRequest>()
        val roleChanges = mutableListOf<Pair<String, RolesRequest>>()
        val statusChanges = mutableListOf<Pair<String, StatusRequest>>()

        private fun maybeFail() = failWith?.let { throw it }

        override suspend fun list(): List<MemberDto> = members

        override suspend fun invite(body: InviteRequest): CodeResponse {
            maybeFail()
            invites += body
            return CodeResponse("ABCD2345", "2026-12-15T00:00:00Z")
        }

        override suspend fun setRoles(
            id: String,
            body: RolesRequest,
        ): RolesResponse {
            maybeFail()
            roleChanges += id to body
            return RolesResponse(listOf("MITGLIED") + body.roles)
        }

        override suspend fun setStatus(
            id: String,
            body: StatusRequest,
        ): StatusResponse {
            maybeFail()
            statusChanges += id to body
            return StatusResponse(body.status)
        }

        override suspend fun resetCode(id: String): CodeResponse {
            maybeFail()
            return CodeResponse("RESET234", "2026-12-15T00:00:00Z")
        }
    }

    private fun conflict(code: String) =
        HttpException(Response.error<Any>(409, """{"error":{"code":"$code","message":"x"}}""".toResponseBody()))

    @Test
    fun `loads the member list on start`() {
        val vm = MembersViewModel(FakeApi(listOf(anna)), FakeTokens())
        assertEquals(listOf(anna), vm.state.value.members)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun `invite sends trimmed input with sorted roles and shows the code once`() {
        val api = FakeApi(listOf(anna))
        val vm = MembersViewModel(api, FakeTokens())
        assertTrue(vm.invite(" bob@cpa.example ", " Bob ", setOf("VORSTAND", "KASSENWART")))
        assertEquals(listOf(InviteRequest("bob@cpa.example", "Bob", listOf("KASSENWART", "VORSTAND"))), api.invites)
        assertEquals(ShownCode("Bob", "ABCD2345", isReset = false), vm.state.value.shownCode)
        vm.dismissCode()
        assertNull(vm.state.value.shownCode)
    }

    @Test
    fun `invalid invite input keeps the dialog open without calling the server`() {
        val api = FakeApi(listOf(anna))
        val vm = MembersViewModel(api, FakeTokens())
        assertFalse(vm.invite("bob", "Bob", emptySet()))
        assertFalse(vm.invite("bob@cpa.example", " ", emptySet()))
        assertTrue(api.invites.isEmpty())
        assertEquals(R.string.members_error_invite_input, vm.state.value.error)
    }

    @Test
    fun `server errors map to German messages`() {
        val api = FakeApi(listOf(anna))
        val vm = MembersViewModel(api, FakeTokens())

        api.failWith = conflict("LAST_VORSTAND")
        vm.setRoles(anna, emptySet())
        assertEquals(R.string.members_error_last_vorstand, vm.state.value.error)

        api.failWith = conflict("EMAIL_TAKEN")
        vm.invite("anna@cpa.example", "Anna", emptySet())
        assertEquals(R.string.members_error_email_taken, vm.state.value.error)
        assertNull(vm.state.value.shownCode)

        api.failWith = IOException("offline")
        vm.setActive(anna, false)
        assertEquals(R.string.error_offline, vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `status change and reset code call the right endpoints`() {
        val api = FakeApi(listOf(anna))
        val vm = MembersViewModel(api, FakeTokens())
        vm.setActive(anna, false)
        assertEquals(listOf("1" to StatusRequest("deactivated")), api.statusChanges)
        vm.createResetCode(anna)
        assertEquals(ShownCode("Anna", "RESET234", isReset = true), vm.state.value.shownCode)
    }
}
