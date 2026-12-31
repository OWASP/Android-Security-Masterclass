package com.hasantuncay.mobsec.attacker.storage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MasweApkInspectionTest {
    @Test
    fun maswe0004ReportsRuleAndEntryPathWithoutPrintingSecretValue() {
        val apk = archive("classes.dex" to dexFixture("mock_secret_payment_key_sample_insecure_12345"))

        val report = inspect(apk, "MASWE-0004")

        assertTrue(report.contains("MASWE0004-APK-SECRET-01"))
        assertTrue(report.contains("classes.dex"))
        assertTrue(report.contains("MOCK_SECRET_PAYMENT_KEY"))
        assertFalse(report.contains("sample_insecure_12345"))
    }

    @Test
    fun maswe0003ReportsAKeyIndicatorAsPossibleExposure() {
        val apk = archive("classes.dex" to dexFixture("plaintext_key_material_12345"), "assets/lab.txt" to "synthetic marker".toByteArray())

        val report = inspect(apk, "MASWE-0003")

        assertTrue(report.contains("MASWE0003-APK-KEY-01"))
        assertTrue(report.contains("POSSIBLE_EMBEDDED_VALUE"))
        assertTrue(report.contains("classes.dex"))
    }

    @Test
    fun cleanFixtureIsReportedAsNoConfiguredIndicatorMatch() {
        val report = inspect(archive("assets/readme.txt" to "sample text".toByteArray()), "MASWE-0004")

        assertTrue(report.contains("COMPLETE_APK_SCAN"))
        assertTrue(report.contains("NO_MATCH"))
        assertFalse(report.contains("POSSIBLE_EMBEDDED_VALUE"))
    }

    @Test
    fun zipWithoutApkManifestIsNotReportedAsClean() {
        val report = inspect(zipOnly("classes.dex" to dexFixture()), "MASWE-0004")

        assertTrue(report.contains("INCOMPLETE_APK"))
        assertFalse(report.contains("NO_MATCH"))
    }

    @Test
    fun malformedDexHeaderIsNotReportedAsClean() {
        val report = inspect(zipOnly("AndroidManifest.xml" to byteArrayOf(1), "classes.dex" to "bad dex".toByteArray()), "MASWE-0004")

        assertTrue(report.contains("INVALID_DEX"))
        assertFalse(report.contains("NO_MATCH"))
    }

    @Test
    fun oversizedEntryStopsAtTheDeclaredLimit() {
        val oversized = ByteArray(8 * 1024 * 1024 + 1) { 'x'.code.toByte() }
        val report = inspect(archive("classes.dex" to oversized), "MASWE-0004")

        assertTrue(report.contains("LIMIT_REACHED"))
    }

    @Test
    fun malformedArchiveIsNotReportedAsAConfirmedCleanApk() {
        val report = inspect(ByteArrayInputStream("not an APK archive".toByteArray()), "MASWE-0004")

        assertFalse("Malformed input must not look like a clean scan", report.contains("NO_MATCH"))
    }

    private fun archive(vararg entries: Pair<String, ByteArray>): InputStream {
        val apkEntries = entries.toMutableList()
        if (apkEntries.none { it.first == "AndroidManifest.xml" }) {
            apkEntries += "AndroidManifest.xml" to byteArrayOf(1)
        }
        if (apkEntries.none { it.first.matches(Regex("classes(?:[2-9][0-9]*)?\\.dex")) }) {
            apkEntries += "classes.dex" to dexFixture()
        }
        return zipOnly(*apkEntries.toTypedArray())
    }

    private fun dexFixture(extra: String = ""): ByteArray = ByteArray(112 + extra.toByteArray().size).also { bytes ->
        val header = byteArrayOf('d'.code.toByte(), 'e'.code.toByte(), 'x'.code.toByte(), '\n'.code.toByte(), '0'.code.toByte(), '3'.code.toByte(), '5'.code.toByte(), 0)
        header.copyInto(bytes)
        extra.toByteArray().copyInto(bytes, 112)
        fun putLittleEndian(offset: Int, value: Int) {
            repeat(4) { index -> bytes[offset + index] = (value ushr (index * 8)).toByte() }
        }
        putLittleEndian(32, bytes.size)
        putLittleEndian(36, 112)
        putLittleEndian(40, 0x12345678)
    }

    private fun zipOnly(vararg entries: Pair<String, ByteArray>): InputStream {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, contents) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(contents)
                zip.closeEntry()
            }
        }
        return ByteArrayInputStream(bytes.toByteArray())
    }

    private fun inspect(input: InputStream, masweId: String): String {
        val owner = Class.forName("com.hasantuncay.mobsec.attacker.storage.MasweApkInspectionScreenKt")
        val method = owner.getDeclaredMethod("inspectApk", InputStream::class.java, String::class.java)
        method.isAccessible = true
        return method.invoke(null, input, masweId) as String
    }
}
