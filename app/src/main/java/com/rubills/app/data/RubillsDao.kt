package com.rubills.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class RubillsDao {

    // ---------- leitura reativa ----------
    @Query("SELECT * FROM settings WHERE id = 1")
    abstract fun settings(): Flow<Settings?>

    @Query("SELECT * FROM categories ORDER BY sort, name")
    abstract fun categories(): Flow<List<Category>>

    @Query("SELECT * FROM transactions ORDER BY epochDay DESC, id DESC")
    abstract fun transactions(): Flow<List<Tx>>

    @Query("SELECT * FROM fixed_expenses ORDER BY dueDay")
    abstract fun fixedExpenses(): Flow<List<FixedExpense>>

    @Query("SELECT * FROM goals ORDER BY priority DESC, id")
    abstract fun goals(): Flow<List<Goal>>

    @Query("SELECT * FROM cards ORDER BY name")
    abstract fun cards(): Flow<List<Card>>

    @Query("SELECT * FROM invoices ORDER BY dueEpoch")
    abstract fun invoices(): Flow<List<Invoice>>

    @Query("SELECT * FROM month_plans ORDER BY cycleStart DESC")
    abstract fun plans(): Flow<List<MonthPlan>>

    // ---------- leitura pontual ----------
    @Query("SELECT * FROM settings WHERE id = 1")
    abstract suspend fun settingsNow(): Settings?

    @Query("SELECT * FROM invoices WHERE cardId = :cardId AND closingEpoch = :closing LIMIT 1")
    abstract suspend fun invoiceByClosing(cardId: Long, closing: Long): Invoice?

    @Query("SELECT * FROM invoices WHERE id = :id")
    abstract suspend fun invoice(id: Long): Invoice?

    @Query("SELECT * FROM cards WHERE id = :id")
    abstract suspend fun card(id: Long): Card?

    @Query("SELECT * FROM fixed_expenses WHERE id = :id")
    abstract suspend fun fixed(id: Long): FixedExpense?

    @Query("SELECT * FROM transactions WHERE groupId = :groupId")
    abstract suspend fun txByGroup(groupId: Long): List<Tx>

    @Query("SELECT COUNT(*) FROM categories")
    abstract suspend fun categoryCount(): Int

    @Query("SELECT * FROM categories") abstract suspend fun allCategories(): List<Category>
    @Query("SELECT * FROM transactions") abstract suspend fun allTx(): List<Tx>
    @Query("SELECT * FROM fixed_expenses") abstract suspend fun allFixed(): List<FixedExpense>
    @Query("SELECT * FROM goals") abstract suspend fun allGoals(): List<Goal>
    @Query("SELECT * FROM cards") abstract suspend fun allCards(): List<Card>
    @Query("SELECT * FROM invoices") abstract suspend fun allInvoices(): List<Invoice>
    @Query("SELECT * FROM month_plans") abstract suspend fun allPlans(): List<MonthPlan>

    // ---------- escrita ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertSettings(s: Settings)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertCategory(c: Category): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertTx(t: Tx): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertFixed(f: FixedExpense): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertGoal(g: Goal): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertCard(c: Card): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertInvoice(i: Invoice): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertPlan(p: MonthPlan)

    @Insert abstract suspend fun insertCategories(list: List<Category>)
    @Insert abstract suspend fun insertTxs(list: List<Tx>)
    @Insert abstract suspend fun insertFixedList(list: List<FixedExpense>)
    @Insert abstract suspend fun insertGoals(list: List<Goal>)
    @Insert abstract suspend fun insertCards(list: List<Card>)
    @Insert abstract suspend fun insertInvoices(list: List<Invoice>)
    @Insert abstract suspend fun insertPlans(list: List<MonthPlan>)

    @Update abstract suspend fun updateTx(t: Tx)
    @Delete abstract suspend fun deleteTx(t: Tx)
    @Delete abstract suspend fun deleteFixed(f: FixedExpense)

    @Query("DELETE FROM transactions WHERE groupId = :groupId")
    abstract suspend fun deleteGroup(groupId: Long)

    @Query("DELETE FROM transactions WHERE goalId = :goalId")
    abstract suspend fun deleteGoalTx(goalId: Long)

    @Query("DELETE FROM goals WHERE id = :goalId")
    abstract suspend fun deleteGoal(goalId: Long)

    @Query("DELETE FROM settings") abstract suspend fun clearSettings()
    @Query("DELETE FROM categories") abstract suspend fun clearCategories()
    @Query("DELETE FROM transactions") abstract suspend fun clearTx()
    @Query("DELETE FROM fixed_expenses") abstract suspend fun clearFixed()
    @Query("DELETE FROM goals") abstract suspend fun clearGoals()
    @Query("DELETE FROM cards") abstract suspend fun clearCards()
    @Query("DELETE FROM invoices") abstract suspend fun clearInvoices()
    @Query("DELETE FROM month_plans") abstract suspend fun clearPlans()

    /** Substitui todos os dados (restaurar backup). */
    @Transaction
    open suspend fun replaceAll(b: BackupData) {
        clearSettings(); clearCategories(); clearTx(); clearFixed()
        clearGoals(); clearCards(); clearInvoices(); clearPlans()
        b.settings?.let { upsertSettings(it) }
        insertCategories(b.categories)
        insertTxs(b.transactions)
        insertFixedList(b.fixed)
        insertGoals(b.goals)
        insertCards(b.cards)
        insertInvoices(b.invoices)
        insertPlans(b.plans)
    }

    /** Insere vários lançamentos de uma vez (ex.: parcelas). */
    @Transaction
    open suspend fun insertAllTx(list: List<Tx>) {
        list.forEach { upsertTx(it) }
    }
}

/** Todos os dados do app, usado no backup. */
data class BackupData(
    val settings: Settings?,
    val categories: List<Category>,
    val transactions: List<Tx>,
    val fixed: List<FixedExpense>,
    val goals: List<Goal>,
    val cards: List<Card>,
    val invoices: List<Invoice>,
    val plans: List<MonthPlan>,
)
