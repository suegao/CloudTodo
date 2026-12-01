package com.cloudtodo.android.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    version = 4,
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

        /** 2 → 3：仅新增可空/带默认值的任务字段，dirty 队列原样保留。 */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN priority TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeatWeekdays TEXT")
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeatDayOfMonth INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeatUntil TEXT")
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeatCount INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN repeatOccurrence INTEGER")
            }
        }

        /** 3 → 4：历史 WEEKDAYS 统一迁移为 DAILY + 周一至周五，dirty 队列原样保留。 */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE tasks SET repeatType = 'DAILY', " +
                        "repeatWeekdays = CASE WHEN repeatWeekdays IS NULL OR repeatWeekdays = '' " +
                        "THEN '1,2,3,4,5' ELSE repeatWeekdays END WHERE repeatType = 'WEEKDAYS'",
                )
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cloudtodo.db",
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
            }
    }
}
