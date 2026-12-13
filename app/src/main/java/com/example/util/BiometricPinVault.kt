package com.example.util

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.annotation.RequiresApi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Wraps the shared [AppLock] PIN with an Android Keystore key that requires
 * biometric authentication. The PIN itself is never stored in plaintext and
 * cannot be decrypted without a successful biometric prompt.
 */
object BiometricPinVault {
    private const val PREFS = "biometric_lock_prefs"
    private const val KEY_WRAPPED = "wrapped_pin"
    private const val KEY_IV = "wrapped_pin_iv"
    private const val KEY_ALIAS = "nj_biometric_pin_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean {
        val p = prefs(context)
        return p.contains(KEY_WRAPPED) && p.contains(KEY_IV)
    }

    fun isSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val pm = context.packageManager
        val hardware = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                pm.hasSystemFeature(PackageManager.FEATURE_FACE))
        if (!hardware) return false
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceSecure
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        }
    }

    /** Called after a PIN change/reset: the old wrapped PIN is no longer valid. */
    fun onPinChanged(context: Context) = clear(context)

    fun enable(activity: Activity, pin: String, onResult: (Boolean, String?) -> Unit) {
        if (!isSupported(activity)) {
            onResult(false, "Fingerprint unlock is not available on this device")
            return
        }
        val cipher = runCatching {
            deleteKey()
            createCipherForEncrypt()
        }.getOrElse {
            onResult(false, "Could not create a secure key")
            return
        }
        authenticateWithCipher(
            activity = activity,
            cipher = cipher,
            title = "Enable fingerprint unlock",
            subtitle = "Authenticate to protect your Vault PIN",
            onSuccess = { authorizedCipher ->
                runCatching {
                    val encrypted = authorizedCipher.doFinal(pin.toByteArray(Charsets.UTF_8))
                    prefs(activity).edit()
                        .putString(KEY_WRAPPED, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                        .putString(KEY_IV, Base64.encodeToString(authorizedCipher.iv, Base64.NO_WRAP))
                        .apply()
                    onResult(true, null)
                }.getOrElse {
                    clear(activity)
                    onResult(false, "Could not save fingerprint unlock")
                }
            },
            onError = { message ->
                clear(activity)
                onResult(false, message)
            }
        )
    }

    fun authenticate(
        activity: Activity,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isEnabled(activity)) {
            onError("Fingerprint unlock is not enabled")
            return
        }
        val cipher = runCatching {
            val p = prefs(activity)
            val iv = Base64.decode(p.getString(KEY_IV, null) ?: "", Base64.NO_WRAP)
            val encrypted = Base64.decode(p.getString(KEY_WRAPPED, null) ?: "", Base64.NO_WRAP)
            val key = loadKey() ?: error("Missing key")
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            } to encrypted
        }.getOrElse {
            clear(activity)
            onError("Fingerprint unlock needs to be set up again")
            return
        }
        val (decryptCipher, encrypted) = cipher
        authenticateWithCipher(
            activity = activity,
            cipher = decryptCipher,
            title = "Unlock Vault",
            subtitle = "Use your fingerprint",
            onSuccess = { authorizedCipher ->
                runCatching {
                    val pin = String(authorizedCipher.doFinal(encrypted), Charsets.UTF_8)
                    onSuccess(pin)
                }.getOrElse {
                    clear(activity)
                    onError("Fingerprint unlock failed; use your PIN")
                }
            },
            onError = { message ->
                if (itLooksPermanentlyInvalid(message)) clear(activity)
                onError(message)
            }
        )
    }

    private fun itLooksPermanentlyInvalid(message: String): Boolean =
        message.contains("invalidated", ignoreCase = true) ||
            message.contains("changed", ignoreCase = true) ||
            message.contains("reset", ignoreCase = true)

    private fun authenticateWithCipher(
        activity: Activity,
        cipher: Cipher,
        title: String,
        subtitle: String,
        onSuccess: (Cipher) -> Unit,
        onError: (String) -> Unit
    ) {
        BiometricApi28.prompt(activity, cipher, title, subtitle, onSuccess, onError)
    }

    private fun loadKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        ks.getKey(KEY_ALIAS, null) as? SecretKey
    }.getOrNull()

    private fun deleteKey() {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        }
    }

    private fun createCipherForEncrypt(): Cipher {
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        kg.init(spec)
        kg.generateKey()
        val key = loadKey() ?: error("Key generation failed")
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private object BiometricApi28 {
        fun prompt(
            activity: Activity,
            cipher: Cipher,
            title: String,
            subtitle: String,
            onSuccess: (Cipher) -> Unit,
            onError: (String) -> Unit
        ) {
            val executor = java.util.concurrent.Executor { command ->
                Handler(Looper.getMainLooper()).post(command)
            }
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val authorized = result.cryptoObject?.cipher ?: cipher
                    onSuccess(authorized)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errString.toString())
                }

                override fun onAuthenticationFailed() {
                    // Keep the prompt open; the user can try again.
                }
            }
            val prompt = BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Cancel", activity.mainExecutor) { _, _ -> }
                .build()
            prompt.authenticate(BiometricPrompt.CryptoObject(cipher), CancellationSignal(), executor, callback)
        }
    }


}
