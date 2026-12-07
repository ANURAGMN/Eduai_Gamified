package com.ncert7.aitutorandlab.data.local.entities

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "pdf_note_analytics",
    primaryKeys = ["studentId", "chapterId", "language"],
    indices = [
        Index(value = ["studentId", "isSynced"])
    ]
)
data class PdfNoteAnalyticsEntity(
    val studentId: String,
    val chapterId: String,
    val language: String,
    val subjectId: String = "",
    val chapterNumber: Int = 0,
    val clicked: Boolean = false,
    val clickCount: Int = 0,
    val downloaded: Boolean = false,
    val seen: Boolean = false,
    val seenCount: Int = 0,
    val lastUpdatedAt: Long = 0L,
    val isSynced: Boolean = false,
)