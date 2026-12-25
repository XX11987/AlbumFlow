package com.albumflow.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RootEntity::class,
        AlbumEntity::class,
        ChapterEntity::class,
        PhotoEntity::class,
        FavoriteCategoryEntity::class,
        AlbumMarkEntity::class,
        TrashEntity::class,
        TagEntity::class,
        AlbumTagEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class AlbumDatabase : RoomDatabase() {

    abstract fun rootDao(): RootDao
    abstract fun albumDao(): AlbumDao
    abstract fun chapterDao(): ChapterDao
    abstract fun photoDao(): PhotoDao
    abstract fun albumMarkDao(): AlbumMarkDao
    abstract fun favoriteCategoryDao(): FavoriteCategoryDao
    abstract fun trashDao(): TrashDao
    abstract fun tagDao(): TagDao

    companion object {

        /**
         * 2 → 3：新增回收站表。
         *
         * 这是第一次真的带数据迁移：用户机器上已经有相册、阅读进度、收藏，
         * 不能再走 destructive。SQL 必须和 Room 依据 [TrashEntity] 生成的建表语句一致，
         * 否则启动时会因为 schema 不匹配抛 IllegalStateException。
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `trash_items` (" +
                        "`id` TEXT NOT NULL, " +
                        "`fileName` TEXT NOT NULL, " +
                        "`displayName` TEXT NOT NULL, " +
                        "`mimeType` TEXT NOT NULL, " +
                        "`size` INTEGER NOT NULL, " +
                        "`deletedAt` INTEGER NOT NULL, " +
                        "`treeUri` TEXT NOT NULL, " +
                        "`parentDocumentId` TEXT NOT NULL, " +
                        "`albumDocumentId` TEXT NOT NULL, " +
                        "`chapterDocumentId` TEXT NOT NULL, " +
                        "`documentId` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_trash_items_deletedAt` " +
                        "ON `trash_items` (`deletedAt`)"
                )
            }
        }

        /**
         * 3 → 4：回收站加 pending 标记。
         *
         * 老顺序是"复制 → 删原文件 → 插行"，进程在中间被杀会留下一个没人认领的文件，
         * 或者更糟：原图删了、行没插上。新顺序把"插行"提到删原文件之前，
         * 用 pending 标记这段中间态，启动时对账。
         * 老数据默认 0（已完成），不需要回填。
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `trash_items` ADD COLUMN `pending` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        /**
         * 4 → 5：多根目录。
         *
         * albums / chapters / photos / album_marks 各加一列 rootTreeUri，标明属于哪棵树；
         * 扫描的清扫也从"全局"收窄成"本棵树"。老数据只有一棵树，统一回填成当前那棵。
         *
         * 这里带了数据回填：如果库里已经有根目录，把它的 treeUri 写到所有旧行上，
         * 否则它们会被当成"无主相册"从界面消失（数据还在，但用户会以为丢了）。
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val tables = listOf("albums", "chapters", "photos", "album_marks")
                tables.forEach { table ->
                    db.execSQL(
                        "ALTER TABLE `$table` ADD COLUMN `rootTreeUri` TEXT NOT NULL DEFAULT ''"
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_${table}_rootTreeUri` " +
                            "ON `$table` (`rootTreeUri`)"
                    )
                }
                // 有旧行、又恰好没有根目录时（用户清过根目录），子查询会返回 NULL，
                // 而这一列是 NOT NULL —— 那样迁移会直接失败、App 打不开。
                // 所以加 EXISTS 守卫：没有树可归属时保持空串，宁可这些行暂时不显示。
                tables.forEach { table ->
                    db.execSQL(
                        "UPDATE `$table` SET `rootTreeUri` = " +
                            "(SELECT `treeUri` FROM `roots` ORDER BY `addedAt` LIMIT 1) " +
                            "WHERE `rootTreeUri` = '' " +
                            "AND EXISTS (SELECT 1 FROM `roots`)"
                    )
                }
            }
        }

        /**
         * 5 → 6：新增相册标签表 tags 与关联表 album_tags。
         */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tags` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` " +
                        "ON `tags` (`name`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `album_tags` (" +
                        "`albumDocumentId` TEXT NOT NULL, " +
                        "`tagId` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`albumDocumentId`, `tagId`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_album_tags_tagId` " +
                        "ON `album_tags` (`tagId`)"
                )
            }
        }

        fun build(context: Context): AlbumDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AlbumDatabase::class.java,
                "albumflow.db"
            )
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                // 兜底：万一遇到更老的库（1.x 时代），宁可重建也不崩。
                // 正常升级路径走上面的 Migration，不会丢数据。
                .fallbackToDestructiveMigration()
                .build()
    }
}
