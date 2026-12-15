package com.devbytes.vixplayer.app.ui.settings

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.ui.common.DurationText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devbytes.vixplayer.app.data.repository.PrivateItem
import com.devbytes.vixplayer.app.data.repository.PrivateVault
import com.devbytes.vixplayer.app.data.repository.UnlockResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class VaultMode { SETUP, SHOW_RECOVERY, LOCKED, RECOVERY, UNLOCKED }

data class PrivateUiState(
    val mode: VaultMode = VaultMode.LOCKED,
    val items: List<PrivateItem> = emptyList(),
    val error: String? = null,
    /** Shown once, immediately after PIN setup. */
    val recoveryCode: String? = null,
    /** A one-off toast (e.g. the result of unhiding); cleared once shown. */
    val message: String? = null,
    /** Too many wrong tries: unlocking is off until the wait shown in [error] runs out. */
    val lockedOut: Boolean = false,
)

@HiltViewModel
class PrivateFolderViewModel @Inject constructor(
    private val vault: PrivateVault,
) : ViewModel() {

    private val _state = MutableStateFlow(PrivateUiState())
    val state: StateFlow<PrivateUiState> = _state.asStateFlow()

    private var lockoutJob: Job? = null

    init {
        viewModelScope.launch {
            val hasPin = vault.hasPin()
            _state.value = _state.value.copy(
                mode = if (hasPin) VaultMode.LOCKED else VaultMode.SETUP,
            )
            if (hasPin) showLockout()
        }
    }

    /** Counts down an active lockout in [PrivateUiState.error], then turns unlocking back on. */
    private suspend fun showLockout(): Boolean {
        if (vault.lockoutRemainingMs() <= 0) return false
        lockoutJob?.cancel()
        lockoutJob = viewModelScope.launch {
            while (true) {
                val left = vault.lockoutRemainingMs()
                if (left <= 0) break
                _state.value = _state.value.copy(
                    lockedOut = true,
                    error = AppText.get(R.string.too_many_wrong_tries_try_again_in, waitLabel(left)),
                )
                delay(1_000)
            }
            _state.value = _state.value.copy(lockedOut = false, error = null)
        }
        return true
    }

    private fun waitLabel(ms: Long): String {
        val seconds = (ms + 999) / 1_000
        return if (seconds < 60) DurationText.seconds(seconds) else DurationText.minutes((seconds + 59) / 60)
    }

    /** Set the first PIN (or a replacement after recovery). Shows the recovery code once. */
    fun submitNewPin(pin: String, confirm: String) {
        if (pin.length < 4) {
            _state.value = _state.value.copy(error = AppText.get(R.string.pin_must_be_at_least_4_digits))
            return
        }
        if (pin != confirm) {
            _state.value = _state.value.copy(error = AppText.get(R.string.pins_don_t_match))
            return
        }
        viewModelScope.launch {
            val recovery = vault.setPin(pin)
            _state.value = _state.value.copy(
                mode = VaultMode.SHOW_RECOVERY,
                recoveryCode = recovery,
                error = null,
            )
        }
    }

    /** Dismiss the recovery-code screen and enter the unlocked vault. */
    fun acknowledgeRecovery() {
        _state.value = _state.value.copy(recoveryCode = null)
        loadUnlocked()
    }

    fun unlock(pin: String) {
        viewModelScope.launch {
            when (vault.verifyPin(pin)) {
                UnlockResult.OK -> loadUnlocked()
                UnlockResult.WRONG -> if (!showLockout()) {
                    _state.value = _state.value.copy(error = AppText.get(R.string.wrong_pin))
                }
                UnlockResult.LOCKED_OUT -> showLockout()
                UnlockResult.NO_PIN -> _state.value = _state.value.copy(mode = VaultMode.SETUP)
            }
        }
    }

    fun startRecovery() {
        _state.value = _state.value.copy(
            mode = VaultMode.RECOVERY,
            error = if (_state.value.lockedOut) _state.value.error else null,
        )
    }

    fun cancelRecovery() {
        _state.value = _state.value.copy(
            mode = VaultMode.LOCKED,
            error = if (_state.value.lockedOut) _state.value.error else null,
        )
    }

    /** A correct recovery code lets the user set a fresh PIN. */
    fun submitRecovery(code: String) {
        viewModelScope.launch {
            when (vault.verifyRecovery(code)) {
                UnlockResult.OK -> _state.value =
                    _state.value.copy(mode = VaultMode.SETUP, error = null)
                UnlockResult.LOCKED_OUT -> showLockout()
                else -> if (!showLockout()) {
                    _state.value = _state.value.copy(error = AppText.get(R.string.wrong_recovery_code))
                }
            }
        }
    }

    fun unhide(item: PrivateItem) {
        viewModelScope.launch {
            val restored = vault.unhide(item)
            _state.value = _state.value.copy(
                items = vault.list(),
                message = if (restored) AppText.get(R.string.is_back_in_your_videos, item.displayName) else AppText.get(R.string.couldn_t_restore, item.displayName),
            )
        }
    }

    fun delete(item: PrivateItem) {
        viewModelScope.launch {
            vault.delete(item)
            loadUnlocked()
        }
    }

    fun consumeMessage() {
        _state.value = _state.value.copy(message = null)
    }

    /** Re-lock when leaving the screen, so returning requires the PIN again. */
    fun lock() {
        _state.value = _state.value.copy(mode = VaultMode.LOCKED, items = emptyList())
    }

    fun clearError() {
        if (_state.value.error != null && !_state.value.lockedOut) _state.value = _state.value.copy(error = null)
    }

    private fun loadUnlocked() {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                mode = VaultMode.UNLOCKED,
                items = vault.list(),
                error = null,
            )
        }
    }
}
