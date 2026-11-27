package com.rubills.app.domain

import com.rubills.app.data.Card
import com.rubills.app.data.Category
import com.rubills.app.data.FixedExpense
import com.rubills.app.data.Goal
import com.rubills.app.data.Invoice
import com.rubills.app.data.InvoiceStatus
import com.rubills.app.data.Kind
import com.rubills.app.data.MonthPlan
import com.rubills.app.data.PlanStatus
import com.rubills.app.data.Settings
import com.rubills.app.data.Tag
import com.rubills.app.data.Tx
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

/** Foto de todos os dados, usada pelos cálculos. */
data class AppData(
    val settings: Settings,
    val categories: List<Category>,
    val txs: List<Tx>,
    val fixed: List<FixedExpense>,
    val goals: List<Goal>,
    val cards: List<Card>,
    val invoices: List<Invoice>,
    val plans: List<MonthPlan>,
)

fun ceilDiv(a: Long, b: Long): Long = if (b <= 0) 0 else if (a <= 0) 0 else (a + b - 1) / b

// ------------------------------------------------------------------ regras de divisão

data class Band(val name: String, val percent: Int, val savings: Boolean)

object Rules {
    val presets = listOf(
        "Gastos:70;Poupanças:30*",
        "Necessidades:50;Desejos:30;Poupanças:20*",
        "Gastos:80;Poupanças:20*",
    )

    fun parse(rule: String): List<Band> = rule.split(";").mapNotNull { part ->
        val p = part.trim()
        if (p.isEmpty()) return@mapNotNull null
        val savings = p.endsWith("*")
        val clean = p.removeSuffix("*")
        val idx = clean.lastIndexOf(':')
        if (idx <= 0) return@mapNotNull null
        val pct = clean.substring(idx + 1).trim().toIntOrNull() ?: return@mapNotNull null
        Band(clean.substring(0, idx).trim(), pct, savings)
    }

    fun serialize(bands: List<Band>): String =
        bands.joinToString(";") { "${it.name.replace(";", " ").replace(":", " ")}:${it.percent}" + if (it.savings) "*" else "" }

    fun savingsPercent(rule: String): Int = parse(rule).filter { it.savings }.sumOf { it.percent }

    fun label(rule: String): String = parse(rule).joinToString("/") { it.percent.toString() }

    /** Mensagem de erro, ou null se a regra é válida. */
    fun validate(bands: List<Band>): String? = when {
        bands.size !in 2..4 -> "Use de 2 a 4 faixas."
        bands.any { it.percent <= 0 } -> "Cada faixa precisa ter mais de 0%."
        bands.any { it.name.isBlank() } -> "Dê um nome a cada faixa."
        bands.count { it.savings } != 1 -> "Marque exatamente uma faixa como poupança."
        bands.sumOf { it.percent } != 100 -> "As faixas somam ${bands.sumOf { it.percent }}%. Precisam somar 100%."
        else -> null
    }
}

// ------------------------------------------------------------------ ciclo do mês

data class Cycle(val start: LocalDate, val end: LocalDate) {
    val startDay: Long get() = start.toEpochDay()
    val endDay: Long get() = end.toEpochDay()
    val days: Int get() = (endDay - startDay + 1).toInt()
    fun contains(epochDay: Long) = epochDay in startDay..endDay
    fun contains(date: LocalDate) = contains(date.toEpochDay())
}

object Cycles {
    fun dayIn(ym: YearMonth, day: Int): LocalDate = ym.atDay(min(max(day, 1), ym.lengthOfMonth()))

    /** O mês começa no dia do salário. */
    fun cycleOf(date: LocalDate, payday: Int): Cycle {
        val ym = YearMonth.from(date)
        val thisMonth = dayIn(ym, payday)
        val start = if (!date.isBefore(thisMonth)) thisMonth else dayIn(ym.minusMonths(1), payday)
        val next = dayIn(YearMonth.from(start).plusMonths(1), payday)
        return Cycle(start, next.minusDays(1))
    }

    fun previous(c: Cycle, payday: Int) = cycleOf(c.start.minusDays(1), payday)
    fun next(c: Cycle, payday: Int) = cycleOf(c.end.plusDays(1), payday)

    /** Data, dentro do ciclo, que cai no dia [day] do mês. */
    fun dateInCycle(c: Cycle, day: Int): LocalDate {
        val first = dayIn(YearMonth.from(c.start), day)
        val d = if (first.isBefore(c.start)) dayIn(YearMonth.from(c.start).plusMonths(1), day) else first
        return if (d.isAfter(c.end)) c.end else d
    }
}

// ------------------------------------------------------------------ cartão e fatura

