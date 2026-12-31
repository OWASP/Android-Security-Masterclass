package com.hasantuncay.mobsec.maswe0004.secure

import android.util.Log
import com.hasantuncay.mobsec.common.models.data.MasterclassData
import com.hasantuncay.mobsec.maswe0004.common.Maswe0004Mitigation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Maswe0004SecureRepository @Inject constructor() {
    suspend fun executeMitigation(
        mitigation: Maswe0004Mitigation,
        appData: MasterclassData
    ): String? = withContext(Dispatchers.IO) {
        when (mitigation) {
            Maswe0004Mitigation.SOURCE_CODE -> {
                val message = "NOT INTEGRATED: This demo has no backend or BFF and did not mint a token. Keep privileged credentials on a trusted server."
                Log.i("MASWE_0004", "Source-code mitigation is guidance only; backend integration is absent")
                message
            }
            Maswe0004Mitigation.ASSETS_AND_RESOURCES -> {
                val message = "NOT VERIFIED: No provider-side API-key restriction is configured or checked by this demo. Package and certificate restrictions must be verified with the provider."
                Log.i("MASWE_0004", "Provider-side client-key restrictions were not verified")
                message
            }
            Maswe0004Mitigation.THIRD_PARTY_LIBRARY -> {
                val message = "NOT VERIFIED: No CI secret-scanner report is connected. Review source, dependencies, and the built package separately."
                Log.i("MASWE_0004", "No CI secret-scanner evidence is available")
                message
            }
            Maswe0004Mitigation.BUILD_LEFTOVERS -> {
                val message = "NOT VERIFIED: The shared release build disables R8 minification. Inspect the release APK for debug endpoints and build leftovers."
                Log.i("MASWE_0004", "Release package cleanup was not verified")
                message
            }
        }
    }
}
