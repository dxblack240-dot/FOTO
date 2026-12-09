package com.example.cloud

import android.content.Context
import com.example.R
import com.example.editor.model.EditorSnapshot
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudStudioRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id),
    ),
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
  }

  suspend fun upsertUserProfile(
    userId: String,
    displayName: String,
    photoUrl: String?,
  ): Result<Unit> {
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Sesi akun berubah; menolak akses lintas pengguna." }
      val safeName = displayName.trim().ifEmpty { "Pengguna Studio" }.take(80)
      val safePhoto = photoUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
      val docRef = db.collection("users").document(uid)
      val existing = docRef.get().await()
      if (!existing.exists()) {
        val createPayload =
          mapOf(
            "userId" to uid,
            "displayName" to safeName,
            "photoUrl" to safePhoto,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null } as Map<String, Any>
        docRef.set(createPayload).await()
      } else {
        val updatePayload =
          mapOf(
            "displayName" to safeName,
            "photoUrl" to safePhoto,
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null } as Map<String, Any>
        docRef.update(updatePayload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observePresets(userId: String): Flow<List<StudioPreset>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Sesi akun tidak cocok untuk membaca preset." }
    val path = "users/$uid/presets"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("presets")
        .orderBy("updatedAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            StudioPreset::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        },
    )
  }

  suspend fun savePreset(
    userId: String,
    title: String,
    snapshot: EditorSnapshot,
  ): Result<Unit> {
    val trimmedTitle = title.trim()
    val path = "users/$userId/presets"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Sesi akun berubah; menolak penulisan lintas pengguna." }
      require(trimmedTitle.length in 1..60) { "Nama preset harus 1–60 karakter." }
      val docRef = db.collection("users").document(uid).collection("presets").document()
      val payload = StudioPreset.buildCreatePayload(uid, trimmedTitle, snapshot)
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun renamePreset(
    userId: String,
    presetId: String,
    newTitle: String,
  ): Result<Unit> {
    val trimmed = newTitle.trim()
    val path = "users/$userId/presets/$presetId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Sesi akun berubah; menolak perubahan lintas pengguna." }
      require(presetId.isNotBlank()) { "ID preset tidak valid." }
      require(trimmed.length in 1..60) { "Nama preset harus 1–60 karakter." }
      val docRef = db.collection("users").document(uid).collection("presets").document(presetId)
      docRef.update(
        mapOf(
          "title" to trimmed,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deletePreset(
    userId: String,
    presetId: String,
  ): Result<Unit> {
    val path = "users/$userId/presets/$presetId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Sesi akun berubah; menolak penghapusan lintas pengguna." }
      require(presetId.isNotBlank()) { "ID preset tidak valid." }
      db.collection("users")
        .document(uid)
        .collection("presets")
        .document(presetId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }
}
