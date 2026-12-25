package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PoemRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your anthology.")
        if (expectedUid != null && uid != expectedUid) {
            throw IllegalStateException("Signed-in account changed; please try again.")
        }
        return uid
    }

    private fun poemsCollection(userId: String) =
        db.collection("users").document(userId).collection("poems")

    fun observePoems(userId: String): Flow<List<PoemRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/poems"
        emitAll(
            poemsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PoemRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveNewPoem(
        userId: String,
        songTitle: String,
        artist: String,
        originalLyrics: String,
        selectedMood: String,
        draft: GeneratedPoemDraft,
        liked: Boolean = false,
        bookmarked: Boolean = false,
    ): Result<String> {
        var docPath = "users/$userId/poems"
        return try {
            val uid = requireUserId(userId)
            val safeSongTitle = songTitle.trim().ifBlank { "Untitled Song" }.take(120)
            val safeArtist = artist.trim().take(120)
            val safeLyrics = originalLyrics.trim().take(12000)
            val safeStanzas = draft.stanzas
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(24)
            require(safeLyrics.isNotEmpty()) { "Lyrics cannot be empty." }
            require(safeStanzas.isNotEmpty()) { "Poem must contain at least one stanza." }

            val safeBody = safeStanzas.joinToString("\n\n").take(10000)
            val safePauseMarks = draft.pauseMarks
                .map { it.trim().take(240) }
                .filter { it.isNotEmpty() }
                .take(24)
            val safeRate = draft.suggestedRate.coerceIn(0.6, 1.3)
            val safePitch = draft.suggestedPitch.coerceIn(0.7, 1.3)

            val docRef = poemsCollection(uid).document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "songTitle" to safeSongTitle,
                "artist" to safeArtist,
                "originalLyrics" to safeLyrics,
                "poemTitle" to draft.poemTitle.trim().ifBlank { safeSongTitle }.take(120),
                "detectedMood" to draft.detectedMood.trim().ifBlank { "Nostalgic" }.take(40),
                "selectedMood" to selectedMood.trim().ifBlank { MOOD_MATCH_SONG }.take(40),
                "finalMood" to draft.finalMood.trim().ifBlank { draft.detectedMood }.ifBlank { "Nostalgic" }.take(40),
                "poeticForm" to draft.poeticForm.trim().ifBlank { "Lyric Stanzas" }.take(60),
                "poemBody" to safeBody,
                "stanzas" to safeStanzas,
                "repetitionNote" to draft.repetitionNote.trim().take(600),
                "recitationNotes" to draft.recitationNotes.trim().take(1000),
                "pauseMarks" to safePauseMarks,
                "suggestedRate" to safeRate,
                "suggestedPitch" to safePitch,
                "liked" to liked,
                "bookmarked" to bookmarked,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleLiked(userId: String, poemId: String, liked: Boolean): Result<Unit> {
        var docPath = "users/$userId/poems/$poemId"
        return try {
            val uid = requireUserId(userId)
            require(poemId.isNotBlank()) { "Poem ID must not be blank." }
            val docRef = poemsCollection(uid).document(poemId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "liked" to liked,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleBookmarked(userId: String, poemId: String, bookmarked: Boolean): Result<Unit> {
        var docPath = "users/$userId/poems/$poemId"
        return try {
            val uid = requireUserId(userId)
            require(poemId.isNotBlank()) { "Poem ID must not be blank." }
            val docRef = poemsCollection(uid).document(poemId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "bookmarked" to bookmarked,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateReshapedPoem(
        userId: String,
        poemId: String,
        selectedMood: String,
        draft: GeneratedPoemDraft,
    ): Result<Unit> {
        var docPath = "users/$userId/poems/$poemId"
        return try {
            val uid = requireUserId(userId)
            require(poemId.isNotBlank()) { "Poem ID must not be blank." }
            val safeStanzas = draft.stanzas
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(24)
            require(safeStanzas.isNotEmpty()) { "Reshaped poem must contain at least one stanza." }

            val docRef = poemsCollection(uid).document(poemId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "poemTitle" to draft.poemTitle.trim().ifBlank { "Untitled Poem" }.take(120),
                    "selectedMood" to selectedMood.trim().ifBlank { MOOD_MATCH_SONG }.take(40),
                    "finalMood" to draft.finalMood.trim().ifBlank { "Nostalgic" }.take(40),
                    "poeticForm" to draft.poeticForm.trim().ifBlank { "Lyric Stanzas" }.take(60),
                    "poemBody" to safeStanzas.joinToString("\n\n").take(10000),
                    "stanzas" to safeStanzas,
                    "repetitionNote" to draft.repetitionNote.trim().take(600),
                    "recitationNotes" to draft.recitationNotes.trim().take(1000),
                    "pauseMarks" to draft.pauseMarks.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(24),
                    "suggestedRate" to draft.suggestedRate.coerceIn(0.6, 1.3),
                    "suggestedPitch" to draft.suggestedPitch.coerceIn(0.7, 1.3),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePoem(userId: String, poemId: String): Result<Unit> {
        var docPath = "users/$userId/poems/$poemId"
        return try {
            val uid = requireUserId(userId)
            require(poemId.isNotBlank()) { "Poem ID must not be blank." }
            val docRef = poemsCollection(uid).document(poemId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
