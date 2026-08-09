package com.nijika21.yourmoney.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import com.nijika21.yourmoney.data.db.entity.ReconcileEventEntity

/** The audit trail behind M5's reconcile wizard (06) — TDD §6.2. */
@Dao
interface ReconcileDao {

    @Insert
    suspend fun insert(event: ReconcileEventEntity)
}
