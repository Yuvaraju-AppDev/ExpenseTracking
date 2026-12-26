package com.example.expensetracking

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.expensetracking.core.ui.theme.ExpenseTheme
import com.example.expensetracking.feature.lock.AppLockManager
import com.example.expensetracking.feature.lock.LockScreen
import com.example.expensetracking.feature.lock.LockState
import com.example.expensetracking.navigation.DeepLink
import com.example.expensetracking.navigation.ExpenseApp
import kotlinx.coroutines.flow.MutableStateFlow
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** FragmentActivity (not ComponentActivity) because BiometricPrompt needs it. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject lateinit var appLockManager: AppLockManager

    /** Screen requested by a notification tap; the lock screen still covers it until unlocked. */
    private val deepLink = MutableStateFlow<DeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Blocks screenshots, screen recording and the preview in the recent-apps switcher.
        // Debug builds skip it so the UI can be screenshot-tested; release builds always have it.
        val isDebugBuild = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!isDebugBuild) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) deepLink.value = DeepLink.from(intent)

        setContent {
            ExpenseTheme {
                val lockState by appLockManager.state.collectAsStateWithLifecycle()
                val locked = lockState != LockState.UNLOCKED
                val pendingDeepLink by deepLink.collectAsStateWithLifecycle()

                Box(Modifier.fillMaxSize()) {
                    // The app stays composed underneath so navigation state survives a lock,
                    // but while locked it is hidden from accessibility services and covered.
                    ExpenseApp(
                        onLockNow = appLockManager::lockNow,
                        deepLink = pendingDeepLink,
                        onDeepLinkHandled = { deepLink.value = null },
                        modifier = if (locked) Modifier.clearAndSetSemantics { } else Modifier,
                    )
                    when (lockState) {
                        LockState.CHECKING -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {}
                        LockState.LOCKED -> LockScreen()
                        LockState.UNLOCKED -> Unit
                    }
                    BackHandler(enabled = locked) { finish() }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        DeepLink.from(intent)?.let { deepLink.value = it }
    }
}
