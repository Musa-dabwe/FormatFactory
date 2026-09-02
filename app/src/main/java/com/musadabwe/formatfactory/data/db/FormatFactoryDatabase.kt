package com.musadabwe.formatfactory.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.musadabwe.formatfactory.data.model.ConvertPreset
import com.musadabwe.formatfactory.data.model.HistoryEntry

@Database(
    entities = [ConvertPreset::class, HistoryEntry::class],
    version = 1,
    exportSchema = false
)
abstract class FormatFactoryDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao
    abstract fun historyDao(): HistoryDao
}