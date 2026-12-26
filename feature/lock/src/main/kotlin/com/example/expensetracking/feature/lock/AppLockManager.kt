package com.example.expensetracking.feature.lock

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.expensetracking.core.common.ApplicationScope
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class LockState { CHECKING, LOCKED, UNLOCKED }

/**
 * Decides when the app must be locked:
 * - on cold start (if app lock is enabled),
 * - when it returns from background after the configured timeout,
 * - when the user taps "Lock now".
 *
 * Uses [SystemClock.elapsedRealtime] so changing the phone's clock can't bypass the timeout.
 */
@Singleton
class AppLockManager @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) : DefaultLifecycleObserver {

    private val _state = MutableStateFlow(LockState.CHECKING)
    val state: StateFlow<LockState> = _state.asStateFlow()

    @Volatile private var preferences: UserPreferences? = null
    @Volatile private var backgroundedAt: Long? = null

    /** Call once from Application.onCreate (main thread). */
    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        scope.launch {
            preferencesRepository.preferences.collect { prefs ->
                val first = preferences == null
                preferences = prefs
                when {
                    !prefs.appLockEnabled -> _state.value = LockState.UNLOCKED
                    first -> _state.value = LockState.LOCKED
                }
            }
        }
    }

    fun unlock() {
        backgroundedAt = null
        _state.value = LockState.UNLOCKED
    }

    fun lockNow() {
        if (preferences?.appLockEnabled != false) _state.value = LockState.LOCKED
    }

    override fun onStop(owner: LifecycleOwner) {
        if (_state.value == LockState.UNLOCKED) backgroundedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart(owner: LifecycleOwner) {
        val prefs = preferences ?: return
        val leftAt = backgroundedAt ?: return
        if (!prefs.appLockEnabled) return
        val elapsedMs = SystemClock.elapsedRealtime() - leftAt
        if (elapsedMs >= prefs.autoLockTimeout.seconds * 1000L) {
            _state.value = LockState.LOCKED
        }
        backgroundedAt = null
    }
}
