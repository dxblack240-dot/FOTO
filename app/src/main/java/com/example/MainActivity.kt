package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.astra.AstraScreen
import com.example.ai.astra.AstraViewModel
import com.example.ai.bridge.StudioEditAction
import com.example.ai.bridge.StudioTargetMedia
import com.example.ai.cli.GeminiCliScreen
import com.example.ai.cli.GeminiCliViewModel
import com.example.ai.configureAppCheck
import com.example.auth.GoogleAuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.editor.ui.PhotoEditorScreen
import com.example.editor.viewmodel.PhotoEditorViewModel
import com.example.ui.theme.LuminaPhotoTheme
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioObsidian
import com.example.video.model.StudioWorkspaceMode
import com.example.video.ui.VideoEditorScreen
import com.example.video.viewmodel.VideoEditorViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels
    configureAppCheck(this, intent)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      LuminaPhotoTheme {
        LuminaAppRoot()
      }
    }
  }
}

@Composable
private fun LuminaAppRoot() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  var isCheckingAutoSignIn by remember { mutableStateOf(currentUser == null) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
      if (auth.currentUser != null) {
        isCheckingAutoSignIn = false
      }
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  LaunchedEffect(Unit) {
    if (currentUser == null) {
      attemptAutoSignIn(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = {
          currentUser = Firebase.auth.currentUser
          isCheckingAutoSignIn = false
        },
        onUnauthenticated = {
          isCheckingAutoSignIn = false
        },
        scope = scope,
      )
    } else {
      isCheckingAutoSignIn = false
    }
  }

  val user = currentUser
  when {
    user == null && isCheckingAutoSignIn -> {
      Box(
        modifier = Modifier.fillMaxSize().background(StudioObsidian),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = StudioAmber)
      }
    }
    user == null -> {
      GoogleAuthScreen(
        onAuthSuccess = { currentUser = Firebase.auth.currentUser },
      )
    }
    else -> {
      val uid = user.uid
      key(uid) {
        var workspaceMode by rememberSaveable { mutableStateOf(StudioWorkspaceMode.PHOTO) }
        var hasActivatedVideo by rememberSaveable { mutableStateOf(false) }

        val photoViewModel: PhotoEditorViewModel = viewModel(key = uid)
        val cliViewModel: GeminiCliViewModel = viewModel(key = "cli_$uid")
        val astraViewModel: AstraViewModel = viewModel(key = "astra_$uid")

        if (workspaceMode != StudioWorkspaceMode.PHOTO) {
          hasActivatedVideo = true
        }

        val videoViewModel: VideoEditorViewModel? =
          if (hasActivatedVideo) {
            viewModel(key = "video_$uid")
          } else {
            null
          }

        val photoState by photoViewModel.uiState.collectAsStateWithLifecycle()
        val videoState = videoViewModel?.uiState?.collectAsStateWithLifecycle()?.value

        val switchMode: (StudioWorkspaceMode) -> Unit = { nextMode ->
          if (workspaceMode == StudioWorkspaceMode.VIDEO && nextMode != StudioWorkspaceMode.VIDEO) {
            videoViewModel?.pauseIfPlayingForModeSwitch()
          }
          if (nextMode != StudioWorkspaceMode.PHOTO) {
            hasActivatedVideo = true
          }
          workspaceMode = nextMode
        }

        val executeAiAction: (StudioEditAction) -> String = { action ->
          when (action.target) {
            StudioTargetMedia.PHOTO -> photoViewModel.applyExternalAiAction(action)
            StudioTargetMedia.VIDEO -> {
              if (videoViewModel != null) {
                videoViewModel.applyExternalAiAction(action)
              } else {
                hasActivatedVideo = true
                "Mengaktifkan editor video… ulangi perintah setelah video termuat."
              }
            }
          }
        }

        BackHandler(enabled = workspaceMode != StudioWorkspaceMode.PHOTO) {
          switchMode(StudioWorkspaceMode.PHOTO)
        }

        when (workspaceMode) {
          StudioWorkspaceMode.PHOTO -> {
            PhotoEditorScreen(
              currentUserId = uid,
              userDisplayName = user.displayName ?: "Pengguna Studio",
              userEmail = user.email,
              onSignOut = {
                signOut(
                  credentialManager = credentialManager,
                  scope = scope,
                  onSignOutComplete = { currentUser = null },
                )
              },
              onSwitchMode = switchMode,
              viewModel = photoViewModel,
            )
          }

          StudioWorkspaceMode.VIDEO -> {
            if (videoViewModel != null) {
              VideoEditorScreen(
                viewModel = videoViewModel,
                onSwitchMode = switchMode,
              )
            }
          }

          StudioWorkspaceMode.GEMINI_CLI -> {
            GeminiCliScreen(
              viewModel = cliViewModel,
              photoStateProvider = { photoState },
              videoStateProvider = { videoState },
              onExecuteAction = executeAiAction,
              onSwitchMode = switchMode,
            )
          }

          StudioWorkspaceMode.ASTRA -> {
            AstraScreen(
              viewModel = astraViewModel,
              photoStateProvider = { photoState },
              videoStateProvider = { videoState },
              onExecuteAction = executeAiAction,
              onSwitchMode = switchMode,
            )
          }
        }
      }
    }
  }
}
