package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nijika21.yourmoney.data.db.entity.CustomParserRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomParserRuleDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CustomParserRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<CustomParserRuleEntity>)

    @Query("SELECT * FROM custom_parser_rule ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomParserRuleEntity>>

    @Query("SELECT * FROM custom_parser_rule ORDER BY createdAt DESC")
    suspend fun all(): List<CustomParserRuleEntity>

    @Query("SELECT * FROM custom_parser_rule WHERE packageName = :packageName ORDER BY createdAt DESC")
    suspend fun forPackage(packageName: String): List<CustomParserRuleEntity>

    @Query("DELETE FROM custom_parser_rule WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM custom_parser_rule WHERE walletId = :walletId")
    suspend fun deleteByWalletId(walletId: String)

    @Query("DELETE FROM custom_parser_rule")
    suspend fun deleteAll()
}
