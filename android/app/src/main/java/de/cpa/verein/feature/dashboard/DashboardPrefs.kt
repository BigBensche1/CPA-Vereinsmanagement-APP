package de.cpa.verein.feature.dashboard

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dashboardDataStore: DataStore<Preferences> by preferencesDataStore(name = "dashboard")
private val HIDDEN = stringSetPreferencesKey("hidden_sections")

/** The dashboard sections this phone's user hid; kept on the device only (SPEC-vorstand-dashboard). */
@Singleton
class DashboardPrefs
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val store = context.dashboardDataStore

        /** Section ids ([DashboardSection.id]). */
        val hidden: Flow<Set<String>> = store.data.map { it[HIDDEN] ?: emptySet() }

        suspend fun setHidden(
            section: DashboardSection,
            hidden: Boolean,
        ) {
            store.edit {
                val now = it[HIDDEN] ?: emptySet()
                it[HIDDEN] = if (hidden) now + section.id else now - section.id
            }
        }
    }
