package com.kkaloai.app.data.remote

import com.kkaloai.app.data.model.GeminiFoodResponse
import javax.inject.Inject
import javax.inject.Singleton

/** Process-local cache. Untrusted shared Firestore payloads are never used for nutrition. */
@Singleton
class FoodCacheRepository @Inject constructor() {
    private val entries = object : LinkedHashMap<String, GeminiFoodResponse>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GeminiFoodResponse>?): Boolean = size > 64
    }
    suspend fun lookup(hash: String): GeminiFoodResponse? = synchronized(entries) { entries[hash] }
    suspend fun save(hash: String, response: GeminiFoodResponse) {
        com.kkaloai.app.util.FoodResponseValidator.validate(response)
        if (response.items.any { it.confidence < 0.7f }) return
        synchronized(entries) { entries[hash] = response }
    }
    suspend fun lookupBarcode(barcode: String) = lookup("bc_$barcode")
    suspend fun saveBarcode(barcode: String, response: GeminiFoodResponse) = save("bc_$barcode", response)
}
