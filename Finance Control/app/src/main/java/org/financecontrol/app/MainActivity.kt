package org.financecontrol.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import org.financecontrol.app.ui.FinanceControl
import java.util.Locale

class MainActivity : FragmentActivity() {
    private lateinit var model: FinanceModel
    private val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    override fun onCreate(savedInstanceState: Bundle?) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setRecentsScreenshotEnabledCompat()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model = ViewModelProvider(this)[FinanceModel::class.java]
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    model.unlock()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    model.authFinished()
                }
            },
        )
        setContent {
            FinanceControl(model) {
                val manager = BiometricManager.from(this)
                if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
                    model.authenticationUnavailable()
                } else if (model.authStarted()) {
                    val russian = resources.configuration.locales[0].language == Locale.forLanguageTag("ru").language
                    prompt.authenticate(
                        BiometricPrompt.PromptInfo.Builder()
                            .setTitle(getString(R.string.app_name))
                            .setSubtitle(if (russian) "Откройте финансовое хранилище" else "Unlock your financial records")
                            .setAllowedAuthenticators(authenticators)
                            .build(),
                    )
                }
            }
        }
    }

    private fun setRecentsScreenshotEnabledCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
    }

    override fun onStart() {
        super.onStart()
        model.foreground()
    }

    override fun onStop() {
        model.background()
        super.onStop()
    }
}
