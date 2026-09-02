package com.musadabwe.formatfactory.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "convert_presets")
data class ConvertPreset(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val specJson: String,
    val isBuiltIn: Boolean = false
)