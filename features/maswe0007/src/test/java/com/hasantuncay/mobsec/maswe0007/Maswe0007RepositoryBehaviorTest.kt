package com.hasantuncay.mobsec.maswe0007

import android.content.Context
import com.hasantuncay.mobsec.common.models.data.MasterclassData
import com.hasantuncay.mobsec.maswe0007.common.Maswe0007Mitigation
import com.hasantuncay.mobsec.maswe0007.common.Maswe0007Vector
import com.hasantuncay.mobsec.maswe0007.secure.Maswe0007SecureRepository
import com.hasantuncay.mobsec.maswe0007.vulnerable.Maswe0007VulnerableRepository
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Maswe0007RepositoryBehaviorTest {
    private val context = mockk<Context>(relaxed = true)

    @Test
    fun `vulnerable CBC demo exposes a distinguishable local padding error`() = runTest {
        val result = Maswe0007VulnerableRepository(context)
            .executeVector(Maswe0007Vector.RISKY_PADDING, MasterclassData())
        assertTrue(result.orEmpty().contains("BadPaddingException"))
        assertTrue(result.orEmpty().contains("LOCAL ONLY"))
    }

    @Test
    fun `secure GCM demo authenticates decrypts and rejects tampering`() = runTest {
        val result = Maswe0007SecureRepository(context)
            .executeMitigation(Maswe0007Mitigation.RISKY_PADDING, MasterclassData())
        assertTrue(result.orEmpty().contains("authenticated and decrypted"))
        assertTrue(result.orEmpty().contains("tampered ciphertext rejected"))
    }

    @Test
    fun `fixed CBC IV reproduces ciphertext for the same input`() = runTest {
        val result = Maswe0007VulnerableRepository(context)
            .executeVector(Maswe0007Vector.REUSED_IV, MasterclassData())
        assertTrue(result.orEmpty().contains("Same key, IV"))
    }

    @Test
    fun `ECB reveals identical block equality and GCM output differs`() = runTest {
        val vulnerable = Maswe0007VulnerableRepository(context)
            .executeVector(Maswe0007Vector.ECB_MODE, MasterclassData())
        val secure = Maswe0007SecureRepository(context)
            .executeMitigation(Maswe0007Mitigation.ECB_MODE, MasterclassData())
        assertTrue(vulnerable.orEmpty().contains("matching ciphertext blocks: true"))
        assertTrue(secure.orEmpty().contains("calculated ciphertext blocks differ: true"))
    }

    @Test
    fun `all seven secure and vulnerable demonstrations execute`() = runTest {
        val vulnerable = Maswe0007VulnerableRepository(context)
        val secure = Maswe0007SecureRepository(context)
        Maswe0007Vector.entries.forEach { vector ->
            assertTrue(vulnerable.executeVector(vector, MasterclassData()).orEmpty().isNotBlank())
        }
        Maswe0007Mitigation.entries.forEach { mitigation ->
            assertTrue(secure.executeMitigation(mitigation, MasterclassData()).orEmpty().isNotBlank())
        }
    }
}
