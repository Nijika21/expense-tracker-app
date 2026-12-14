package com.nijika21.yourmoney.platform.biometric

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Platform hardware-only biometric helper (BIOMETRIC_STRONG; never falls back to device lock). */
@Singleton
class HardwareBiometricAuth @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun isStrongBiometricAvailable(): Boolean {
        val manager = context.getSystemService(BiometricManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            manager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        }
    }

    fun authenticate(
        activityContext: Context,
        title: String = "Buka Your Money",
        subtitle: String = "Gunakan sidik jari terdaftar",
        onSuccess: () -> Unit,
        onCancelOrError: () -> Unit,
    ): CancellationSignal {
        val signal = CancellationSignal()
        val executor = ContextCompat.getMainExecutor(activityContext)
        val builder = BiometricPrompt.Builder(activityContext)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButton("Pakai PIN", executor) { _, _ -> onCancelOrError() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(false)
        }

        val prompt = builder.build()
        prompt.authenticate(
            signal,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onCancelOrError()
                }
            },
        )
        return signal
    }
}
