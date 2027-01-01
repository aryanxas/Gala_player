package com.example

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import android.view.ViewGroup
import com.example.online.ChosicPlaylistGenerator
import com.example.ui.GalaApp
import com.example.ui.viewmodel.GalaViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: GalaViewModel by viewModels()
    private val incomingAudioUri = mutableStateOf<Uri?>(null)
    private val incomingSharedUrl = mutableStateOf<String?>(null)
    private val incomingNavDestination = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        handleIntent(intent)
        setContent {
            GalaApp(
                viewModel = viewModel,
                incomingAudioUri = incomingAudioUri.value,
                onConsumeIncomingUri = { incomingAudioUri.value = null },
                incomingSharedUrl = incomingSharedUrl.value,
                onConsumeIncomingSharedUrl = { incomingSharedUrl.value = null },
                incomingNavDestination = incomingNavDestination.value,
                onConsumeIncomingNavDestination = { incomingNavDestination.value = null }
            )
        }
        (findViewById<ViewGroup>(android.R.id.content))?.let {
            ChosicPlaylistGenerator.attachHostContainer(it)
        }
    }

    override fun onStart() {
        super.onStart()
        (findViewById<ViewGroup>(android.R.id.content))?.let {
            ChosicPlaylistGenerator.attachHostContainer(it)
        }
    }

    override fun onDestroy() {
        (findViewById<ViewGroup>(android.R.id.content))?.let {
            ChosicPlaylistGenerator.detachHostContainer(it)
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        val navTarget = com.example.share.GalaNotificationRoutes.normalize(
            intent.getStringExtra(com.example.share.GalaNotificationRoutes.EXTRA_NAVIGATE_DESTINATION)
        )
        if (navTarget != null) {
            incomingNavDestination.value = navTarget
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                incomingAudioUri.value = intent.data
            }
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true || intent.hasExtra(Intent.EXTRA_TEXT)) {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                        ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                        ?: intent.clipData?.getItemAt(0)?.coerceToText(this)?.toString()
                    val url = com.example.share.ShareMediaLinkParser.extractFirstUrl(sharedText)
                    if (!url.isNullOrBlank()) {
                        incomingSharedUrl.value = url
                    }
                }
            }
        }
    }
}