data class InvoiceSlot(val closing: LocalDate, val due: LocalDate)

object CardMath {
    /** Fechamento = melhor dia de compra − 1. */
    fun closingFor(ym: YearMonth, bestDay: Int): LocalDate = Cycles.dayIn(ym, bestDay).minusDays(1)

    fun dueAfter(closing: LocalDate, dueDay: Int): LocalDate {
        val ym = YearMonth.from(closing)
        val d = Cycles.dayIn(ym, dueDay)
        return if (d.isAfter(closing)) d else Cycles.dayIn(ym.plusMonths(1), dueDay)
    }

    /** Faturas em que cada parcela cai. A compra entra no próximo fechamento a partir da data dela. */
    fun slots(purchase: LocalDate, bestDay: Int, dueDay: Int, installments: Int): List<InvoiceSlot> {
        var ym = YearMonth.from(purchase).minusMonths(1)
        while (closingFor(ym, bestDay).isBefore(purchase)) ym = ym.plusMonths(1)
        return (0 until max(1, installments)).map { k ->
            val c = closingFor(ym.plusMonths(k.toLong()), bestDay)
            InvoiceSlot(c, dueAfter(c, dueDay))
        }
    }

    /** Divide o total em parcelas; os centavos que sobram vão na primeira. */
    fun split(total: Long, n: Int): List<Long> {
        val count = max(1, n)
        val base = total / count
        val rest = total - base * count
        return List(count) { i -> if (i == 0) base + rest else base }
    }
}

// ------------------------------------------------------------------ sugestão do plano

data class Suggestion(val goal: Goal, val amount: Long, val why: String)

object Planner {
    fun monthsUntil(from: LocalDate, deadline: LocalDate): Int =
        max(1, ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(deadline)).toInt())

    private val priorityName = mapOf(1 to "baixa", 2 to "média", 3 to "alta")

    /**
     * 1. Metas com prazo recebem primeiro o necessário por mês.
     * 2. O que sobra vai para metas sem prazo, proporcional à prioridade.
     * 3. Se não der para cobrir os prazos, reparte proporcionalmente.
     */
    fun suggest(goals: List<Goal>, saved: (Long) -> Long, amount: Long, cycleStart: LocalDate): List<Suggestion> {
        val active = goals.filter { !it.archived && it.target - saved(it.id) > 0 }
        if (active.isEmpty()) return emptyList()
        if (amount <= 0) return active.map { Suggestion(it, 0, "Não há valor para poupanças neste mês.") }

        val missing = active.associate { it.id to (it.target - saved(it.id)) }
        val withDeadline = active.filter { it.deadlineDay != null }
        val noDeadline = active.filter { it.deadlineDay == null }
        val months = withDeadline.associate { it.id to monthsUntil(cycleStart, LocalDate.ofEpochDay(it.deadlineDay!!)) }
        val required = withDeadline.associate { it.id to ceilDiv(missing.getValue(it.id), months.getValue(it.id).toLong()) }
        val reqSum = required.values.sum()

        val result = mutableMapOf<Long, Long>()
        val why = mutableMapOf<Long, String>()

        if (reqSum >= amount) {
            // Não cobre todos os prazos: reparte proporcionalmente ao necessário.
            var given = 0L
            withDeadline.forEach { g ->
                val a = amount * required.getValue(g.id) / reqSum
                result[g.id] = a; given += a
            }
            withDeadline.firstOrNull()?.let { result[it.id] = result.getValue(it.id) + (amount - given) }
            withDeadline.forEach { g ->
                val a = result.getValue(g.id)
                val m = months.getValue(g.id)
                val need = required.getValue(g.id)
                val eta = if (a > 0) ceilDiv(missing.getValue(g.id), a).toInt() else null
                val delay = eta?.let { max(0, it - m) }
                why[g.id] = buildString {
                    append("Faltam ${Money.format(missing.getValue(g.id))} em $m ${if (m == 1) "mês" else "meses"}, ")
                    append("então seriam ${Money.format(need)} por mês. ")
                    append("O valor do mês (${Money.format(amount)}) não cobre todas as metas com prazo ")
                    append("(${Money.format(reqSum)}), então cada uma recebe a sua proporção: ")
                    append("${Money.format(amount)} × ${Money.format(need)} ÷ ${Money.format(reqSum)} = ${Money.format(a)}.")
                    if (eta != null) append(" Nesse ritmo, chega em $eta meses" + if (delay != null && delay > 0) " ($delay de atraso)." else ".")
                }
            }
            noDeadline.forEach { g ->
                result[g.id] = 0
                why[g.id] = "Meta sem prazo. Este mês todo o valor foi para as metas com prazo."
            }
        } else {
            withDeadline.forEach { g ->
                val need = required.getValue(g.id)
                val m = months.getValue(g.id)
                result[g.id] = need
                why[g.id] = "Faltam ${Money.format(missing.getValue(g.id))} até " +
                    "${Dates.full(g.deadlineDay!!)} ($m ${if (m == 1) "mês" else "meses"}): " +
                    "${Money.format(missing.getValue(g.id))} ÷ $m = ${Money.format(need)} por mês."
            }
            val rest = amount - reqSum
            // Reparte o resto pelas metas sem prazo, por peso, sem passar do que falta.
            val alloc = mutableMapOf<Long, Long>()
            var pool = rest
            var open = noDeadline.toMutableList()
            var guard = 0
            while (pool > 0 && open.isNotEmpty() && guard < 10) {
                guard++
                val weightSum = open.sumOf { it.priority.toLong() }
                var used = 0L
                val roundPool = pool
                open.forEachIndexed { i, g ->
                    var share = roundPool * g.priority / weightSum
                    if (i == 0) share += roundPool - open.sumOf { roundPool * it.priority / weightSum }
                    val cap = missing.getValue(g.id) - (alloc[g.id] ?: 0)
                    val give = min(share, cap)
                    alloc[g.id] = (alloc[g.id] ?: 0) + give
                    used += give
                }
                pool -= used
                open = open.filter { missing.getValue(it.id) - (alloc[it.id] ?: 0) > 0 }.toMutableList()
                if (used == 0L) break
            }
            val weightAll = noDeadline.sumOf { it.priority }
            noDeadline.forEach { g ->
                val a = alloc[g.id] ?: 0
                result[g.id] = a
                val eta = if (a > 0) ceilDiv(missing.getValue(g.id), a) else null
                why[g.id] = buildString {
                    append("Meta sem prazo, prioridade ${priorityName[g.priority] ?: g.priority} ")
                    append("(peso ${g.priority} de $weightAll). ")
                    append("Recebe parte do que sobrou depois das metas com prazo (${Money.format(rest)}): ${Money.format(a)}.")
                    if (eta != null) append(" Faltam ${Money.format(missing.getValue(g.id))}; nesse ritmo, chega em $eta ${if (eta == 1L) "mês" else "meses"}.")
                }
            }
        }
        return active.map { Suggestion(it, result[it.id] ?: 0, why[it.id] ?: "") }
    }
}

