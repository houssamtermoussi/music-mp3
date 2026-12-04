package com.musicmp3.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicmp3.app.ui.components.MiniPlayer
import com.musicmp3.app.ui.screens.AddLinkScreen
import com.musicmp3.app.ui.screens.PlaylistScreen
import com.musicmp3.app.ui.theme.MusicMp3Theme

class MainActivity : ComponentActivity() {
    private val viewModel: MusicViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.handleShareIntent(intent)

        setContent {
            MusicMp3Theme {
                val tracks by viewModel.tracks.collectAsStateWithLifecycle()
                val playerState by viewModel.playerState.collectAsStateWithLifecycle()
                val importState by viewModel.importState.collectAsStateWithLifecycle()
                var selectedTab by remember { mutableIntStateOf(0) }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(importState.message) {
                    val message = importState.message ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(message.text)
                    viewModel.clearMessage()
                    if (!message.isError) selectedTab = 0
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.LibraryMusic, contentDescription = null) },
                                label = { Text("Playlist") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.AddLink, contentDescription = null) },
                                label = { Text("Lien") }
                            )
                        }
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        val showMiniPlayer = playerState.currentTrackId != null ||
                            playerState.currentTitle.isNotBlank()
                        val contentModifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = if (showMiniPlayer) 96.dp else 0.dp)

                        when (selectedTab) {
                            0 -> PlaylistScreen(
                                tracks = tracks,
                                currentTrackId = playerState.currentTrackId,
                                onPlay = viewModel::play,
                                onDelete = viewModel::deleteTrack,
                                modifier = contentModifier
                            )
                            else -> AddLinkScreen(
                                state = importState,
                                onUrlChange = viewModel::onUrlChange,
                                onDownload = viewModel::downloadFromInput,
                                modifier = contentModifier
                            )
                        }

                        MiniPlayer(
                            state = playerState,
                            onPlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::skipNext,
                            onPrevious = viewModel::skipPrevious,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleShareIntent(intent)
    }
}
