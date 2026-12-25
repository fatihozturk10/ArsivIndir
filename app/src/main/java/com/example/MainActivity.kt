package com.example

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.ArsivIndirRoot
import com.example.ui.BrowserViewModel
import com.example.ui.MainViewModel
import com.example.ui.theme.ArsivIndirTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as ArsivIndirApp
        MainViewModel.Factory(app, app.container)
    }

    private val browserViewModel: BrowserViewModel by viewModels {
        val app = application as ArsivIndirApp
        BrowserViewModel.Factory(app, app.container)
    }

    private var incomingShareCounter by mutableIntStateOf(0)
    private var isInPipMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            isInPipMode = isInPictureInPictureMode
        }

        setContent {
            ArsivIndirTheme {
                ArsivIndirRoot(
                    viewModel = viewModel,
                    browserViewModel = browserViewModel,
                    incomingShareCounter = incomingShareCounter,
                    isInPipMode = isInPipMode
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.onSharedTextReceived(sharedText)
                incomingShareCounter++
            }
        }
    }
}