// ------------------------------------------------------------------ cálculos sobre os dados

enum class HealthLevel { OK, WARN, CRIT }

data class FixedStatus(val fixed: FixedExpense, val dueDate: LocalDate, val paidTx: Tx?)

data class Budget(
    val income: Long,
    val rule: String,
    val savingsPercent: Int,
    val savingsAmount: Long,
    val spendBand: Long,
    val fixed: Long,
    val installments: Long,
    val free: Long,
)

data class Health(
    val level: HealthLevel,
    val reason: String,
    val balance: Long,
    val saved: Long,
    val spent: Long,
    val free: Long,
    val remainingFree: Long,
    val perDayAllowed: Long,
    val avgPerDay: Long,
    val daysLeft: Int,
    val daysElapsed: Int,
    val pace: Double?,
    val projectedEnd: Long,
    val debt: Long,
)

data class CategorySpend(val categoryId: Long?, val value: Long, val previous: Long)

data class GoalStatus(
    val goal: Goal,
    val saved: Long,
    val missing: Long,
    val progress: Float,
    val requiredPerMonth: Long?,
    val avgPerMonth: Long,
    val monthsToGo: Long?,
    val eta: LocalDate?,
    val onTrack: Boolean?,
)

class Finance(val data: AppData, val today: LocalDate) {
    val payday: Int get() = data.settings.payday
    val cycle: Cycle = Cycles.cycleOf(today, data.settings.payday)
    private val todayDay = today.toEpochDay()

    // ---- saldo e poupanças
    val balance: Long by lazy {
        data.txs.sumOf { t ->
            when (t.kind) {
                Kind.OPENING, Kind.INCOME, Kind.GOAL_WITHDRAW -> t.value
                Kind.EXPENSE -> if (t.cardId == null) -t.value else 0L
                Kind.GOAL_DEPOSIT, Kind.CARD_PAYMENT -> -t.value
                else -> 0L
            }
        }
    }

    private val savedByGoal: Map<Long, Long> by lazy {
        data.txs.filter { it.goalId != null }.groupBy { it.goalId!! }.mapValues { (_, l) ->
            l.sumOf { if (it.kind == Kind.GOAL_DEPOSIT) it.value else if (it.kind == Kind.GOAL_WITHDRAW) -it.value else 0L }
        }
    }

