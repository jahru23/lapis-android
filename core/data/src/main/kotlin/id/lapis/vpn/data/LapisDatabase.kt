package id.lapis.vpn.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ProfileEntity::class], version = 1, exportSchema = false)
abstract class LapisDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    companion object {
        private const val DB_NAME = "lapis.db"

        @Volatile
        private var instance: LapisDatabase? = null

        fun getInstance(context: Context): LapisDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LapisDatabase::class.java,
                    DB_NAME,
                ).build().also { instance = it }
            }
    }
}
