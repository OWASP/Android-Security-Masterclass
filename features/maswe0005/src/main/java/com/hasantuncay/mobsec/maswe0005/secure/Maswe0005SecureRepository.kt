package com.hasantuncay.mobsec.maswe0005.secure

import com.hasantuncay.mobsec.maswe0005.common.Maswe0005Vector
import com.hasantuncay.mobsec.maswe0005.common.Maswe0005Mitigation
import com.hasantuncay.mobsec.maswe0005.R
import com.hasantuncay.mobsec.common.R as CommonR

import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Toast
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import com.hasantuncay.mobsec.common.models.data.MasterclassData
import com.hasantuncay.mobsec.common.utils.DataMaskingUtils
import com.hasantuncay.mobsec.maswe0005.BuildConfig
import com.hasantuncay.mobsec.maswe0005.secure.SecureLog
import com.hasantuncay.mobsec.maswe0005.secure.RemoteConfigSim
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * 🛡️ SECURE IMPLEMENTATION: MASWE-0005 (Sensitive Data Leakage via Logging - CWE-532 / CWE-359)
 *
 * EDUCATIONAL OVERVIEW:
 * This class serves as the ultimate reference for Secure Logging Practices on Android.
 * According to Official Android Guidelines and OWASP MASVS, sensitive data (PII, PCI-DSS, System Keys)
 * must NEVER cross trust boundaries unencrypted, especially not into system logs, local files, or telemetry.
 *
 * KEY MITIGATIONS DEMONSTRATED HERE:
 * 1. Custom Logging & ProGuard (MASTG-BEST-0002): Preventing Heap Memory leaks via `vararg` and R8.
 * 2. Data Class Sanitization: Redacting `toString()` outputs in the domain layer as a defense-in-depth for logging.
 * 3. Network Redaction: Intercepting and masking HTTP Authorization headers.
 * 4. Data Masking & Jetpack Security: Encrypting local diagnostic files while strictly dropping CVV/PIN.
 * 5. Telemetry Sanitization: Prepare a pseudonymous sample; this demo sends no third-party request.
 * 6. WebView JS Filtering: Blocking JavaScript `console.log` from leaking Session Cookies to Logcat.
 */
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context

