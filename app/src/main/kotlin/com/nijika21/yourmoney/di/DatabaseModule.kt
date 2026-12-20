package com.nijika21.yourmoney.di

import android.content.Context
import androidx.room.Room
import com.nijika21.yourmoney.data.db.DatabaseKeyProvider
import com.nijika21.yourmoney.data.db.MIGRATION_1_2
import com.nijika21.yourmoney.data.db.MIGRATION_2_3
import com.nijika21.yourmoney.data.db.MIGRATION_3_4
import com.nijika21.yourmoney.data.db.MIGRATION_4_5
import com.nijika21.yourmoney.data.db.MIGRATION_5_6
import com.nijika21.yourmoney.data.db.MIGRATION_6_7
import com.nijika21.yourmoney.data.db.MIGRATION_7_8
import com.nijika21.yourmoney.data.db.YourMoneyDatabase
import com.nijika21.yourmoney.data.db.dao.BudgetDao
import com.nijika21.yourmoney.data.db.dao.CaptureGapDao
import com.nijika21.yourmoney.data.db.dao.CategoryDao
import com.nijika21.yourmoney.data.db.dao.CustomParserRuleDao
import com.nijika21.yourmoney.data.db.dao.DailyCashStatusDao
import com.nijika21.yourmoney.data.db.dao.DiscoveredSourceDao
import com.nijika21.yourmoney.data.db.dao.MonthlySummaryDao
import com.nijika21.yourmoney.data.db.dao.RawNotificationDao
import com.nijika21.yourmoney.data.db.dao.ReconcileDao
import com.nijika21.yourmoney.data.db.dao.RecurringBillDao
import com.nijika21.yourmoney.data.db.dao.TransactionDao
import com.nijika21.yourmoney.data.db.dao.WalletDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideKeyProvider(@ApplicationContext context: Context): DatabaseKeyProvider =
        DatabaseKeyProvider(context)

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        keyProvider: DatabaseKeyProvider,
    ): YourMoneyDatabase {
        System.loadLibrary("sqlcipher")

        val passphrase = keyProvider.passphrase()
        return Room.databaseBuilder(context, YourMoneyDatabase::class.java, YourMoneyDatabase.NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
            )
            // No fallbackToDestructiveMigration, ever. This database is the
            // only copy of the ledger; a migration bug must fail loudly rather
            // than silently wipe it.
            .build()
    }

    @Provides fun provideWalletDao(db: YourMoneyDatabase): WalletDao = db.walletDao()

    @Provides fun provideTransactionDao(db: YourMoneyDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideRawNotificationDao(db: YourMoneyDatabase): RawNotificationDao =
        db.rawNotificationDao()

    @Provides
    fun provideDailyCashStatusDao(db: YourMoneyDatabase): DailyCashStatusDao =
        db.dailyCashStatusDao()

    @Provides
    fun provideDiscoveredSourceDao(db: YourMoneyDatabase): DiscoveredSourceDao =
        db.discoveredSourceDao()

    @Provides fun provideReconcileDao(db: YourMoneyDatabase): ReconcileDao = db.reconcileDao()

    @Provides
    fun provideMonthlySummaryDao(db: YourMoneyDatabase): MonthlySummaryDao =
        db.monthlySummaryDao()

    @Provides
    fun provideCustomParserRuleDao(db: YourMoneyDatabase): CustomParserRuleDao =
        db.customParserRuleDao()

    @Provides
    fun provideCaptureGapDao(db: YourMoneyDatabase): CaptureGapDao =
        db.captureGapDao()

    @Provides
    fun provideCategoryDao(db: YourMoneyDatabase): CategoryDao =
        db.categoryDao()

    @Provides
    fun provideBudgetDao(db: YourMoneyDatabase): BudgetDao =
        db.budgetDao()

    @Provides
    fun provideRecurringBillDao(db: YourMoneyDatabase): RecurringBillDao =
        db.recurringBillDao()
}
