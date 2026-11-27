package com.rubills.app.data

import com.rubills.app.domain.CardMath
import com.rubills.app.domain.Cycle
import com.rubills.app.domain.Cycles
import java.time.LocalDate

/** Dados digitados na tela de lançamento. */
data class EntryInput(
    val isIncome: Boolean,
    val value: Long,
    val date: LocalDate,
    val categoryId: Long? = null,
    val description: String = "",
    val cardId: Long? = null,
    val installments: Int = 1,
    val fixed: Boolean = false,
)

class Repository(private val dao: RubillsDao) {

    suspend fun settings(): Settings = dao.settingsNow() ?: Settings()

    suspend fun seedCategoriesIfEmpty() {
        if (dao.categoryCount() > 0) return
        val defaults = listOf(
            "Alimentação" to "🍔", "Mercado" to "🛒", "Moradia" to "🏠", "Transporte" to "🚌",
            "Saúde" to "💊", "Roupas" to "👕", "Lazer" to "🎉", "Viagem" to "✈️",
            "Assinaturas" to "📺", "Educação" to "📚", "Outros" to "📦",
        )
        val colors = listOf(
            0xFFE57373, 0xFF81C784, 0xFF64B5F6, 0xFFFFB74D, 0xFFBA68C8, 0xFF4DB6AC,
            0xFFF06292, 0xFF4FC3F7, 0xFF9575CD, 0xFFAED581, 0xFF90A4AE,
        )
        dao.insertCategories(defaults.mapIndexed { i, (n, e) -> Category(name = n, emoji = e, color = colors[i], sort = i) })
    }

    // ---------------------------------------------------------- M1
    suspend fun completeOnboarding(income: Long, balance: Long, payday: Int, today: LocalDate) {
        seedCategoriesIfEmpty()
        val s = settings().copy(onboarded = true, monthlyIncome = income, payday = payday)
        dao.upsertSettings(s)
        if (balance != 0L) {
            val d = today.toEpochDay()
            dao.upsertTx(Tx(kind = Kind.OPENING, value = balance, epochDay = d, competenceDay = d, description = "Saldo inicial"))
        }
    }

    suspend fun saveSettings(s: Settings) = dao.upsertSettings(s)

    /** US-02: registra o salário e cria o plano pendente do ciclo. */
    suspend fun openMonth(cycle: Cycle, income: Long, today: LocalDate) {
        val s = settings()
        dao.upsertTx(
            Tx(
                kind = Kind.INCOME, value = income, epochDay = today.toEpochDay(), competenceDay = cycle.startDay,
                description = "Salário", tag = Tag.SALARY,
            ),
        )
        dao.upsertPlan(MonthPlan(cycleStart = cycle.startDay, income = income, rule = s.rule, status = PlanStatus.PENDING))
    }

    // ---------------------------------------------------------- M2
    suspend fun addEntry(e: EntryInput) {
        val day = e.date.toEpochDay()
        if (e.isIncome) {
            dao.upsertTx(Tx(kind = Kind.INCOME, value = e.value, epochDay = day, competenceDay = day, categoryId = e.categoryId, description = e.description))
            return
        }
        val s = settings()
        val nextCycleStart = Cycles.next(Cycles.cycleOf(e.date, s.payday), s.payday).startDay
        val card = e.cardId?.let { dao.card(it) }
        if (card != null) {
            val n = e.installments.coerceAtLeast(1)
            val slots = CardMath.slots(e.date, card.bestDay, card.dueDay, n)
            val values = CardMath.split(e.value, n)
            val group = if (n > 1) System.currentTimeMillis() else null
            val list = slots.mapIndexed { k, slot ->
                val inv = invoiceFor(card.id, slot.closing.toEpochDay(), slot.due.toEpochDay())
                Tx(
                    kind = Kind.EXPENSE, value = values[k], epochDay = day,
                    competenceDay = if (k == 0) day else slot.due.toEpochDay(),
                    categoryId = e.categoryId, description = e.description, cardId = card.id, invoiceId = inv.id,
                    groupId = group, installment = if (n > 1) k + 1 else 0, installments = if (n > 1) n else 0,
                )
            }
            dao.insertAllTx(list)
            return
        }
        if (e.installments > 1) {
            val values = CardMath.split(e.value, e.installments)
            dao.upsertTx(
                Tx(
                    kind = Kind.EXPENSE, value = values[0], epochDay = day, competenceDay = day, categoryId = e.categoryId,
                    description = e.description, installment = 1, installments = e.installments,
                ),
            )
            dao.upsertFixed(
                FixedExpense(
                    name = (e.description.ifBlank { "Compra" }) + " (parcelado)", value = values[1],
                    categoryId = e.categoryId, dueDay = e.date.dayOfMonth, remaining = e.installments - 1,
                    startDay = nextCycleStart,
                ),
            )
            return
        }
        dao.upsertTx(Tx(kind = Kind.EXPENSE, value = e.value, epochDay = day, competenceDay = day, categoryId = e.categoryId, description = e.description))
        if (e.fixed) {
            dao.upsertFixed(
                FixedExpense(
                    name = e.description.ifBlank { "Despesa fixa" }, value = e.value, categoryId = e.categoryId,
                    dueDay = e.date.dayOfMonth, startDay = nextCycleStart,
                ),
            )
        }
    }

