package com.rubills.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.rubills.app.data.Card
import com.rubills.app.data.Category
import com.rubills.app.data.FixedExpense
import com.rubills.app.data.Goal
import com.rubills.app.data.Invoice
import com.rubills.app.data.MonthPlan
import com.rubills.app.data.Repository
import com.rubills.app.data.RubillsDatabase
import com.rubills.app.data.Settings
import com.rubills.app.data.Tx
import com.rubills.app.domain.AppData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, RubillsDatabase::class.java, "rubills.db").build()
    private val dao = db.dao()
    val repo = Repository(dao)

    @Suppress("UNCHECKED_CAST")
    val data: StateFlow<AppData?> = combine(
        listOf<Flow<Any?>>(
            dao.settings(), dao.categories(), dao.transactions(), dao.fixedExpenses(),
            dao.goals(), dao.cards(), dao.invoices(), dao.plans(),
        ),
    ) { arr ->
        AppData(
            settings = (arr[0] as Settings?) ?: Settings(),
            categories = arr[1] as List<Category>,
            txs = arr[2] as List<Tx>,
            fixed = arr[3] as List<FixedExpense>,
            goals = arr[4] as List<Goal>,
            cards = arr[5] as List<Card>,
            invoices = arr[6] as List<Invoice>,
            plans = arr[7] as List<MonthPlan>,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Executa uma operação no banco fora da tela; [then] roda depois, na thread principal. */
    fun run(then: () -> Unit = {}, block: suspend Repository.() -> Unit) {
        viewModelScope.launch {
            repo.block()
            then()
        }
    }
}
