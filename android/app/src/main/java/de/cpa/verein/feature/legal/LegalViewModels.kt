package de.cpa.verein.feature.legal

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.cpa.verein.R
import de.cpa.verein.core.network.AcceptTermsRequest
import de.cpa.verein.core.network.LegalApi
import de.cpa.verein.core.network.LegalOverviewDto
import de.cpa.verein.core.network.LegalStatsDto
import de.cpa.verein.core.network.LegalVersionDto
import de.cpa.verein.core.network.PublishLegalRequest
import de.cpa.verein.core.network.apiErrorCode
import de.cpa.verein.feature.time.loadError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The three documents in display order (SPEC-legal). */
enum class LegalDoc(
    val key: String,
    @param:StringRes val title: Int,
) {
    AGB("AGB", R.string.legal_agb),
    DATENSCHUTZ("DATENSCHUTZ", R.string.legal_datenschutz),
    IMPRESSUM("IMPRESSUM", R.string.legal_impressum),
}

data class LegalUiState(
    val overview: LegalOverviewDto? = null,
    val stats: LegalStatsDto? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    @param:StringRes val error: Int? = null,
)

@StringRes
fun legalError(code: String?): Int =
    when (code) {
        "TERMS_CHANGED" -> R.string.legal_error_changed
        "TERMS_NOT_ACCEPTED" -> R.string.legal_error_not_accepted
        else -> loadError(code)
    }

/**
 * Current texts and whether the member still has to accept them. Used by the Rechtliches screen and
 * by the accept pop-up before signing up or reserving; [canWrite] (Vorstand) also loads the stats.
 */
@HiltViewModel
class LegalViewModel
    @Inject
    constructor(
        private val api: LegalApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(LegalUiState())
        val state: StateFlow<LegalUiState> = mutableState.asStateFlow()

        fun load(canWrite: Boolean = false) {
            mutableState.update { it.copy(loading = true, error = null) }
            viewModelScope.launch {
                try {
                    val overview = api.overview()
                    val stats = if (canWrite) api.stats() else null
                    mutableState.update { it.copy(overview = overview, stats = stats) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = loadError(e.apiErrorCode())) }
                } finally {
                    mutableState.update { it.copy(loading = false) }
                }
            }
        }

        /** Accepts the AGB and Datenschutz versions shown; [onDone] continues the sign-up. */
        fun accept(onDone: () -> Unit) {
            val overview = mutableState.value.overview ?: return
            run(onError = ::refreshOverview) {
                api.accept(
                    AcceptTermsRequest(
                        overview.current(LegalDoc.AGB.key)?.id,
                        overview.current(LegalDoc.DATENSCHUTZ.key)?.id,
                    ),
                )
                mutableState.update { it.copy(overview = overview.copy(acceptanceRequired = false)) }
                onDone()
            }
        }

        /** Vorstand: publishes [text] as the new version of [doc]. */
        fun publish(
            doc: LegalDoc,
            text: String,
            onDone: () -> Unit,
        ) {
            if (text.isBlank()) {
                mutableState.update { it.copy(error = R.string.legal_error_empty) }
                return
            }
            run {
                api.publish(doc.key, PublishLegalRequest(text.trim()))
                onDone()
                load(canWrite = true)
            }
        }

        fun clearError() = mutableState.update { it.copy(error = null) }

        /** After a refused accept: show the new texts but keep the error. */
        private fun refreshOverview() {
            viewModelScope.launch {
                try {
                    val overview = api.overview()
                    mutableState.update { it.copy(overview = overview) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Keeps the old texts; the error from accepting is already shown.
                }
            }
        }

        private fun run(
            onError: () -> Unit = {},
            block: suspend () -> Unit,
        ) {
            if (mutableState.value.busy) return
            mutableState.update { it.copy(busy = true, error = null) }
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update { it.copy(error = legalError(e.apiErrorCode())) }
                    onError()
                } finally {
                    mutableState.update { it.copy(busy = false) }
                }
            }
        }
    }

/** One public text (Impressum or Datenschutz) for the login screen; null text = not published yet. */
data class PublicLegalUiState(
    val doc: LegalDoc? = null,
    val version: LegalVersionDto? = null,
    val loading: Boolean = false,
    @param:StringRes val error: Int? = null,
)

@HiltViewModel
class PublicLegalViewModel
    @Inject
    constructor(
        private val api: LegalApi,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(PublicLegalUiState())
        val state: StateFlow<PublicLegalUiState> = mutableState.asStateFlow()

        fun open(doc: LegalDoc) {
            mutableState.value = PublicLegalUiState(doc = doc, loading = true)
            viewModelScope.launch {
                try {
                    val version = api.public(doc.key)
                    mutableState.update { it.copy(version = version, loading = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val code = e.apiErrorCode()
                    // 404: nothing published yet, shown as "Noch nicht verfügbar".
                    mutableState.update {
                        it.copy(loading = false, error = if (code == "NOT_FOUND") null else loadError(code))
                    }
                }
            }
        }

        fun close() {
            mutableState.value = PublicLegalUiState()
        }
    }