    fun goalSaved(goalId: Long): Long = savedByGoal[goalId] ?: 0L
    val totalSaved: Long get() = data.goals.sumOf { goalSaved(it.id) }

    fun savedIn(c: Cycle, goalId: Long? = null): Long = data.txs.filter {
        c.contains(it.competenceDay) && (goalId == null || it.goalId == goalId)
    }.sumOf { if (it.kind == Kind.GOAL_DEPOSIT) it.value else if (it.kind == Kind.GOAL_WITHDRAW) -it.value else 0L }

    // ---- categorias
    fun category(id: Long?): Category? = data.categories.firstOrNull { it.id == id }
    val uncategorizedCount: Int get() =
        data.txs.count { it.kind == Kind.EXPENSE && it.categoryId == null && it.tag == Tag.NONE }

    // ---- cartões
    fun invoiceItems(inv: Invoice): List<Tx> = data.txs.filter { it.invoiceId == inv.id && it.kind == Kind.EXPENSE }
    fun invoiceTotal(inv: Invoice): Long = invoiceItems(inv).sumOf { it.value }
    fun invoicesOf(cardId: Long): List<Invoice> = data.invoices.filter { it.cardId == cardId }.sortedBy { it.dueEpoch }
    fun limitUsed(card: Card): Long =
        data.invoices.filter { it.cardId == card.id && it.status == InvoiceStatus.OPEN }.sumOf { invoiceTotal(it) }
    fun currentInvoice(card: Card): Invoice? =
        invoicesOf(card.id).firstOrNull { it.status == InvoiceStatus.OPEN && it.closingEpoch >= todayDay }
    val invoicesToConfirm: List<Invoice> get() =
        data.invoices.filter { it.status == InvoiceStatus.OPEN && it.dueEpoch <= todayDay }.sortedBy { it.dueEpoch }
    fun card(id: Long?): Card? = data.cards.firstOrNull { it.id == id }

    val debt: Long get() = data.invoices.filter { it.status == InvoiceStatus.OPEN }
        .sumOf { inv -> invoiceItems(inv).filter { it.tag == Tag.DEBT }.sumOf { it.value } }

    // ---- plano
    fun planFor(c: Cycle): MonthPlan? = data.plans.firstOrNull { it.cycleStart == c.startDay }
    fun incomeFor(c: Cycle): Long = planFor(c)?.income ?: data.settings.monthlyIncome
    fun ruleFor(c: Cycle): String = planFor(c)?.rule ?: data.settings.rule

    // ---- fixas
    fun fixedFor(c: Cycle): List<FixedStatus> = data.fixed.mapNotNull { f ->
        val paid = data.txs.firstOrNull { it.fixedId == f.id && c.contains(it.competenceDay) }
        if (f.startDay > c.endDay && paid == null) return@mapNotNull null
        if (!f.active && paid == null) return@mapNotNull null
        FixedStatus(f, Cycles.dateInCycle(c, f.dueDay), paid)
    }.sortedBy { it.dueDate }

    fun fixedCommitment(c: Cycle): Long = fixedFor(c).sumOf { it.paidTx?.value ?: it.fixed.value }

    fun installmentsCommitment(c: Cycle): Long = data.txs.filter {
        it.kind == Kind.EXPENSE && it.cardId != null && it.installment > 1 && it.tag == Tag.NONE && c.contains(it.competenceDay)
    }.sumOf { it.value }

    fun isVariable(t: Tx): Boolean = t.kind == Kind.EXPENSE && t.fixedId == null && t.installment <= 1 &&
        (t.tag == Tag.NONE || t.tag == Tag.UNIDENTIFIED)

    fun variableSpent(c: Cycle): Long = data.txs.filter { isVariable(it) && c.contains(it.competenceDay) }.sumOf { it.value }

    fun invoicesDueIn(c: Cycle): List<Invoice> =
        data.invoices.filter { it.status == InvoiceStatus.OPEN && it.dueEpoch <= c.endDay }

    fun budget(c: Cycle = cycle): Budget {
        val income = incomeFor(c)
        val rule = ruleFor(c)
        val sp = Rules.savingsPercent(rule)
        val savings = income * sp / 100
        val band = income - savings
        val fixed = fixedCommitment(c)
        val inst = installmentsCommitment(c)
        return Budget(income, rule, sp, savings, band, fixed, inst, band - fixed - inst)
    }

