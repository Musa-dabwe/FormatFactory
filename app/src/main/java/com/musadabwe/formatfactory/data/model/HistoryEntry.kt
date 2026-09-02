package com.musadabwe.formatfactory.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "history_entries")
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long,
    val inputPath: String,
    val outputPath: String,
    val status: String,
    val durationMs: Long = 0L
)