package com.zeus.tv

import android.app.Application
import androidx.room.Room
import com.zeus.tv.data.ZeusDatabase

class ZeusTvApplication : Application() {
    
    companion object {
        lateinit var database: ZeusDatabase
            private set
    }
    
    override fun onCreate() {
        super.onCreate()
        
        // Initialize Room Database
        database = Room.databaseBuilder(
            applicationContext,
            ZeusDatabase::class.java,
            "zeus_tv_database"
        )
            .fallbackToDestructiveMigration()
            .build()
    }
}