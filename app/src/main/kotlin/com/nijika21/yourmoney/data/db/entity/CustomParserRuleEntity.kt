package com.nijika21.yourmoney.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nijika21.yourmoney.domain.parser.CustomParserRule
import com.nijika21.yourmoney.domain.parser.CustomRuleAction

@Entity(
    tableName = "custom_parser_rule",
    indices = [Index(value = ["packageName", "walletId"])],
)
data class CustomParserRuleEntity(
    @PrimaryKey val id: String,
    val walletId: String,
    val packageName: String,
    val titleContains: String? = null,
    val templatePattern: String,
    val action: String,
    val createdAt: Long,
)

fun CustomParserRuleEntity.toDomain(): CustomParserRule = CustomParserRule(
    id = id,
    walletId = walletId,
    packageName = packageName,
    titleContains = titleContains,
    templatePattern = templatePattern,
    action = CustomRuleAction.entries.firstOrNull { it.name == action } ?: CustomRuleAction.KELUAR,
    createdAt = createdAt,
)

fun CustomParserRule.toEntity(): CustomParserRuleEntity = CustomParserRuleEntity(
    id = id,
    walletId = walletId,
    packageName = packageName,
    titleContains = titleContains,
    templatePattern = templatePattern,
    action = action.name,
    createdAt = createdAt,
)
