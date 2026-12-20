package com.nijika21.yourmoney.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nijika21.yourmoney.domain.model.RecurringBill

@Entity(
    tableName = "recurring_bill",
    indices = [Index(value = ["aktif", "dueDayOfMonth"])],
)
data class RecurringBillEntity(
    @PrimaryKey val id: String,
    val nama: String,
    val nominal: Long,
    val walletId: String,
    val categoryId: String? = null,
    val dueDayOfMonth: Int,
    @ColumnInfo(defaultValue = "1") val aktif: Boolean = true,
    val lastPaidYearMonth: String? = null,
    @ColumnInfo(defaultValue = "1") val reminderEnabled: Boolean = true,
    val createdAt: Long,
)

fun RecurringBillEntity.toDomain(): RecurringBill = RecurringBill(
    id = id,
    nama = nama,
    nominal = nominal,
    walletId = walletId,
    categoryId = categoryId,
    dueDayOfMonth = dueDayOfMonth,
    aktif = aktif,
    lastPaidYearMonth = lastPaidYearMonth,
    reminderEnabled = reminderEnabled,
    createdAt = createdAt,
)

fun RecurringBill.toEntity(): RecurringBillEntity = RecurringBillEntity(
    id = id,
    nama = nama,
    nominal = nominal,
    walletId = walletId,
    categoryId = categoryId,
    dueDayOfMonth = dueDayOfMonth,
    aktif = aktif,
    lastPaidYearMonth = lastPaidYearMonth,
    reminderEnabled = reminderEnabled,
    createdAt = createdAt,
)