@Singleton
class Maswe0005SecureRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun executeVector(
        vector: Maswe0005Mitigation,
        appData: MasterclassData
    ): String? {
        when (vector) {
            Maswe0005Mitigation.SYSTEM_CONSOLE -> secureSystemConsoleLeak(appData)
            Maswe0005Mitigation.NETWORK_INTERCEPTOR -> secureNetworkLeak(appData)
            Maswe0005Mitigation.LOCAL_FILE -> secureLocalFileLeak(appData)
            Maswe0005Mitigation.SDK_TELEMETRY -> secureSdkTelemetryLeak(appData)
            Maswe0005Mitigation.WEBVIEW_CONSOLE -> secureWebViewConsoleLeak(appData)
        }

        if (vector == Maswe0005Mitigation.LOCAL_FILE) {
            return "files/diagnostics_secure.json"
        } else {
            val tag = when(vector) {
                Maswe0005Mitigation.SYSTEM_CONSOLE -> "SECURE_APP_TAG"
                Maswe0005Mitigation.NETWORK_INTERCEPTOR -> "SECURE_NETWORK"
                Maswe0005Mitigation.SDK_TELEMETRY -> "SECURE_SDK_SIMULATION"
                Maswe0005Mitigation.WEBVIEW_CONSOLE -> "SECURE_WEBVIEW"
                else -> ""
            }
            return tag
        }
    }

    /**
     * VECTOR 1: SYSTEM CONSOLE (Logcat)
     * WHY IT'S DANGEROUS: Standard `Log.d("Tag", "Key: $key")` allocates a `StringBuilder` in the Heap RAM.
     * Even if R8 strips the Log call, the string remains in memory and can be extracted via Memory Dumping.
     */
    private fun secureSystemConsoleLeak(appData: MasterclassData) {
        // ==========================================
        // DEMONSTRATION 1: The 3 Logging Models
        // ==========================================

        // MODEL A: Unsafe Logging (Bypasses ErrorProne, Leaks Memory in Heap)
        // DANGER: The string is concatenated before the method call.
        SecureLog.dUnsafe("SecureSystem", "UNSAFE LOG - Key Length: " + appData.systemContext.masterCryptoKeyAesGcm.length)

        // MODEL B: Strict Logging (Maximum Security, Enforced by ErrorProne)
        // PASS: The string is a compile-time constant.
        SecureLog.dStrict("SecureSystem", "STRICT LOG - System Check Completed Successfully.")
        // FAIL (Uncomment to see ErrorProne Compile Error in IDE):
        // SecureLog.dStrict("SecureSystem", "STRICT LOG - Key: " + appData.systemContext.masterCryptoKeyAesGcm)

        // MODEL C: Hybrid Parameterized Logging (Recommended)
        // PASS: The template is constant, dynamic data is passed via vararg. Prevents Heap allocation.
        SecureLog.d("SecureSystem", "HYBRID LOG - Master Key is present (Length: %d)", appData.systemContext.masterCryptoKeyAesGcm.length)

        // ==========================================
        // DEMONSTRATION 2: Data Class Sanitization
        // ==========================================
        // Even if a developer accidentally logs the whole object via vararg, our overridden `toString()`
        // in `SystemData` will safely output "[REDACTED_SYSTEM_DATA]".
        SecureLog.d("SecureSystem", "Object Dump Protection Test: %s", appData.systemContext.toString())

        // ==========================================
        // DEMONSTRATION 3: Memory Scrubbing (CWE-226)
        // ==========================================
        // The password is kept in a CharArray instead of an immutable String.
        // We wipe it with zeros instantly, rather than waiting for the Garbage Collector.
        appData.userContext.scrubPassword()
        SecureLog.dStrict("SecureSystem", "Memory Scrubbing Executed: Plaintext password wiped from RAM.")

        // ==========================================
        // DEMONSTRATION 4: Incident Response (Kill Switch)
        // ==========================================
        // Simulating a critical breach where the backend flips the kill switch via Remote Config.
        RemoteConfigSim.isLoggingKilled = true
        SecureLog.e("SecureSystem", "🚨 THIS LOG WILL NEVER PRINT BECAUSE THE KILL SWITCH IS ACTIVE 🚨")
        RemoteConfigSim.isLoggingKilled = false // Reset for further tests
    }

    /**
     * VECTOR 2: NETWORK INTERCEPTORS
     * WHY IT'S DANGEROUS: `HttpLoggingInterceptor` (Level.BODY or HEADERS) prints OAuth Tokens and
     * CSRF tokens to Logcat. If a 3rd party app has `READ_LOGS`, it can hijack the user's session.
     */
    private fun secureNetworkLeak(appData: MasterclassData) {
        // HOW WE FIX IT:
        // 1. Force Logging Level to NONE in Production builds.
        val loggingInterceptor = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.NONE }

        // 2. The Redacting Interceptor (Defense-in-Depth)
        // Even in DEBUG mode, we manually strip sensitive headers before they hit the logging engine.
        val redactingInterceptor = Interceptor { chain ->
            val request = chain.request()
            val authHeader = request.header("Authorization")
            val csrfHeader = request.header("X-CSRF-Token")
            if ((authHeader != null || csrfHeader != null) && BuildConfig.DEBUG) {
                // We only log that the headers existed, NOT their values.
                SecureLog.d("SecureNetwork", "Outgoing request with REDACTED sensitive headers.")
            }
            chain.proceed(request)
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(redactingInterceptor)
            .addInterceptor(loggingInterceptor)
            .build()

        val token = appData.networkSession.oAuth2BearerToken
        val endpoint = appData.systemContext.backendGraphqlEndpoint
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $token")
            .header("X-CSRF-Token", appData.networkSession.csrfToken)
            .build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                SecureLog.e("SecureNetwork", "Network request failed securely without dumping headers.")
            }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                // Ignore response for demonstration
            }
        })
    }

    /**
     * VECTOR 3: LOCAL FILE DUMPING (Diagnostics)
     * WHY IT'S DANGEROUS: Writing diagnostic data to plaintext files (`filesDir` or `sdcard`)
     * exposes it to malware with `READ_EXTERNAL_STORAGE` or root access.
     */
    private fun secureLocalFileLeak(appData: MasterclassData) {
        try {
            // STEP 1: AES256-GCM Encryption (Jetpack Security)
            // We use Android's hardware-backed Keystore to generate a MasterKey.
            val mainKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            val file = File(context.filesDir, "secure_app_debug.log")
            if (file.exists()) file.delete()

            // EncryptedFile handles Chunking and AES-GCM Authentication transparently.
            val encryptedFile = EncryptedFile.Builder(
                context,
                file,
                mainKey,
                EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()

            encryptedFile.openFileOutput().use { stream ->
                val timestamp = System.currentTimeMillis()
                val threadName = Thread.currentThread().name
                // STEP 2: Strict Data Filtering & Masking (PCI-DSS Compliance)
                // CRITICAL RULE: CVV and PIN must NEVER be stored anywhere, even if encrypted.
                val pan = appData.pciDss.cardholderData.primaryAccountNumber
                val maskedPan = DataMaskingUtils.maskPan(pan)

                val logLine = "[ERROR] [$timestamp] [$threadName] Secure Diagnostic Dump -> " +
                              "PAN: $maskedPan, CVV: [DROPPED BY POLICY]\n"
                stream.write(logLine.toByteArray())
            }
            SecureLog.i("SecureStorage", "Secure diagnostic file written with Jetpack Security and PCI-DSS compliance.")
        } catch (e: Exception) {
            SecureLog.e("SecureStorage", "Error writing secure file", e)
        }
    }

    /**
     * VECTOR 4: SDK TELEMETRY (Crashlytics, Mixpanel, etc.)
     * WHY IT'S DANGEROUS: Sending raw PII (like emails) to 3rd-party servers violates GDPR/CCPA.
     * If the 3rd-party is breached, your users' data is compromised.
     */
    private fun secureSdkTelemetryLeak(appData: MasterclassData) {
        // ==========================================
        // TECHNIQUE: CRYPTOGRAPHIC ANONYMIZATION (KDF)
        // ==========================================
        // Simply hashing PII (like emails or phone numbers) with SHA-256 is INSECURE because
        // low-entropy data can be easily brute-forced (billions of hashes/sec on modern GPUs).
        // To properly anonymize PII for external SDKs without a true Token Vault, we must use a
        // Key Derivation Function (KDF) like PBKDF2. This introduces "computational cost",
        // making brute-force mathematically unfeasible.

        val emailArray = appData.gdprPii.directIdentifiers.personalEmail.getDataToMask()
        // The salt should ideally be randomly generated per user and stored securely.
        // For demonstration, we use the device-specific SSAID as a static salt.
        val salt = appData.deviceTelemetry.androidSsaid

        // Use PBKDF2 with 10,000+ iterations instead of a single-pass SHA-256
        val anonymizedId = DataMaskingUtils.generatePbkdf2Hash(emailArray, salt)

        // MEMORY PROTECTION: Scrub the CharArray from memory after use!
        appData.gdprPii.directIdentifiers.personalEmail.wipe()

        // ==========================================
        // EDUCATIONAL NOTE: THIS IS NOT TOKENIZATION
        // ==========================================
        // Do not confuse Hashing/KDF with Tokenization.
        // - KDF (Used here): A deterministic, irreversible mathematical function.
        // - TRUE TOKENIZATION: Replaces data with a completely random string (Token) generated
        //   by an isolated Data Vault. There is NO mathematical relationship between the Token
        //   and the original data. Tokenization is required for PCI-DSS (payments), while
        //   costly hashing (KDF) is often used for GDPR (analytics anonymization).

        // Keep the pseudonymous sample local; do not print it or send it to an external service.
        if (anonymizedId.isNotEmpty()) {
            SecureLog.i("SecureSDK", "Pseudonymization sample prepared; no external SDK request was sent")
        }
    }

    /**
     * VECTOR 5: WEBVIEW CONSOLE
     * WHY IT'S DANGEROUS: Modern apps use WebViews for hybrid flows (OAuth, Payments).
     * If the JavaScript code calls `console.log("Token: " + token)`, the Android `WebChromeClient`
     * will catch this and print it to the native Logcat, bridging the web vulnerability into Android.
     */
    private fun secureWebViewConsoleLeak(appData: MasterclassData) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val webView = WebView(context)
            webView.settings.javaScriptEnabled = true

            // HOW WE FIX IT: Keyword Filtering in the Native Bridge
            webView.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                    val msg = consoleMessage.message().uppercase()

                    // ==========================================
                    // EDUCATIONAL: WHITELIST vs BLACKLIST (Positive vs Negative Security Model)
                    // ==========================================
                    // ❌ BLACKLIST (Negative Security): Blocking known bad terms (e.g., "cookie", "token").
                    // Flaw: Attackers can easily bypass this using obfuscation or new variable names (e.g., "c00kie", "SessionID").
                    //
                    // ✅ WHITELIST (Positive Security): Allowing ONLY known good patterns.
                    // Advantage: Default Deny. Anything that doesn't strictly match the allowed pattern is dropped.
                    // This is the fundamental principle of Zero Trust and Defense-in-Depth.

                    // Implementation: We only allow logs that explicitly start with known safe prefixes.
                    val safeWhitelistRegex = Regex("^UI_STATE: RENDERED SUCCESSFULLY$")

                    // Default Deny mechanism
                    if (!safeWhitelistRegex.matches(msg)) {
                        SecureLog.w("SecureWebView", "Blocked unknown WebView console message (Not in Whitelist).")
                        return true // Returning true tells the system "I handled this, do not print it."
                    }

                    if (BuildConfig.DEBUG) {
                        SecureLog.dStrict("SecureWebView", "Allowed fixed UI_STATE console marker")
                    }
                    return true
                }
            }

            val cookie = appData.networkSession.webViewSessionCookie
            val refreshToken = appData.networkSession.oAuth2RefreshToken
            val html = """
                <html><body>
                <script>
                    // These logs will be successfully BLOCKED by our WebChromeClient filter.
                    console.log("DEBUG: Restoring session with Cookie: $cookie");
                    console.log("DEBUG: Auth Refresh Token: $refreshToken");
                    // This innocent log will pass through the filter.
                    console.log("UI_STATE: RENDERED SUCCESSFULLY");
                </script>
                </body></html>
            """.trimIndent()
            webView.loadData(html, "text/html", "UTF-8")
        }
    }
}

