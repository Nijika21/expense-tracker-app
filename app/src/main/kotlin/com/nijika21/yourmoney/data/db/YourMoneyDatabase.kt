package com.nijika21.yourmoney.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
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
import com.nijika21.yourmoney.data.db.entity.CaptureGapEntity
import com.nijika21.yourmoney.data.db.entity.CategoryEntity
import com.nijika21.yourmoney.data.db.entity.CustomParserRuleEntity
import com.nijika21.yourmoney.data.db.entity.DailyCashStatusEntity
import com.nijika21.yourmoney.data.db.entity.DiscoveredSourceEntity
import com.nijika21.yourmoney.data.db.entity.MerchantCategoryRuleEntity
import com.nijika21.yourmoney.data.db.entity.MonthlyBudgetEntity
import com.nijika21.yourmoney.data.db.entity.MonthlySummaryEntity
import com.nijika21.yourmoney.data.db.entity.RawNotificationEntity
import com.nijika21.yourmoney.data.db.entity.ReconcileEventEntity
import com.nijika21.yourmoney.data.db.entity.RecurringBillEntity
import com.nijika21.yourmoney.data.db.entity.TransactionEntity
import com.nijika21.yourmoney.data.db.entity.WalletEntity

@Database(
    entities = [
        WalletEntity::class,
        TransactionEntity::class,
        RawNotificationEntity::class,
        DailyCashStatusEntity::class,
        MonthlySummaryEntity::class,
        ReconcileEventEntity::class,
        DiscoveredSourceEntity::class,
        CustomParserRuleEntity::class,
        CaptureGapEntity::class,
        CategoryEntity::class,
        MerchantCategoryRuleEntity::class,
        MonthlyBudgetEntity::class,
        RecurringBillEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class YourMoneyDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    abstract fun transactionDao(): TransactionDao
    abstract fun rawNotificationDao(): RawNotificationDao
    abstract fun dailyCashStatusDao(): DailyCashStatusDao
    abstract fun discoveredSourceDao(): DiscoveredSourceDao
    abstract fun reconcileDao(): ReconcileDao
    abstract fun monthlySummaryDao(): MonthlySummaryDao
    abstract fun customParserRuleDao(): CustomParserRuleDao
    abstract fun captureGapDao(): CaptureGapDao
    abstract fun categoryDao(): CategoryDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringBillDao(): RecurringBillDao

    companion object {
        const val NAME = "yourmoney.db"
    }
}
