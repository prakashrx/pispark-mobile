package io.github.prakashrx.pispark.lock

import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.prakashrx.pispark.R
import io.github.prakashrx.pispark.servers.Store

/**
 * Asks for the fingerprint (or the phone's screen lock) when the app opens, and again when it comes back
 * after more than [GRACE_MS] away. Off when the person turned it off or the phone has no screen lock.
 */
class Lock(
    private val activity: FragmentActivity,
    private val store: Store,
) : DefaultLifecycleObserver {
    var locked by mutableStateOf(false)
        private set

    private var unlockedOnce = false
    private var leftAt = 0L

    fun available(): Boolean = BiometricManager.from(activity).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    override fun onStart(owner: LifecycleOwner) {
        val away = SystemClock.elapsedRealtime() - leftAt
        if (store.saved.value.lock && available() && (!unlockedOnce || away > GRACE_MS)) {
            locked = true
            prompt()
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        leftAt = SystemClock.elapsedRealtime()
    }

    fun prompt() {
        val callback =
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked = false
                    unlockedOnce = true
                }
            }
        val info =
            BiometricPrompt.PromptInfo
                .Builder()
                .setTitle(activity.getString(R.string.lock_title))
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }

    private companion object {
        const val AUTHENTICATORS = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        const val GRACE_MS = 60_000L
    }
}
