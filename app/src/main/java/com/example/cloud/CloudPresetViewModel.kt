package com.example.cloud

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.editor.model.EditorSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudPresetsUiState {
  data object Loading : CloudPresetsUiState
  data class Success(val presets: List<StudioPreset>) : CloudPresetsUiState
  data class Error(val message: String) : CloudPresetsUiState
}

class CloudPresetViewModel(
  private val repository: CloudStudioRepository,
  private val currentUserId: String,
  initialDisplayName: String,
  initialPhotoUrl: String?,
) : ViewModel() {

  private val _isSaving = MutableStateFlow(false)
  val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

  val presetsState: StateFlow<CloudPresetsUiState> =
    repository
      .observePresets(currentUserId)
      .map<List<StudioPreset>, CloudPresetsUiState> { CloudPresetsUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing cloud presets", rootError)
        emit(
          CloudPresetsUiState.Error(
            rootError.localizedMessage ?: "Gagal menyinkronkan preset cloud.",
          ),
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = CloudPresetsUiState.Loading,
      )

  init {
    viewModelScope.launch {
      repository.upsertUserProfile(
        userId = currentUserId,
        displayName = initialDisplayName,
        photoUrl = initialPhotoUrl,
      )
    }
  }

  fun savePreset(
    title: String,
    snapshot: EditorSnapshot,
    onComplete: (Result<Unit>) -> Unit,
  ) {
    val trimmed = title.trim()
    if (trimmed.isEmpty() || trimmed.length > 60) {
      onComplete(Result.failure(IllegalArgumentException("Nama preset harus 1–60 karakter.")))
      return
    }
    viewModelScope.launch {
      _isSaving.value = true
      val res = repository.savePreset(currentUserId, trimmed, snapshot)
      _isSaving.value = false
      onComplete(res)
    }
  }

  fun renamePreset(
    presetId: String,
    newTitle: String,
    onComplete: (Result<Unit>) -> Unit,
  ) {
    val trimmed = newTitle.trim()
    if (trimmed.isEmpty() || trimmed.length > 60) {
      onComplete(Result.failure(IllegalArgumentException("Nama preset harus 1–60 karakter.")))
      return
    }
    viewModelScope.launch {
      val res = repository.renamePreset(currentUserId, presetId, trimmed)
      onComplete(res)
    }
  }

  fun deletePreset(
    presetId: String,
    onComplete: (Result<Unit>) -> Unit,
  ) {
    viewModelScope.launch {
      val res = repository.deletePreset(currentUserId, presetId)
      onComplete(res)
    }
  }

  private companion object {
    const val TAG = "CloudPresetVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
