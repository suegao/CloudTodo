package com.cloudtodo.android.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.cloudtodo.android.data.local.db.dao.AttachmentDao
import com.cloudtodo.android.data.local.db.dao.FolderDao
import com.cloudtodo.android.data.local.db.dao.ListDao
import com.cloudtodo.android.data.local.db.dao.StepDao
import com.cloudtodo.android.data.local.db.dao.TagDao
import com.cloudtodo.android.data.local.db.dao.TaskDao
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import com.cloudtodo.android.data.local.db.entity.FolderEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.StepEntity
import com.cloudtodo.android.data.local.db.entity.TagEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity

/**
 * Room 数据库：服务端数据的本地缓存 + 离线修改队列（dirty 标记）。
 */
@TypeConverters(Converters::class)
@Database(
    entities = [
        TaskEntity::class,
        ListEntity::class,
        FolderEntity::class,
        TagEntity::class,
        StepEntity::class,
        AttachmentEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao
    abstract fun listDao(): ListDao
    abstract fun folderDao(): FolderDao
    abstract fun tagDao(): TagDao
    abstract fun stepDao(): StepDao
    abstract fun attachmentDao(): AttachmentDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cloudtodo.db",
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
