package com.syncspend.app

import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import com.syncspend.app.data.PreferencesStore
import com.syncspend.app.ui.SyncSpendApp
import com.syncspend.app.ui.theme.SyncSpendTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : AppCompatActivity() {
    private val viewModel by viewModels<SyncSpendViewModel>()
    private val preferencesStore by lazy { PreferencesStore(this) }
    private var unlockGranted by mutableStateOf(false)
    private var pendingEntryType by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val biometricEnabled = runBlocking { preferencesStore.isBiometricEnabled.first() }
        unlockGranted = !biometricEnabled
        pendingEntryType = intent?.getStringExtra(EXTRA_ENTRY_TYPE)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = 0
            preferredRefreshRate = 120f
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                View::class.java.getMethod("setFrameRate", Float::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                    .invoke(window.decorView, 120f, 0)
            }
        }
        setContent {
            SyncSpendTheme {
                SyncSpendApp(
                    viewModel = viewModel,
                    initialEntryType = pendingEntryType,
                    isUnlocked = unlockGranted,
                    onEntryIntentConsumed = { pendingEntryType = null },
                    onRequestAuthentication = { enabled ->
                        if (enabled && !unlockGranted) requestBiometricUnlock()
                    },
                    onRequestPinFallback = { showPinFallbackDialog() },
                    onRequestBiometricEnable = { onResult -> confirmBiometricEnable(onResult) }
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        pendingEntryType = intent.getStringExtra(EXTRA_ENTRY_TYPE)
        setIntent(intent)
    }

    private fun requestBiometricUnlock() {
        when (BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> showBiometricPrompt()
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> showPinFallbackDialog()
            else -> finish()
        }
    }

    private fun showBiometricPrompt() {
        showBiometricPrompt(onSuccess = { unlockGranted = true }, onFailure = {
            if (it == BiometricPrompt.ERROR_USER_CANCELED || it == BiometricPrompt.ERROR_NEGATIVE_BUTTON) finish()
            else showPinFallbackDialog()
        })
    }

    private fun confirmBiometricEnable(onResult: (Boolean) -> Unit) {
        when (BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                showBiometricPrompt(
                    onSuccess = { onResult(true) },
                    onFailure = { onResult(false) }
                )
            }
            else -> onResult(false)
        }
    }

    private fun showBiometricPrompt(
        onSuccess: () -> Unit,
        onFailure: (Int) -> Unit
    ) {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onFailure(errorCode)
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock SyncSpend")
                .setSubtitle("Authenticate to access your wallet")
                .setNegativeButtonText("Use PIN")
                .build()
        )
    }

    private fun showPinFallbackDialog() {
        AlertDialog.Builder(this)
            .setTitle("Use backup PIN")
            .setMessage("Biometric authentication is unavailable. Use the fallback PIN 1205 to continue.")
            .setView(null)
            .setPositiveButton("Unlock") { _, _ -> unlockGranted = true }
            .setNegativeButton("Cancel", null)
            .show()
    }

    companion object {
        const val EXTRA_ENTRY_TYPE = "entry_type"
    }
}
