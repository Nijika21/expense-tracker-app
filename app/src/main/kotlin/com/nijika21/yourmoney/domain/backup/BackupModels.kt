package com.nijika21.yourmoney.domain.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupWalletDto(
    val id: String,
    val nama: String,
    val jenis: String,
    val terhubung: Boolean,
    val saldoAwal: Long,
    val urutan: Int,
    val packageHint: String? = null,
    val aktif: Boolean = true,
    val currencyCode: String = "IDR",
    val exchangeRateToIdr: Long = 1L,
    val parentWalletId: String? = null,
)

@Serializable
data class BackupTransactionDto(
    val id: String,
    val jenis: String,
    val nominal: Long,
    val biayaAdmin: Long = 0L,
    val waktu: Long,
    val walletId: String,
    val walletTujuanId: String? = null,
    val keterangan: String,
    val catatan: String? = null,
    val sumber: String,
    val parserId: String? = null,
    val parserVersion: Int? = null,
    val rawNotificationId: String? = null,
    val matchState: String? = null,
    val dupState: String? = null,
    val groupId: String? = null,
    val categoryId: String? = null,
    val talanganState: String? = null,
    val talanganRefId: String? = null,
    val tanggalTransaksi: Long? = null,
    val originalAmount: Long? = null,
    val rateSnapshot: Long? = null,
    val createdAt: Long,
    val editedAt: Long? = null,
    val deletedAt: Long? = null,
)

@Serializable
data class BackupCashStatusDto(
    val date: String,
    val status: String,
    val answeredAt: Long? = null,
)

@Serializable
data class BackupReconcileDto(
    val id: String,
    val walletId: String,
    val waktu: Long,
    val saldoPrediksi: Long,
    val saldoAsli: Long,
    val selisih: Long,
    val transactionId: String? = null,
)

@Serializable
data class BackupMonthlySummaryDto(
    val yearMonth: String,
    val payloadJson: String,
    val pdfUri: String? = null,
    val generatedAt: Long,
)

@Serializable
data class BackupReminderSettingsDto(
    val hour: Int,
    val minute: Int,
    val vibrateMaxMinutes: Int,
    val repeatIntervalMinutes: Int,
    val snoozePresetsMinutes: List<Int>,
    val blacklistedPackages: List<String>,
    val enabled: Boolean = true,
)

@Serializable
data class BackupParserRuleDto(
    val id: String,
    val walletId: String,
    val packageName: String,
    val titleContains: String? = null,
    val templatePattern: String,
    val action: String,
    val createdAt: Long,
)

@Serializable
data class BackupCategoryDto(
    val id: String,
    val nama: String,
    val urutan: Int,
    val isBuiltIn: Boolean = false,
)

@Serializable
data class BackupMerchantCategoryRuleDto(
    val id: String,
    val keyword: String,
    val categoryId: String,
    val isBuiltIn: Boolean = false,
    val createdAt: Long,
)

@Serializable
data class BackupBudgetDto(
    val id: String,
    val categoryId: String? = null,
    val limitAmount: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupRecurringBillDto(
    val id: String,
    val nama: String,
    val nominal: Long,
    val walletId: String,
    val categoryId: String? = null,
    val dueDayOfMonth: Int,
    val aktif: Boolean = true,
    val lastPaidYearMonth: String? = null,
    val reminderEnabled: Boolean = true,
    val createdAt: Long,
)

/** Logical encrypted backup snapshot (excludes raw_notification noise & PIN/Keystore secrets). */
@Serializable
data class BackupPayload(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val schemaVersion: Int = 8,
    val exportedAtMillis: Long,
    val wallets: List<BackupWalletDto>,
    val transactions: List<BackupTransactionDto>,
    val dailyCashStatuses: List<BackupCashStatusDto>,
    val reconcileEvents: List<BackupReconcileDto>,
    val monthlySummaries: List<BackupMonthlySummaryDto>,
    val reminderSettings: BackupReminderSettingsDto,
    val customParserRules: List<BackupParserRuleDto> = emptyList(),
    val categories: List<BackupCategoryDto> = emptyList(),
    val merchantCategoryRules: List<BackupMerchantCategoryRuleDto> = emptyList(),
    val budgets: List<BackupBudgetDto> = emptyList(),
    val recurringBills: List<BackupRecurringBillDto> = emptyList(),
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}
