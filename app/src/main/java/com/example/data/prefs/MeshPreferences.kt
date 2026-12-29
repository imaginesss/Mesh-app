package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.meshDataStore by preferencesDataStore(name = "mesh_prefs")

class MeshPreferences(private val context: Context) {
    private val keyActiveBusinessId = stringPreferencesKey("active_business_id")

    val activeBusinessId: Flow<String?> = context.meshDataStore.data.map { prefs ->
        prefs[keyActiveBusinessId]?.takeIf { it.isNotBlank() }
    }

    suspend fun setActiveBusinessId(businessId: String?) {
        context.meshDataStore.edit { prefs ->
            if (businessId.isNullOrBlank()) {
                prefs.remove(keyActiveBusinessId)
            } else {
                prefs[keyActiveBusinessId] = businessId
            }
        }
    }
}
