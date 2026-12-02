package com.ncert7.aitutorandlab.service.sync

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.ncert7.aitutorandlab.config.AppConfig
import com.ncert7.aitutorandlab.data.local.dao.PdfNoteAnalyticsDao
import com.ncert7.aitutorandlab.data.local.entities.PdfNoteAnalyticsEntity
import com.ncert7.aitutorandlab.debug.DebugLogger
import com.ncert7.aitutorandlab.repository.FirebaseRepository
import java.util.Date

/**
 * Syncs unsynced PDF note analytics to a single per-user Firestore document:
 * `pdf_note_analytics/{appName}_{studentId}`.
 * Performs zero Firestore writes when no local rows are dirty (`isSynced = 0`).
 */
class PdfNoteAnalyticsSyncManager(
    private val pdfNoteAnalyticsDao: PdfNoteAnalyticsDao,
    private val firebaseRepository: FirebaseRepository,
) {

    suspend fun pushPending(studentId: String) {
        if (studentId.isBlank()) return
        try {
            val unsynced = pdfNoteAnalyticsDao.getUnsynced(studentId)
            if (unsynced.isEmpty()) return

            val notesMap = linkedMapOf<String, Map<String, Any>>()
            unsynced.forEach { row ->
                val noteKey = "${row.chapterId.replace(".", "_")}_${row.language}"
                notesMap[noteKey] = row.toNotePayload()
            }

            val payload = mapOf<String, Any?>(
                "studentId" to studentId,
                "appName" to AppConfig.APP_NAME,
                "updatedAt" to FieldValue.serverTimestamp(),
                "notes" to notesMap,
            )

            val ok = firebaseRepository.savePdfNoteAnalytics(studentId, payload)
            if (ok) {
                unsynced.forEach { row ->
                    pdfNoteAnalyticsDao.markRowSynced(
                        studentId = row.studentId,
                        chapterId = row.chapterId,
                        language = row.language,
                        syncedUpTo = row.lastUpdatedAt,
                    )
                }
                DebugLogger.debugLog(
                    TAG,
                    "Synced ${unsynced.size} PDF note analytics entries for $studentId",
                )
            }
        } catch (e: Exception) {
            DebugLogger.errorLog(TAG, "pushPending failed: ${e.message}")
        }
    }

    private fun PdfNoteAnalyticsEntity.toNotePayload(): Map<String, Any> =
        mapOf(
            "chapterId" to chapterId,
            "subjectId" to subjectId,
            "chapterNumber" to chapterNumber,
            "language" to language,
            "clicked" to clicked,
            "clickCount" to clickCount,
            "downloaded" to downloaded,
            "seen" to seen,
            "seenCount" to seenCount,
            "lastUpdatedAt" to Timestamp(Date(lastUpdatedAt)),
        )

    companion object {
        private const val TAG = "PdfNoteAnalyticsSyncManager"
    }
}