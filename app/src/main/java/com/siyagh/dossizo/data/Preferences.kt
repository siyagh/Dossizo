package com.siyagh.dossizo.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.siyagh.dossizo.ads.AdHistory
import com.siyagh.dossizo.billing.Entitlement
import com.siyagh.dossizo.billing.Entitlements
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeChoice { SYSTEM, LIGHT, DARK }

private val Context.dataStore by preferencesDataStore(
    name = "preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class AppPreferences(context: Context) {
    private val store = context.dataStore

    val theme: Flow<ThemeChoice> = store.data.map { prefs ->
        ThemeChoice.entries.find { it.name == prefs[THEME] } ?: ThemeChoice.SYSTEM
    }

    suspend fun setTheme(choice: ThemeChoice) {
        store.edit { it[THEME] = choice.name }
    }

    suspend fun adHistory(): AdHistory = store.data.first().toHistory()

    suspend fun updateAdHistory(change: (AdHistory) -> AdHistory) {
        store.edit { prefs ->
            val updated = change(prefs.toHistory())
            prefs[COMPLETED] = updated.completedOperations
            prefs[SINCE_AD] = updated.operationsSinceAd
            prefs[LAST_AD] = updated.lastAdAt
            prefs[ADS_TODAY] = updated.adsToday
            prefs[AD_DAY] = updated.day
        }
    }

    suspend fun entitlements(): Entitlements {
        val prefs = store.data.first()
        return Entitlements(active = prefs[ACTIVE].toEntitlements(), pending = prefs[PENDING].toEntitlements())
    }

    suspend fun setEntitlements(value: Entitlements) {
        store.edit { prefs ->
            prefs[ACTIVE] = value.active.map { it.productId }.toSet()
            prefs[PENDING] = value.pending.map { it.productId }.toSet()
        }
    }

    private fun Preferences.toHistory() = AdHistory(
        completedOperations = this[COMPLETED] ?: 0,
        operationsSinceAd = this[SINCE_AD] ?: 0,
        lastAdAt = this[LAST_AD] ?: 0,
        adsToday = this[ADS_TODAY] ?: 0,
        day = this[AD_DAY] ?: 0,
    )

    private fun Set<String>?.toEntitlements(): Set<Entitlement> =
        orEmpty().mapNotNull { id -> Entitlement.entries.find { it.productId == id } }.toSet()

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val COMPLETED = intPreferencesKey("ad_completed_operations")
        val SINCE_AD = intPreferencesKey("ad_operations_since")
        val LAST_AD = longPreferencesKey("ad_last_at")
        val ADS_TODAY = intPreferencesKey("ad_count_today")
        val AD_DAY = longPreferencesKey("ad_day")
        val ACTIVE = stringSetPreferencesKey("entitlements_active")
        val PENDING = stringSetPreferencesKey("entitlements_pending")
    }
}
