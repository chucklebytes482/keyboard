package runee.`fun`.keyboard.passkey

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.domerrors.NotSupportedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.PendingIntentHandler
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.PasskeyAllowlist
import runee.`fun`.keyboard.data.SecretVault
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.WebAuthn
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * Fase pilihan penyedia passkey: verifikasi biometrik/PIN dulu, baru buat atau
 * pakai passkey ES256. Origin browser istimewa divalidasi lewat allowlist;
 * aplikasi native divalidasi lewat Digital Asset Links domain rpId.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class PasskeyActivity : FragmentActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent.action) {
            ACTION_CREATE -> handleCreate()
            ACTION_GET -> handleGet()
            else -> finish()
        }
    }

    private fun handleCreate() {
        val request = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)
        val calling = request?.callingRequest as? CreatePublicKeyCredentialRequest
        if (request == null || calling == null) {
            finishWithCreateError(SecurityError())
            return
        }
        scope.launch {
            try {
                val options = WebAuthn.parseCreationOptions(calling.requestJson)
                if (!options.supportsEs256) {
                    finishWithCreateError(NotSupportedError())
                    return@launch
                }
                val repository = SettingsRepository(applicationContext)
                val existingIds = withContext(Dispatchers.IO) {
                    repository.getPasskeys().map { it.credentialId }.toSet()
                }
                if (options.excludeCredentialIds.any { WebAuthn.b64Url(it) in existingIds }) {
                    finishWithCreateError(InvalidStateError())
                    return@launch
                }
                val origin = resolveOrigin(repository, request.callingAppInfo, options.rpId)
                    ?: run { finishWithCreateError(SecurityError()); return@launch }
                authenticate(getString(R.string.passkey_create_title, options.rpName)) {
                    scope.launch {
                        try {
                            val responseJson = withContext(Dispatchers.IO) {
                                val credentialId = WebAuthn.newCredentialId()
                                val keyPair = WebAuthn.newKeyPair()
                                val json = WebAuthn.attestationResponseJson(
                                    options, credentialId, keyPair, origin, calling.clientDataHash
                                )
                                repository.savePasskey(
                                    credentialId = WebAuthn.b64Url(credentialId),
                                    rpId = options.rpId,
                                    userName = options.userName,
                                    userDisplayName = options.userDisplayName,
                                    userHandle = WebAuthn.b64Url(options.userId),
                                    privateKeyPkcs8B64Url = WebAuthn.privateKeyPkcs8(keyPair)
                                )
                                json
                            }
                            val result = Intent()
                            PendingIntentHandler.setCreateCredentialResponse(
                                result, CreatePublicKeyCredentialResponse(responseJson)
                            )
                            setResult(Activity.RESULT_OK, result)
                            finish()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            finishWithCreateError(SecurityError())
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                finishWithCreateError(SecurityError())
            }
        }
    }

    private fun handleGet() {
        val request = PendingIntentHandler.retrieveProviderGetCredentialRequest(intent)
        val option = request?.credentialOptions
            ?.filterIsInstance<GetPublicKeyCredentialOption>()?.firstOrNull()
        val credentialId = intent.getStringExtra(EXTRA_CREDENTIAL_ID).orEmpty()
        if (request == null || option == null || credentialId.isEmpty()) {
            finishWithGetError(SecurityError())
            return
        }
        scope.launch {
            try {
                val options = WebAuthn.parseGetOptions(option.requestJson)
                val repository = SettingsRepository(applicationContext)
                val record = withContext(Dispatchers.IO) {
                    repository.getPasskeys().firstOrNull { it.credentialId == credentialId }
                }
                // rpId permintaan bisa kosong (opsional di WebAuthn); rpId
                // efektif lalu rpId rekaman terpilih, yang sudah dicocokkan
                // dengan host origin pada fase query.
                val effectiveRpId = options.rpId.ifEmpty { record?.rpId.orEmpty() }
                if (record == null ||
                    !record.rpId.equals(effectiveRpId, ignoreCase = true)
                ) {
                    finishWithGetError(SecurityError())
                    return@launch
                }
                val effectiveOptions = options.copy(rpId = effectiveRpId)
                val origin = resolveOrigin(repository, request.callingAppInfo, effectiveRpId)
                    ?: run { finishWithGetError(SecurityError()); return@launch }
                authenticate(getString(R.string.passkey_use_title, effectiveRpId)) {
                    scope.launch {
                        try {
                            val privateKeyCipher = record.privateKeyCipher
                            val responseJson = withContext(Dispatchers.IO) {
                                val privateKeyText = SecretVault.decryptSecretOrNull(privateKeyCipher)
                                    ?: return@withContext null
                                val signCount = repository.bumpPasskeySignCount(credentialId)
                                WebAuthn.assertionResponseJson(
                                    options = effectiveOptions,
                                    credentialId = WebAuthn.b64UrlDecode(credentialId),
                                    privateKey = WebAuthn.privateKeyFromStored(privateKeyText),
                                    userHandle = WebAuthn.b64UrlDecode(record.userHandle),
                                    origin = origin,
                                    clientDataHash = option.clientDataHash,
                                    signCount = signCount
                                )
                            } ?: run { finishWithGetError(SecurityError()); return@launch }
                            val result = Intent()
                            PendingIntentHandler.setGetCredentialResponse(
                                result, GetCredentialResponse(PublicKeyCredential(responseJson))
                            )
                            setResult(Activity.RESULT_OK, result)
                            finish()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            finishWithGetError(SecurityError())
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                finishWithGetError(SecurityError())
            }
        }
    }

    private fun authenticate(title: String, onSuccess: () -> Unit) {
        if (isFinishing || isDestroyed) return
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    setResult(Activity.RESULT_CANCELED)
                    finish()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(getString(R.string.passkey_verify_subtitle))
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }

    /**
     * Browser istimewa: origin dari sistem setelah allowlist cocok, host harus rpId/subdomain.
     * Aplikasi native: origin android:apk-key-hash setelah Digital Asset Links terbukti.
     */
    private suspend fun resolveOrigin(
        repository: SettingsRepository,
        callingAppInfo: CallingAppInfo,
        rpId: String
    ): String? {
        // Entri kustom pemilik dibaca dengan batas waktu wajar; bila gagal
        // atau lambat, hanya bawaan yang dipakai agar passkey tidak macet.
        val custom = withTimeoutOrNull(CUSTOM_ALLOWLIST_READ_TIMEOUT_MILLIS) {
            try {
                repository.getCustomPasskeyAllowlist()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }.orEmpty()
        val allowlistJson = PasskeyAllowlist.toPrivilegedAllowlistJson(
            PasskeyAllowlist.merged(custom)
        )
        val privilegedOrigin = runCatching {
            callingAppInfo.getOrigin(allowlistJson)
        }.getOrNull()
        if (privilegedOrigin != null) {
            val host = runCatching { URL(privilegedOrigin).host }.getOrNull()?.lowercase()
            return privilegedOrigin.takeIf {
                host != null && (host == rpId.lowercase() || host.endsWith(".${rpId.lowercase()}"))
            }
        }
        if (Build.VERSION.SDK_INT < 28) return null
        val fingerprints = callingAppInfo.signingInfo.apkContentsSigners.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString(":") { "%02X".format(it) }
        }
        val verified = withContext(Dispatchers.IO) {
            verifyDigitalAssetLinks(rpId, callingAppInfo.packageName, fingerprints)
        }
        if (!verified) return null
        val certHash = MessageDigest.getInstance("SHA-256")
            .digest(callingAppInfo.signingInfo.apkContentsSigners[0].toByteArray())
        return "android:apk-key-hash:${WebAuthn.b64Url(certHash)}"
    }

    private fun verifyDigitalAssetLinks(
        rpId: String,
        packageName: String,
        fingerprints: List<String>
    ): Boolean {
        var connection: HttpsURLConnection? = null
        return try {
            connection = URL("https://$rpId/.well-known/assetlinks.json")
                .openConnection() as HttpsURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.instanceFollowRedirects = false
            if (connection.responseCode != 200) return false
            val text = connection.inputStream.bufferedReader().use { reader ->
                val buf = CharArray(4096)
                val sb = StringBuilder()
                while (sb.length <= 65536) {
                    val read = reader.read(buf)
                    if (read < 0) break
                    sb.append(buf, 0, read)
                }
                if (sb.length > 65536) return false
                sb.toString()
            }
            val statements = JSONArray(text)
            for (i in 0 until statements.length()) {
                val statement = statements.optJSONObject(i) ?: continue
                val relations = statement.optJSONArray("relation") ?: continue
                var relationOk = false
                for (j in 0 until relations.length()) {
                    if (relations.optString(j) == "delegate_permission/common.get_login_creds") {
                        relationOk = true
                    }
                }
                if (!relationOk) continue
                val target = statement.optJSONObject("target") ?: continue
                if (target.optString("namespace") != "android_app") continue
                if (target.optString("package_name") != packageName) continue
                val certs = target.optJSONArray("sha256_cert_fingerprints") ?: continue
                for (j in 0 until certs.length()) {
                    if (certs.optString(j).uppercase() in fingerprints) return true
                }
            }
            false
        } catch (_: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    private fun finishWithCreateError(error: androidx.credentials.exceptions.domerrors.DomError) {
        val result = Intent()
        PendingIntentHandler.setCreateCredentialException(
            result, CreatePublicKeyCredentialDomException(error)
        )
        setResult(Activity.RESULT_OK, result)
        finish()
    }

    private fun finishWithGetError(error: androidx.credentials.exceptions.domerrors.DomError) {
        val result = Intent()
        PendingIntentHandler.setGetCredentialException(
            result, GetPublicKeyCredentialDomException(error)
        )
        setResult(Activity.RESULT_OK, result)
        finish()
    }

    companion object {
        const val ACTION_CREATE = "runee.fun.keyboard.passkey.CREATE"
        const val ACTION_GET = "runee.fun.keyboard.passkey.GET"
        const val EXTRA_CREDENTIAL_ID = "credential_id"

        private const val CUSTOM_ALLOWLIST_READ_TIMEOUT_MILLIS = 2_000L
    }
}
