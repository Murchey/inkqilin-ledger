package com.inkqilin.ledger.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.inkqilin.ledger.data.migrations.RoomMigrations

@Database(
    entities = [
        Transaction::class,
        Category::class,
        RenQingContact::class,
        RenQingEvent::class,
        RenQingTag::class,
        CurrencyAsset::class,
        AlbumPhoto::class,
        KeywordCategory::class,
        UserAsset::class,
        AssetFlow::class,
        CycleBill::class,
        RecycledCycleBill::class,
        NotificationLog::class,
        BankAccount::class,
        NotificationAccountRoute::class,
    ],
    version = 23,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bankAccountDao(): BankAccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun renQingContactDao(): RenQingContactDao
    abstract fun renQingEventDao(): RenQingEventDao
    abstract fun renQingTagDao(): RenQingTagDao
    abstract fun currencyAssetDao(): CurrencyAssetDao
    abstract fun albumPhotoDao(): AlbumPhotoDao
    abstract fun keywordCategoryDao(): KeywordCategoryDao
    abstract fun userAssetDao(): UserAssetDao
    abstract fun assetFlowDao(): AssetFlowDao
    abstract fun cycleBillDao(): CycleBillDao
    abstract fun notificationLogDao(): NotificationLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ledger_database"
                )
                    .addMigrations(*RoomMigrations.ALL)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) { seedDefaultWallets(db) }
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            runCatching { db.execSQL("PRAGMA secure_delete = ON") }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /** 恢复前关闭并丢弃单例。 */
        fun closeAndClear() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}
