package com.hasantuncay.mobsec.maswe0004.vulnerable

import android.content.Context
import android.util.Log
import com.hasantuncay.mobsec.common.models.data.MasterclassData
import com.hasantuncay.mobsec.maswe0004.common.Maswe0004Vector
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Maswe0004VulnerableRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val SOURCE_FIXTURE_CLASS = "com.hasantuncay.mobsec.maswe0004.VulnerablePaymentFixture"
    }

    suspend fun executeVector(
        vector: Maswe0004Vector,
        appData: MasterclassData
    ): String? = withContext(Dispatchers.IO) {
        when (vector) {
            Maswe0004Vector.SOURCE_CODE -> {
                val fixture = runCatching {
                    Class.forName(SOURCE_FIXTURE_CLASS)
                        .getDeclaredField("HARDCODED_PAYMENT_SECRET")
                        .get(null) as String
                }.getOrNull()
                if (fixture == null) {
                    "FIXTURE_NOT_PACKAGED: The vulnerable source-code fixture is absent from this app package."
                } else {
                    Log.e("MASWE_0004", "Vector 1: Synthetic hardcoded payment marker is present in app source and compiled DEX")
                    "EXPOSED IN DEX: ${fixture.substringBefore("_sample_")} (synthetic training value; visible through static analysis)"
                }
            }
            Maswe0004Vector.ASSETS_AND_RESOURCES -> {
                val resourceId = context.resources.getIdentifier("maswe0004_resource_fixture", "raw", context.packageName)
                if (resourceId == 0) {
                    "FIXTURE_NOT_PACKAGED: The vulnerable resource fixture is absent from this app package."
                } else {
                    context.resources.openRawResource(resourceId).use { it.readBytes() }
                    val path = "res/raw/maswe0004_resource_fixture.xml"
                    Log.e("MASWE_0004", "Vector 2: Synthetic secret marker is present in packaged resource $path")
                    "EXPOSED IN RESOURCE: $path (synthetic training marker; readable from the APK archive)"
                }
            }
            Maswe0004Vector.THIRD_PARTY_LIBRARY -> {
                val marker = runCatching {
                    Class.forName("com.thirdparty.analytics.CoreConfig")
                        .getDeclaredField("BACKDOOR_TEST_KEY")
                        .get(null) as String
                }.getOrNull()
                if (marker == null) {
                    "FIXTURE_NOT_PACKAGED: The vulnerable SDK fixture is absent from this app package."
                } else {
                    Log.e("MASWE_0004", "Vector 3: Synthetic third-party SDK marker is present in compiled DEX")
                    "EXPOSED IN LOCAL SDK SAMPLE: ${marker.substringBefore("_443")} (synthetic training value; not a published third-party credential)"
                }
            }
            Maswe0004Vector.BUILD_LEFTOVERS -> {
                val asset = runCatching {
                    context.assets.open("maswe0004_build_leftover.properties").use { it.readBytes() }
                }.getOrNull()
                if (asset == null) {
                    "FIXTURE_NOT_PACKAGED: The vulnerable build-leftover asset is absent from this app package."
                } else {
                    Log.e("MASWE_0004", "Vector 4: Synthetic staging build-leftover fixture is packaged")
                    "EXPOSED BUILD LEFTOVER: assets/maswe0004_build_leftover.properties (synthetic training marker)"
                }
            }
        }
    }
}
