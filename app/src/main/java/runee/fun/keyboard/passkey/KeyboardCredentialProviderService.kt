package runee.`fun`.keyboard.passkey

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePublicKeyCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CreateEntry
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import android.os.OutcomeReceiver
import android.util.Log
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import runee.`fun`.keyboard.R
import runee.`fun`.keyboard.data.PasskeyAllowlist
import runee.`fun`.keyboard.data.SettingsRepository
import runee.`fun`.keyboard.data.WebAuthn

/**
 * Keyboard sebagai penyedia passkey Android (Credential Manager, Android 14+).
 * Hanya TYPE_PUBLIC_KEY_CREDENTIAL. Fase query di sini; pembuatan/pemakaian
 * passkey terjadi di [PasskeyActivity] setelah verifikasi biometrik/PIN.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class KeyboardCredentialProviderService : CredentialProviderService() {

    private companion object {
        const val TAG = "KeyboardPasskey"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val settingsRepository by lazy { SettingsRepository(applicationContext) }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>
    ) {
        if (request !is BeginCreatePublicKeyCredentialRequest) {
            callback.onError(CreateCredentialUnknownException())
            return
        }
        val entry = CreateEntry(
            accountName = getString(R.string.passkey_provider_account),
            pendingIntent = pendingIntent(PasskeyActivity.ACTION_CREATE, request.requestJson.hashCode())
        )
        callback.onResult(BeginCreateCredentialResponse(listOf(entry)))
    }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>
    ) {
        val options = request.beginGetCredentialOptions
            .filterIsInstance<BeginGetPublicKeyCredentialOption>()
        if (options.isEmpty()) {
            callback.onError(GetCredentialUnknownException())
            return
        }
        if (cancellationSignal.isCanceled) return
        val job = scope.launch {
            try {
                val records = settingsRepository.getPasskeys()
                // Host origin browser istimewa, untuk rpId permintaan yang
                // kosong (opsional di WebAuthn). Tanpa allowlist cocok,
                // origin null dan pencocokan jatuh ke allowCredentials.
                val originHost = runCatching {
                    val custom = runCatching {
                        settingsRepository.getCustomPasskeyAllowlist()
                    }.getOrDefault(emptyList())
                    val allowlistJson = PasskeyAllowlist.toPrivilegedAllowlistJson(
                        PasskeyAllowlist.merged(custom)
                    )
                    request.callingAppInfo?.getOrigin(allowlistJson)
                        ?.let { URL(it).host?.lowercase() }
                }.getOrNull()
                val entries = options.flatMap { option ->
                    val parsed = WebAuthn.parseGetOptions(option.requestJson)
                    val matched = records.filter { record ->
                        WebAuthn.matchesGetRequest(
                            recordRpId = record.rpId,
                            recordCredentialId = record.credentialId,
                            options = parsed,
                            originHost = originHost
                        )
                    }
                    // Diagnostik aman: hanya hitungan dan keberadaan field,
                    // tanpa nama pengguna, credential ID, atau kunci.
                    Log.i(
                        TAG,
                        "get query: rpIdPresent=${parsed.rpId.isNotEmpty()} " +
                            "allowCount=${parsed.allowCredentialIds.size} " +
                            "originHostPresent=${originHost != null} " +
                            "records=${records.size} matched=${matched.size}"
                    )
                    matched.map { record ->
                        PublicKeyCredentialEntry(
                            context = applicationContext,
                            username = record.userName.ifBlank { record.rpId },
                            pendingIntent = pendingIntent(
                                PasskeyActivity.ACTION_GET,
                                record.credentialId.hashCode(),
                                record.credentialId
                            ),
                            beginGetPublicKeyCredentialOption = option,
                            displayName = record.userDisplayName
                                .ifBlank { record.userName }
                                .ifBlank { record.rpId }
                        )
                    }
                }
                if (!cancellationSignal.isCanceled) {
                    callback.onResult(BeginGetCredentialResponse(entries))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "get query gagal: ${e.javaClass.simpleName}")
                if (!cancellationSignal.isCanceled) {
                    callback.onError(GetCredentialUnknownException(e.message))
                }
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>
    ) {
        callback.onResult(null)
    }

    private fun pendingIntent(action: String, requestCode: Int, credentialId: String = ""): PendingIntent {
        val intent = Intent(action).setPackage(packageName).apply {
            if (credentialId.isNotEmpty()) putExtra(PasskeyActivity.EXTRA_CREDENTIAL_ID, credentialId)
        }
        return PendingIntent.getActivity(
            applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
