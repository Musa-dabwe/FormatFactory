package com.musadabwe.formatfactory.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.musadabwe.formatfactory.data.model.ConvertPreset
import com.musadabwe.formatfactory.data.model.HistoryEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface PresetDao {
    @Insert
    suspend fun insert(preset: ConvertPreset): Long

    @Query("SELECT * FROM convert_presets ORDER BY name")
    fun observeAll(): Flow<List<ConvertPreset>>
}

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(entry: HistoryEntry): Long

    @Query("SELECT * FROM history_entries ORDER BY timestamp DESC LIMIT 50")
    fun observeRecent(): Flow<List<HistoryEntry>>

    @Query("DELETE FROM history_entries")
    suspend fun clearAll()
}