    /** Gasto por categoria no ciclo (fixas, parcelas e gastos avulsos; sem dívida carregada). */
    fun categoryBreakdown(c: Cycle = cycle): List<CategorySpend> {
        val prev = Cycles.previous(c, payday)
        fun sum(cy: Cycle) = data.txs.filter { it.kind == Kind.EXPENSE && it.tag != Tag.DEBT && cy.contains(it.competenceDay) }
            .groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.value } }
        val now = sum(c)
        val before = sum(prev)
        return (now.keys + before.keys).distinct()
            .map { CategorySpend(it, now[it] ?: 0, before[it] ?: 0) }
            .filter { it.value != 0L || it.previous != 0L }
            .sortedByDescending { it.value }
    }

    fun health(): Health {
        val c = cycle
        val b = budget(c)
        val spent = variableSpent(c)
        val elapsed = (todayDay - c.startDay + 1).toInt().coerceIn(1, c.days)
        val left = (c.endDay - todayDay + 1).toInt().coerceAtLeast(1)
        val remaining = b.free - spent
        val perDay = if (remaining > 0) remaining / left else 0
        val avg = spent / elapsed
        val expected = b.free.toDouble() * elapsed / c.days
        val pace: Double? = when {
            expected > 0 -> spent / expected
            spent > 0 -> Double.POSITIVE_INFINITY
            else -> null
        }
        val unpaidFixed = fixedFor(c).filter { it.paidTx == null }.sumOf { it.fixed.value }
        val dueInvoices = invoicesDueIn(c).sumOf { invoiceTotal(it) }
        val projected = balance - unpaidFixed - dueInvoices
        val d = debt
        val plan = planFor(c)
        val savedNow = savedIn(c)
        val fixedShare = if (b.income > 0) b.fixed.toDouble() / b.income else 0.0
        val pacePct = pace?.let { if (it.isInfinite()) "muito" else Money.percent(it - 1) }

        val (level, reason) = when {
            d > 0 -> HealthLevel.CRIT to "Há ${Money.format(d)} de dívida no cartão. Priorize quitar antes de guardar."
            projected < 0 -> HealthLevel.CRIT to "Com as contas do ciclo, o saldo fica em ${Money.format(projected)}."
            pace != null && pace > 1.15 -> HealthLevel.CRIT to "Você está gastando $pacePct acima do ritmo do mês."
            pace != null && pace > 1.0 -> HealthLevel.WARN to "Gastos $pacePct acima do ritmo. Segure até ${Money.format(perDay)} por dia."
            fixedShare > 0.5 -> HealthLevel.WARN to "As fixas levam ${Money.percent(fixedShare)} da renda."
            plan?.status == PlanStatus.SKIPPED -> HealthLevel.WARN to "Você pulou o plano de poupança deste mês."
            plan?.status == PlanStatus.ACCEPTED && savedNow < plan.savingsTarget ->
                HealthLevel.WARN to "Guardou ${Money.format(savedNow)} de ${Money.format(plan.savingsTarget)} planejados."
            else -> HealthLevel.OK to "Gastos dentro do ritmo. Você pode gastar ${Money.format(perDay)} por dia."
        }
        return Health(level, reason, balance, totalSaved, spent, b.free, remaining, perDay, avg, left, elapsed, pace, projected, d)
    }

    // ---- metas
    fun goalStatus(g: Goal): GoalStatus {
        val saved = goalSaved(g.id)
        val missing = max(0, g.target - saved)
        val progress = if (g.target > 0) (saved.toFloat() / g.target).coerceIn(0f, 1f) else 0f
        val required = g.deadlineDay?.let {
            ceilDiv(missing, Planner.monthsUntil(cycle.start, LocalDate.ofEpochDay(it)).toLong())
        }
        // média dos últimos 3 ciclos (ou desde a criação)
        val cycles = mutableListOf(cycle)
        repeat(2) { cycles.add(Cycles.previous(cycles.last(), payday)) }
        val relevant = cycles.filter { it.endDay >= g.createdDay }.ifEmpty { listOf(cycle) }
        val avg = relevant.sumOf { savedIn(it, g.id) } / relevant.size
        val months = if (missing == 0L) 0L else if (avg > 0) ceilDiv(missing, avg) else null
        val eta = months?.let { cycle.start.plusMonths(it) }
        val onTrack = if (g.deadlineDay != null && eta != null) !eta.isAfter(LocalDate.ofEpochDay(g.deadlineDay)) else null
        return GoalStatus(g, saved, missing, progress, required, avg, months, eta, onTrack)
    }

    fun goalHistory(goalId: Long): List<Tx> = data.txs.filter { it.goalId == goalId }.sortedByDescending { it.epochDay }
}
