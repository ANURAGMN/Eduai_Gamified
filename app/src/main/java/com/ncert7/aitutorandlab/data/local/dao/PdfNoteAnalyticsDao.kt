package com.ncert7.aitutorandlab.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.ncert7.aitutorandlab.data.local.entities.PdfNoteAnalyticsEntity

@Dao
interface PdfNoteAnalyticsDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: PdfNoteAnalyticsEntity): Long

    @Query(
        """
        UPDATE pdf_note_analytics
        SET clicked = 1,
            clickCount = clickCount + 1,
            subjectId = :subjectId,
            chapterNumber = :chapterNumber,
            lastUpdatedAt = :now,
            isSynced = 0
        WHERE studentId = :studentId
          AND chapterId = :chapterId
          AND language = :language
        """
    )
    suspend fun incrementClick(
        studentId: String,
        chapterId: String,
        language: String,
        subjectId: String,
        chapterNumber: Int,
        now: Long,
    )

    @Transaction
    suspend fun recordClick(
        studentId: String,
        chapterId: String,
        language: String,
        subjectId: String,
        chapterNumber: Int,
        now: Long = System.currentTimeMillis(),
    ) {
        val inserted = insertIgnore(
            PdfNoteAnalyticsEntity(
                studentId = studentId,
                chapterId = chapterId,
                language = language,
                subjectId = subjectId,
                chapterNumber = chapterNumber,
                clicked = true,
                clickCount = 1,
                downloaded = false,
                seen = false,
                seenCount = 0,
                lastUpdatedAt = now,
                isSynced = false,
            )
        )
        if (inserted == -1L) {
            incrementClick(studentId, chapterId, language, subjectId, chapterNumber, now)
        }
    }

    @Query(
        """
        UPDATE pdf_note_analytics
        SET downloaded = 1,
            subjectId = :subjectId,
            chapterNumber = :chapterNumber,
            lastUpdatedAt = :now,
            isSynced = 0
        WHERE studentId = :studentId
          AND chapterId = :chapterId
          AND language = :language
        """
    )
    suspend fun markDownloadedRow(
        studentId: String,
        chapterId: String,
        language: String,
        subjectId: String,
        chapterNumber: Int,
        now: Long,
    )

    @Transaction
    suspend fun recordDownload(
        studentId: String,
        chapterId: String,
        language: String,
        subjectId: String,
        chapterNumber: Int,
        now: Long = System.currentTimeMillis(),
    ) {
        val inserted = insertIgnore(
            PdfNoteAnalyticsEntity(
                studentId = studentId,
                chapterId = chapterId,
                language = language,
                subjectId = subjectId,
                chapterNumber = chapterNumber,
                clicked = false,
                clickCount = 0,
                downloaded = true,
                seen = false,
                seenCount = 0,
                lastUpdatedAt = now,
                isSynced = false,
            )
        )
        if (inserted == -1L) {
            markDownloadedRow(studentId, chapterId, language, subjectId, chapterNumber, now)
        }
    }

    @Query(
        """
        UPDATE pdf_note_analytics
        SET seen = 1,
            seenCount = seenCount + 1,
            subjectId = :subjectId,
            chapterNumber = :chapterNumber,
            lastUpdatedAt = :now,
            isSynced = 0
        WHERE studentId = :studentId
          AND chapterId = :chapterId
          AND language = :language
        """
    )
    suspend fun incrementSeen(
        studentId: String,
        chapterId: String,
        language: String,
        subjectId: String,
        chapterNumber: Int,
        now: Long,
    )

    @Transaction
    suspend fun recordSeen(
        studentId: String,
        chapterId: String,
        language: String,
        subjectId: String,
        chapterNumber: Int,
        now: Long = System.currentTimeMillis(),
    ) {
        val inserted = insertIgnore(
            PdfNoteAnalyticsEntity(
                studentId = studentId,
                chapterId = chapterId,
                language = language,
                subjectId = subjectId,
                chapterNumber = chapterNumber,
                clicked = false,
                clickCount = 0,
                downloaded = false,
                seen = true,
                seenCount = 1,
                lastUpdatedAt = now,
                isSynced = false,
            )
        )
        if (inserted == -1L) {
            incrementSeen(studentId, chapterId, language, subjectId, chapterNumber, now)
        }
    }

    @Query("SELECT * FROM pdf_note_analytics WHERE studentId = :studentId AND isSynced = 0")
    suspend fun getUnsynced(studentId: String): List<PdfNoteAnalyticsEntity>

    @Query(
        """
        UPDATE pdf_note_analytics
        SET isSynced = 1
        WHERE studentId = :studentId
          AND chapterId = :chapterId
          AND language = :language
          AND lastUpdatedAt <= :syncedUpTo
        """
    )
    suspend fun markRowSynced(
        studentId: String,
        chapterId: String,
        language: String,
        syncedUpTo: Long,
    )
}