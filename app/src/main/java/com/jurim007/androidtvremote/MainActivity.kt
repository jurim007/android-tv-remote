package com.jurim007.androidtvremote

import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.ui.RemoteViewModel
import com.jurim007.androidtvremote.ui.RemoteScreen
import com.jurim007.androidtvremote.ui.theme.AndroidTvRemoteTheme

class MainActivity : ComponentActivity() {
    private val remoteViewModel by lazy { ViewModelProvider(this)[RemoteViewModel::class.java] }
    private val tvVolumeKeys = mutableSetOf<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        hideSystemBars()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)

        // Keep the launch window until Compose has applied the saved layout.
        var remoteReady = false
        val decorView = window.decorView
        decorView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!remoteReady) return false
                decorView.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        setContent {
            AndroidTvRemoteTheme {
                val layout by remoteViewModel.remoteLayout.collectAsStateWithLifecycle()
                layout?.let { savedLayout ->
                    RemoteScreen(
                        layout = savedLayout,
                        viewModel = remoteViewModel,
                        modifier = Modifier.fillMaxSize(),
                    )
                    SideEffect { remoteReady = true }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Dialogs and the keyboard can bring the bars back; hide them again on return.
        if (hasFocus) hideSystemBars()
    }

    /** Full screen: the status and navigation bars appear over the remote only when swiped in. */
    private fun hideSystemBars() {
        window.hideSystemBars()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val command = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> RemoteCommand.VolumeUp
            KeyEvent.KEYCODE_VOLUME_DOWN -> RemoteCommand.VolumeDown
            else -> return super.dispatchKeyEvent(event)
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    tvVolumeKeys.remove(event.keyCode)
                    if (remoteViewModel.canUsePhoneVolume()) tvVolumeKeys.add(event.keyCode)
                }
                if (event.keyCode in tvVolumeKeys) {
                    if (remoteViewModel.canUsePhoneVolume()) remoteViewModel.send(command)
                    return true
                }
            }
            KeyEvent.ACTION_UP -> if (tvVolumeKeys.remove(event.keyCode)) return true
        }
        return super.dispatchKeyEvent(event)
    }
}

/** Hides the status and navigation bars; a swipe from the edge shows them briefly over the content. */
internal fun android.view.Window.hideSystemBars() {
    WindowCompat.getInsetsController(this, decorView).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }
}
