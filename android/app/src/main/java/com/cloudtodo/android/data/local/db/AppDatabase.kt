package com.cloudtodo.android.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.TypeConverters
import com.cloudtodo.android.data.local.db.dao.AttachmentDao
import com.cloudtodo.android.data.local.db.dao.FocusSessionDao
import com.cloudtodo.android.data.local.db.dao.FolderDao
import com.cloudtodo.android.data.local.db.dao.HabitCheckinDao
import com.cloudtodo.android.data.local.db.dao.HabitDao
import com.cloudtodo.android.data.local.db.dao.ListDao
import com.cloudtodo.android.data.local.db.dao.StepDao
import com.cloudtodo.android.data.local.db.dao.TagDao
import com.cloudtodo.android.data.local.db.dao.TaskDao
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import com.cloudtodo.android.data.local.db.entity.FocusSessionEntity
import com.cloudtodo.android.data.local.db.entity.FolderEntity
import com.cloudtodo.android.data.local.db.entity.HabitCheckinEntity
import com.cloudtodo.android.data.local.db.entity.HabitEntity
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
        HabitEntity::class,
        HabitCheckinEntity::class,
        FocusSessionEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao
    abstract fun listDao(): ListDao
    abstract fun folderDao(): FolderDao
    abstract fun tagDao(): TagDao
    abstract fun stepDao(): StepDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun habitDao(): HabitDao
    abstract fun habitCheckinDao(): HabitCheckinDao
    abstract fun focusSessionDao(): FocusSessionDao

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

        /** 4 → 5：新增习惯、打卡与专注记录表，原任务数据与 dirty 队列保持不变。 */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `habits` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `icon` TEXT, `color` TEXT, " +
                        "`archived` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, `dirty` INTEGER NOT NULL, " +
                        "`createdAt` TEXT, `updatedAt` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habits_dirty` ON `habits` (`dirty`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habits_archived` ON `habits` (`archived`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `habit_checkins` (" +
                        "`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `checkinDate` TEXT NOT NULL, " +
                        "`completed` INTEGER NOT NULL, `checkedAt` TEXT, `deleted` INTEGER NOT NULL, " +
                        "`dirty` INTEGER NOT NULL, `createdAt` TEXT, `updatedAt` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_checkins_habitId` ON `habit_checkins` (`habitId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_checkins_checkinDate` ON `habit_checkins` (`checkinDate`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_checkins_dirty` ON `habit_checkins` (`dirty`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_checkins_habitId_checkinDate` ON `habit_checkins` (`habitId`, `checkinDate`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `focus_sessions` (" +
                        "`id` TEXT NOT NULL, `taskId` TEXT, `taskTitle` TEXT NOT NULL, `focusDate` TEXT NOT NULL, " +
                        "`startedAt` TEXT NOT NULL, `endedAt` TEXT NOT NULL, `plannedDurationSeconds` INTEGER NOT NULL, " +
                        "`actualDurationSeconds` INTEGER NOT NULL, `status` TEXT NOT NULL, `deleted` INTEGER NOT NULL, " +
                        "`dirty` INTEGER NOT NULL, `createdAt` TEXT, `updatedAt` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_focusDate` ON `focus_sessions` (`focusDate`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_taskId` ON `focus_sessions` (`taskId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_dirty` ON `focus_sessions` (`dirty`)")
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cloudtodo.db",
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { instance = it }
            }
    }
}