    private suspend fun invoiceFor(cardId: Long, closing: Long, due: Long): Invoice {
        dao.invoiceByClosing(cardId, closing)?.let { return it }
        val id = dao.upsertInvoice(Invoice(cardId = cardId, closingEpoch = closing, dueEpoch = due))
        return Invoice(id = id, cardId = cardId, closingEpoch = closing, dueEpoch = due)
    }

    suspend fun updateTx(t: Tx) = dao.updateTx(t)

    /** Apaga o lançamento. Parcelas de cartão são apagadas juntas. */
    suspend fun deleteTx(t: Tx) {
        if (t.groupId != null && t.cardId != null) dao.deleteGroup(t.groupId) else dao.deleteTx(t)
        if (t.fixedId != null) {
            dao.fixed(t.fixedId)?.let { f ->
                if (f.remaining != null) dao.upsertFixed(f.copy(remaining = f.remaining + 1, active = true))
            }
        }
    }

    // ---------------------------------------------------------- M3
    suspend fun saveFixed(f: FixedExpense) = dao.upsertFixed(f)
    suspend fun deleteFixed(f: FixedExpense) = dao.upsertFixed(f.copy(active = false))

    suspend fun payFixed(f: FixedExpense, value: Long, dueDate: LocalDate, today: LocalDate) {
        dao.upsertTx(
            Tx(
                kind = Kind.EXPENSE, value = value, epochDay = today.toEpochDay(), competenceDay = dueDate.toEpochDay(),
                categoryId = f.categoryId, description = f.name, fixedId = f.id,
            ),
        )
        if (f.remaining != null) {
            val r = f.remaining - 1
            dao.upsertFixed(f.copy(remaining = r, active = r > 0))
        }
    }

    // ---------------------------------------------------------- M4
    suspend fun saveCategory(c: Category) = dao.upsertCategory(c)

    // ---------------------------------------------------------- M5
    suspend fun saveGoal(g: Goal) = dao.upsertGoal(g)

    /** Excluir a meta devolve o valor guardado para o saldo. */
    suspend fun deleteGoal(goalId: Long) {
        dao.deleteGoalTx(goalId)
        dao.deleteGoal(goalId)
    }

    suspend fun moveGoal(goalId: Long, value: Long, deposit: Boolean, today: LocalDate, description: String = "") {
        val d = today.toEpochDay()
        dao.upsertTx(
            Tx(
                kind = if (deposit) Kind.GOAL_DEPOSIT else Kind.GOAL_WITHDRAW, value = value, epochDay = d,
                competenceDay = d, goalId = goalId,
                description = description.ifBlank { if (deposit) "Depósito avulso" else "Retirada" },
            ),
        )
    }

    // ---------------------------------------------------------- M6
    suspend fun setRule(rule: String, cycle: Cycle) {
        dao.upsertSettings(settings().copy(rule = rule))
        val plan = dao.allPlans().firstOrNull { it.cycleStart == cycle.startDay }
        if (plan != null && plan.status == PlanStatus.PENDING) dao.upsertPlan(plan.copy(rule = rule))
    }

