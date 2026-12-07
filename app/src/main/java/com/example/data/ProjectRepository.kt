package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.VideoProject
import com.example.model.ViralCut
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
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

class ProjectRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Você precisa estar conectado com o Google para salvar projetos.")

    fun observeProjects(userId: String): Flow<List<VideoProject>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Usuário autenticado divergente." }
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCuts(userId: String, projectId: String): Flow<List<ViralCut>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Usuário autenticado divergente." }
        require(projectId.isNotBlank()) { "ID do projeto inválido." }
        val path = "users/$uid/projects/$projectId/cuts"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("projects")
                .document(projectId)
                .collection("cuts")
                .orderBy("viralScore", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ViralCut::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProjectWithCuts(
        project: VideoProject,
        cuts: List<ViralCut>
    ): Result<Pair<String, List<String>>> {
        var logPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects"
        return try {
            val uid = requireUserId()
            val projectRef = db.collection("users")
                .document(uid)
                .collection("projects")
                .document()
            val projectId = projectRef.id
            logPath = projectRef.path

            val batch = db.batch()
            batch.set(projectRef, project.toCreateMap(uid))

            val cutIds = mutableListOf<String>()
            cuts.forEach { cut ->
                val cutRef = projectRef.collection("cuts").document()
                cutIds += cutRef.id
                batch.set(cutRef, cut.toCreateMap(ownerUid = uid, parentProjectId = projectId))
            }

            batch.commit().await()
            Result.success(projectId to cutIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun updateCut(cut: ViralCut): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/${cut.projectId}/cuts/${cut.id}"
        return try {
            val uid = requireUserId()
            require(cut.projectId.isNotBlank() && cut.id.isNotBlank()) { "IDs do corte inválidos." }
            val cutRef = db.collection("users")
                .document(uid)
                .collection("projects")
                .document(cut.projectId)
                .collection("cuts")
                .document(cut.id)
            docPath = cutRef.path

            val safeStart = cut.startMs.coerceAtLeast(0L)
            val safeEnd = cut.endMs.coerceAtLeast(safeStart + 500L)
            val updates = mutableMapOf<String, Any>(
                "title" to cut.title.ifBlank { "Corte Viral" }.take(140),
                "startMs" to safeStart,
                "endMs" to safeEnd,
                "aspectRatio" to cut.aspectRatioEnum.name,
                "cropOffsetX" to cut.cropOffsetX.coerceIn(-1.0, 1.0),
                "cropOffsetY" to cut.cropOffsetY.coerceIn(-1.0, 1.0),
                "zoomScale" to cut.zoomScale.coerceIn(1.0, 3.0),
                "captionsEnabled" to cut.captionsEnabled,
                "captionFont" to cut.captionFontEnum.name,
                "captionColorHex" to cut.captionColorHex.ifBlank { "#FFFFFF" }.take(20),
                "highlightColorHex" to cut.highlightColorHex.ifBlank { "#00D4FF" }.take(20),
                "captionSizeSp" to cut.captionSizeSp.coerceIn(12, 56),
                "captionPosition" to cut.captionPositionEnum.name,
                "captions" to cut.captions.take(150).map { it.toMap() },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!cut.lastExportUri.isNullOrBlank()) {
                updates["lastExportUri"] = cut.lastExportUri.take(1000)
            }
            cutRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordExportSuccess(
        projectId: String,
        cutId: String,
        exportUriString: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val projectRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
            val cutRef = projectRef.collection("cuts").document(cutId)
            docPath = projectRef.path

            val batch = db.batch()
            batch.update(
                projectRef,
                mapOf(
                    "exportedCount" to FieldValue.increment(1L),
                    "lastExportPath" to exportUriString.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                cutRef,
                mapOf(
                    "lastExportUri" to exportUriString.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val projectRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
            docPath = projectRef.path

            val cutsSnapshot = projectRef.collection("cuts").get().await()
            val batch = db.batch()
            cutsSnapshot.documents.forEach { batch.delete(it.reference) }
            batch.delete(projectRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
