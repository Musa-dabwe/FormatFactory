package com.musadabwe.formatfactory.data.db

import androidx.room.Room
import com.musadabwe.formatfactory.FormatFactoryApp

object FormatFactoryDb {

    val database: FormatFactoryDatabase by lazy {
        Room.databaseBuilder(
            FormatFactoryApp.INSTANCE,
            FormatFactoryDatabase::class.java,
            "format_factory.db"
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    fun historyDao(): HistoryDao = database.historyDao()
}