    suspend fun acceptPlan(cycle: Cycle, income: Long, rule: String, allocations: Map<Long, Long>, today: LocalDate) {
        val d = today.toEpochDay()
        val list = allocations.filter { it.value > 0 }.map { (goalId, v) ->
            Tx(kind = Kind.GOAL_DEPOSIT, value = v, epochDay = d, competenceDay = maxOf(d, cycle.startDay).coerceAtMost(cycle.endDay),
                goalId = goalId, description = "Plano do mês", tag = Tag.PLAN)
        }
        dao.insertAllTx(list)
        dao.upsertPlan(MonthPlan(cycle.startDay, income, rule, PlanStatus.ACCEPTED, list.sumOf { it.value }))
    }

    suspend fun skipPlan(cycle: Cycle, income: Long, rule: String) {
        dao.upsertPlan(MonthPlan(cycle.startDay, income, rule, PlanStatus.SKIPPED, 0))
    }

    // ---------------------------------------------------------- M7
    suspend fun checkBalance(real: Long, current: Long, today: LocalDate, note: String) {
        val diff = real - current
        if (diff == 0L) return
        val d = today.toEpochDay()
        val t = if (diff < 0) {
            Tx(kind = Kind.EXPENSE, value = -diff, epochDay = d, competenceDay = d, tag = Tag.UNIDENTIFIED,
                description = note.ifBlank { "Não identificado (conferência de saldo)" })
        } else {
            Tx(kind = Kind.INCOME, value = diff, epochDay = d, competenceDay = d, tag = Tag.ADJUST,
                description = note.ifBlank { "Ajuste de saldo (conferência)" })
        }
        dao.upsertTx(t)
    }

    // ---------------------------------------------------------- M10
    suspend fun saveCard(c: Card) = dao.upsertCard(c)

    /**
     * US-39: confirma a fatura no vencimento.
     * - diferença entre real e estimada vira item "Não identificado";
     * - valor pago sai do saldo;
     * - o que ficou em aberto vai para a próxima fatura como dívida.
     */
    suspend fun confirmInvoice(inv: Invoice, estimated: Long, confirmedTotal: Long, paid: Long, today: LocalDate) {
        val card = dao.card(inv.cardId) ?: return
        val d = today.toEpochDay()
        val diff = confirmedTotal - estimated
        if (diff != 0L) {
            dao.upsertTx(
                Tx(kind = Kind.EXPENSE, value = diff, epochDay = inv.closingEpoch, competenceDay = inv.closingEpoch,
                    cardId = card.id, invoiceId = inv.id, tag = Tag.UNIDENTIFIED,
                    description = "Não identificado na fatura"),
            )
        }
        if (paid > 0) {
            dao.upsertTx(Tx(kind = Kind.CARD_PAYMENT, value = paid, epochDay = d, competenceDay = d, cardId = card.id,
                invoiceId = inv.id, description = "Pagamento da fatura ${card.name}"))
        }
        val open = confirmedTotal - paid
        val status = when {
            open <= 0 -> InvoiceStatus.PAID
            paid > 0 -> InvoiceStatus.PARTIAL
            else -> InvoiceStatus.UNPAID
        }
        dao.upsertInvoice(inv.copy(status = status, confirmedTotal = confirmedTotal, paid = paid))
        if (open > 0) {
            val slot = CardMath.slots(LocalDate.ofEpochDay(inv.closingEpoch).plusDays(1), card.bestDay, card.dueDay, 1).first()
            val next = invoiceFor(card.id, slot.closing.toEpochDay(), slot.due.toEpochDay())
            dao.upsertTx(Tx(kind = Kind.EXPENSE, value = open, epochDay = d, competenceDay = d, cardId = card.id,
                invoiceId = next.id, tag = Tag.DEBT, description = "Saldo devedor da fatura anterior"))
        }
    }

    // ---------------------------------------------------------- M9
    suspend fun exportAll(): BackupData = BackupData(
        dao.settingsNow(), dao.allCategories(), dao.allTx(), dao.allFixed(), dao.allGoals(),
        dao.allCards(), dao.allInvoices(), dao.allPlans(),
    )

    suspend fun importAll(b: BackupData) = dao.replaceAll(b)
}
