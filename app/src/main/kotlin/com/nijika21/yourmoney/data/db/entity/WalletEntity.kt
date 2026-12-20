package com.nijika21.yourmoney.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nijika21.yourmoney.domain.model.Wallet
import com.nijika21.yourmoney.domain.model.WalletJenis

@Entity(
    tableName = "wallet",
    indices = [Index(value = ["parentWalletId"])],
)
data class WalletEntity(
    @PrimaryKey val id: String,
    val nama: String,
    val jenis: String,
    val terhubung: Boolean,
    val saldoAwal: Long,
    val urutan: Int,
    @ColumnInfo(defaultValue = "NULL") val packageHint: String? = null,
    @ColumnInfo(defaultValue = "1") val aktif: Boolean = true,
    @ColumnInfo(defaultValue = "NULL") val reportedBalance: Long? = null,
    @ColumnInfo(defaultValue = "NULL") val reportedBalanceAt: Long? = null,
    @ColumnInfo(defaultValue = "'IDR'") val currencyCode: String = "IDR",
    @ColumnInfo(defaultValue = "1") val exchangeRateToIdr: Long = 1L,
    @ColumnInfo(defaultValue = "NULL") val parentWalletId: String? = null,
)

fun WalletEntity.toDomain(): Wallet = Wallet(
    id = id,
    nama = nama,
    jenis = WalletJenis.valueOf(jenis),
    terhubung = terhubung,
    saldoAwal = saldoAwal,
    urutan = urutan,
    packageHint = packageHint,
    aktif = aktif,
    reportedBalance = reportedBalance,
    reportedBalanceAt = reportedBalanceAt,
    currencyCode = currencyCode,
    exchangeRateToIdr = exchangeRateToIdr,
    parentWalletId = parentWalletId,
)

fun Wallet.toEntity(): WalletEntity = WalletEntity(
    id = id,
    nama = nama,
    jenis = jenis.name,
    terhubung = terhubung,
    saldoAwal = saldoAwal,
    urutan = urutan,
    packageHint = packageHint,
    aktif = aktif,
    reportedBalance = reportedBalance,
    reportedBalanceAt = reportedBalanceAt,
    currencyCode = currencyCode,
    exchangeRateToIdr = exchangeRateToIdr,
    parentWalletId = parentWalletId,
)
