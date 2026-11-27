package com.rubills.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Tipos de lançamento. */
object Kind {
    const val OPENING = "OPENING"            // saldo inicial
    const val INCOME = "INCOME"              // entrada (salário, extra, ajuste)
    const val EXPENSE = "EXPENSE"            // saída (no saldo ou no cartão)
    const val GOAL_DEPOSIT = "GOAL_DEPOSIT"  // saldo -> poupança
    const val GOAL_WITHDRAW = "GOAL_WITHDRAW"// poupança -> saldo
    const val CARD_PAYMENT = "CARD_PAYMENT"  // pagamento de fatura (sai do saldo)
}

/** Marcas de lançamentos gerados pelo app. */
object Tag {
    const val NONE = ""
    const val SALARY = "SALARY"
    const val ADJUST = "ADJUST"              // ajuste positivo de saldo
    const val UNIDENTIFIED = "UNIDENTIFIED"  // diferença não identificada
    const val DEBT = "DEBT"                  // saldo devedor levado para outra fatura
    const val PLAN = "PLAN"                  // depósito do plano do mês
}

object InvoiceStatus {
    const val OPEN = "OPEN"
    const val PAID = "PAID"
    const val PARTIAL = "PARTIAL"
    const val UNPAID = "UNPAID"
}

object PlanStatus {
    const val PENDING = "PENDING"
    const val ACCEPTED = "ACCEPTED"
    const val SKIPPED = "SKIPPED"
}

@Entity(tableName = "settings")
data class Settings(
    @PrimaryKey val id: Int = 1,
    val onboarded: Boolean = false,
    val monthlyIncome: Long = 0,
    val payday: Int = 5,
    /** Faixas "Nome:percentual", separadas por ";". A faixa de poupança termina com "*". */
    val rule: String = "Gastos:70;Poupanças:30*",
)

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    val color: Long,
    val archived: Boolean = false,
    val sort: Int = 0,
)

@Entity(tableName = "transactions")
data class Tx(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    /** Centavos. Positivo, exceto ajustes de fatura que podem ser negativos. */
    val value: Long,
    /** Dia em que aconteceu (epochDay). */
    val epochDay: Long,
    /** Dia usado nas análises do mês (compra, parcela ou vencimento). */
    val competenceDay: Long,
    val categoryId: Long? = null,
    val description: String = "",
    val cardId: Long? = null,
    val invoiceId: Long? = null,
    val groupId: Long? = null,
    val installment: Int = 0,
    val installments: Int = 0,
    val fixedId: Long? = null,
    val goalId: Long? = null,
    val tag: String = Tag.NONE,
)

@Entity(tableName = "fixed_expenses")
data class FixedExpense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val value: Long,
    val categoryId: Long? = null,
    val dueDay: Int,
    val active: Boolean = true,
    /** Parcelas restantes (para parcelados no saldo). null = sem fim. */
    val remaining: Int? = null,
    /** Vale a partir deste dia (epochDay). */
    val startDay: Long,
)

@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "🎯",
    val target: Long,
    val deadlineDay: Long? = null,
    /** 1 = baixa, 2 = média, 3 = alta. */
    val priority: Int = 2,
    val createdDay: Long,
    val archived: Boolean = false,
)

@Entity(tableName = "cards")
data class Card(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Melhor dia de compra (o fechamento é o dia anterior). */
    val bestDay: Int,
    val dueDay: Int,
    val creditLimit: Long? = null,
    val color: Long = 0xFF6750A4,
    val archived: Boolean = false,
)

@Entity(tableName = "invoices")
data class Invoice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cardId: Long,
    val closingEpoch: Long,
    val dueEpoch: Long,
    val status: String = InvoiceStatus.OPEN,
    val confirmedTotal: Long? = null,
    val paid: Long? = null,
)

@Entity(tableName = "month_plans")
data class MonthPlan(
    @PrimaryKey val cycleStart: Long,
    val income: Long,
    val rule: String,
    val status: String = PlanStatus.PENDING,
    val savingsTarget: Long = 0,
)
