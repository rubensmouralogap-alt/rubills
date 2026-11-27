package com.rubills.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        Settings::class, Category::class, Tx::class, FixedExpense::class,
        Goal::class, Card::class, Invoice::class, MonthPlan::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class RubillsDatabase : RoomDatabase() {
    abstract fun dao(): RubillsDao
}
