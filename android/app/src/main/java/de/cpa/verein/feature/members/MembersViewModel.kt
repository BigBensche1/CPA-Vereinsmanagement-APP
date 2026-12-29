package de.cpa.verein.feature.members

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.GuestCodeDto
import de.cpa.verein.core.network.GuestCodeRequest
import de.cpa.verein.core.network.GuestCodesApi
import de.cpa.verein.core.network.InviteRequest
import de.cpa.verein.core.network.MemberDto
import de.cpa.verein.core.network.MembersApi
import de.cpa.verein.core.network.RecruiterRequest
import de.cpa.verein.core.network.RolesRequest
import de.cpa.verein.core.network.StatusRequest
import de.cpa.verein.core.network.TokensApi
import de.cpa.verein.core.network.apiErrorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** A one-time code to show (and share) exactly once. */
data class ShownCode(
    val memberName: String,
    val code: String,
    val isReset: Boolean,
)

data class MembersUiState(
    val members: List<MemberDto> = emptyList(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
    val shownCode: ShownCode? = null,
    /** Token balance per member id, for the Vorstand; null while unknown (not loaded or failed). */
    val tokenBalances: Map<String, Int>? = null,
    /** Guest codes (SPEC-guest-role), loaded when the Gast-Codes dialog opens; null until then. */
    val guestCodes: List<GuestCodeDto>? = null,
    /** A just created guest code, shown once. */
    val newGuestCode: GuestCodeDto? = null,
)

/** Role GAST is held alone (SPEC-guest-role). */
const val ROLE_GAST = "GAST"

@HiltViewModel
class MembersViewModel
    @Inject
    constructor(
        private val api: MembersApi,
        private val tokensApi: TokensApi,
        private val guestCodesApi: GuestCodesApi,
    ) : ViewModel() {
        private val _state = MutableStateFlow(MembersUiState())
        val state: StateFlow<MembersUiState> = _state.asStateFlow()

        init {
            reload()
        }

        fun reload() =
            run(showLoading = true) {
                val members = api.list()
                _state.update { it.copy(members = members) }
                loadTokenBalances()
            }

        /** Balances are extra information: if they fail to load, the list still works without them. */
        private suspend fun loadTokenBalances() {
            val balances =
                try {
                    tokensApi.overview().members.associate { it.memberId to it.balance }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            _state.update { it.copy(tokenBalances = balances) }
        }

        /** Returns false (and shows the error) when the input is invalid, so the dialog stays open. */
        fun invite(
            email: String,
            displayName: String,
            extraRoles: Set<String>,
            recruitedBy: String? = null,
        ): Boolean {
            if (displayName.isBlank() || !EMAIL.matches(email.trim())) {
                _state.update { it.copy(error = R.string.members_error_invite_input) }
                return false
            }
            run {
                // Guests can't be "angeworben" (SPEC-token-points).
                val recruiter = recruitedBy.takeUnless { ROLE_GAST in extraRoles }
                val code = api.invite(InviteRequest(email.trim(), displayName.trim(), extraRoles.sorted(), recruiter))
                _state.update { it.copy(shownCode = ShownCode(displayName.trim(), code.code, isReset = false)) }
                refreshList()
            }
            return true
        }

        fun setRoles(
            member: MemberDto,
            extraRoles: Set<String>,
        ) = run {
            api.setRoles(member.id, RolesRequest(extraRoles.sorted()))
            refreshList()
        }

        fun setRecruiter(
            member: MemberDto,
            recruitedBy: String?,
        ) = run {
            api.setRecruiter(member.id, RecruiterRequest(recruitedBy))
            refreshList()
        }

        fun setActive(
            member: MemberDto,
            active: Boolean,
        ) = run {
            api.setStatus(member.id, StatusRequest(if (active) "active" else "deactivated"))
            refreshList()
        }

        fun createResetCode(member: MemberDto) =
            run {
                val code = api.resetCode(member.id)
                _state.update { it.copy(shownCode = ShownCode(member.displayName, code.code, isReset = true)) }
            }

        fun dismissCode() = _state.update { it.copy(shownCode = null) }

        fun loadGuestCodes() =
            run {
                val codes = guestCodesApi.list()
                _state.update { it.copy(guestCodes = codes) }
            }

        /** A code for [maxUses] guests, valid for [days] days (1–90, SPEC-guest-role decision 4). */
        fun createGuestCode(
            maxUses: Int,
            days: Int,
        ): Boolean {
            if (maxUses !in 1..MAX_GUEST_USES || days !in 1..MAX_GUEST_DAYS) {
                _state.update { it.copy(error = R.string.guest_codes_error_input) }
                return false
            }
            run {
                // A minute short of the full days, so a slow clock never crosses the server's limit.
                val expires = Instant.now().plus(days.toLong(), ChronoUnit.DAYS).minus(1, ChronoUnit.MINUTES)
                val created = guestCodesApi.create(GuestCodeRequest(maxUses, expires.toString()))
                _state.update { it.copy(newGuestCode = created, guestCodes = guestCodesApi.list()) }
            }
            return true
        }

        fun revokeGuestCode(code: GuestCodeDto) =
            run {
                guestCodesApi.revoke(code.id)
                _state.update { it.copy(guestCodes = guestCodesApi.list()) }
            }

        fun dismissGuestCode() = _state.update { it.copy(newGuestCode = null) }

        fun closeGuestCodes() = _state.update { it.copy(guestCodes = null, newGuestCode = null) }

        fun dismissError() = _state.update { it.copy(error = null) }

        private suspend fun refreshList() {
            val members = api.list()
            _state.update { it.copy(members = members) }
        }

        private fun run(
            showLoading: Boolean = false,
            block: suspend () -> Unit,
        ) {
            _state.update { it.copy(loading = showLoading || it.loading, busy = true, error = null) }
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(error = messageFor(e.apiErrorCode())) }
                } finally {
                    _state.update { it.copy(loading = false, busy = false) }
                }
            }
        }

        private companion object {
            val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
            const val MAX_GUEST_USES = 100
            const val MAX_GUEST_DAYS = 90

            @StringRes
            fun messageFor(code: String?): Int =
                when (code) {
                    "LAST_VORSTAND" -> R.string.members_error_last_vorstand
                    "EMAIL_TAKEN" -> R.string.members_error_email_taken
                    "GUEST_EXCLUSIVE" -> R.string.members_error_guest_exclusive
                    "MEMBER_DEACTIVATED" -> R.string.members_error_deactivated
                    "VALIDATION" -> R.string.error_validation
                    "OFFLINE" -> R.string.error_offline
                    else -> R.string.error_unexpected
                }
        }
    }
