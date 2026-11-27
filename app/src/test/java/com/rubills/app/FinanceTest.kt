package com.rubills.app

import com.rubills.app.data.Goal
import com.rubills.app.data.Settings
import com.rubills.app.data.Tx
import com.rubills.app.data.Kind
import com.rubills.app.domain.AppData
import com.rubills.app.domain.CardMath
import com.rubills.app.domain.Cycles
import com.rubills.app.domain.Finance
import com.rubills.app.domain.HealthLevel
import com.rubills.app.domain.Money
import com.rubills.app.domain.Planner
import com.rubills.app.domain.Rules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class FinanceTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun money() {
        assertEquals(123456L, Money.parse("1.234,56"))
        assertEquals(300000L, Money.parse("3000"))
        assertEquals(300000L, Money.parse("3.000"))
        assertEquals(1050L, Money.parse("10.50"))
        assertEquals(1050L, Money.parse("R$ 10,5"))
        assertNull(Money.parse("abc"))
        assertEquals("R$ 1.234,56", Money.format(123456))
        assertEquals("-R$ 0,05", Money.format(-5))
    }

    @Test fun invoiceSlotsMatchDoc() {
        // melhor dia 3 (fecha dia 2), vence dia 10
        val a = CardMath.slots(d("2026-12-02"), 3, 10, 1).single()
        assertEquals(d("2026-12-02"), a.closing); assertEquals(d("2026-12-10"), a.due)
        val b = CardMath.slots(d("2026-12-03"), 3, 10, 1).single()
        assertEquals(d("2027-01-02"), b.closing); assertEquals(d("2027-01-10"), b.due)
        val c = CardMath.slots(d("2026-11-27"), 3, 10, 3)
        assertEquals(listOf(d("2026-12-10"), d("2027-01-10"), d("2027-02-10")), c.map { it.due })
        // vencimento antes do fechamento no mês: melhor dia 28 (fecha 27), vence 5
        val e = CardMath.slots(d("2026-11-20"), 28, 5, 1).single()
        assertEquals(d("2026-11-27"), e.closing); assertEquals(d("2026-12-05"), e.due)
        // melhor dia 1: fecha no último dia do mês anterior
        val f = CardMath.slots(d("2026-02-15"), 1, 8, 1).single()
        assertEquals(d("2026-02-28"), f.closing); assertEquals(d("2026-03-08"), f.due)
        assertEquals(listOf(34L, 33L, 33L), CardMath.split(100, 3))
    }

    @Test fun cycles() {
        val c = Cycles.cycleOf(d("2026-11-27"), 5)
        assertEquals(d("2026-11-05"), c.start); assertEquals(d("2026-12-04"), c.end)
        val c2 = Cycles.cycleOf(d("2026-11-03"), 5)
        assertEquals(d("2026-10-05"), c2.start)
        val feb = Cycles.cycleOf(d("2026-03-01"), 31)
        assertEquals(d("2026-02-28"), feb.start); assertEquals(d("2026-03-30"), feb.end)
        assertEquals(d("2026-12-01"), Cycles.dateInCycle(c, 1))
        assertEquals(d("2026-11-10"), Cycles.dateInCycle(c, 10))
    }

    @Test fun rules() {
        assertEquals(30, Rules.savingsPercent("Gastos:70;Poupanças:30*"))
        assertEquals("50/30/20", Rules.label(Rules.presets[1]))
        assertEquals(null, Rules.validate(Rules.parse(Rules.presets[1])))
        assertEquals(true, Rules.validate(Rules.parse("A:70;B:80*;C:10"))!!.contains("160"))
        assertEquals(Rules.presets[1], Rules.serialize(Rules.parse(Rules.presets[1])))
    }

    @Test fun suggestionMatchesDoc() {
        val start = d("2026-11-05")
        val viagem = Goal(id = 1, name = "Viagem", target = 500000, deadlineDay = d("2027-07-30").toEpochDay(), createdDay = 0)
        val reserva = Goal(id = 2, name = "Reserva", target = 1000000, createdDay = 0)
        val saved = mapOf(1L to 0L, 2L to 200000L)
        val s = Planner.suggest(listOf(viagem, reserva), { saved[it] ?: 0 }, 90000, start)
        assertEquals(62500L, s.first { it.goal.id == 1L }.amount)
        assertEquals(27500L, s.first { it.goal.id == 2L }.amount)
        // valor insuficiente
        val s2 = Planner.suggest(listOf(viagem, reserva), { saved[it] ?: 0 }, 50000, start)
        assertEquals(50000L, s2.sumOf { it.amount })
        assertEquals(0L, s2.first { it.goal.id == 2L }.amount)
        // várias metas sem prazo por prioridade, com teto
        val a = Goal(id = 3, name = "A", target = 10000, priority = 3, createdDay = 0)
        val b = Goal(id = 4, name = "B", target = 1000000, priority = 1, createdDay = 0)
        val s3 = Planner.suggest(listOf(a, b), { 0 }, 100000, start)
        assertEquals(10000L, s3.first { it.goal.id == 3L }.amount)
        assertEquals(90000L, s3.first { it.goal.id == 4L }.amount)
    }

    @Test fun healthAndBalance() {
        val today = d("2026-11-14") // dia 10 do ciclo que começa em 05/11 (30 dias)
        val txs = listOf(
            Tx(kind = Kind.OPENING, value = 100000, epochDay = today.toEpochDay(), competenceDay = d("2026-11-05").toEpochDay()),
            Tx(kind = Kind.EXPENSE, value = 33000, epochDay = today.toEpochDay(), competenceDay = today.toEpochDay()),
            Tx(kind = Kind.EXPENSE, value = 5000, epochDay = today.toEpochDay(), competenceDay = today.toEpochDay(), cardId = 1),
        )
        val data = AppData(Settings(onboarded = true, monthlyIncome = 300000, payday = 5), emptyList(), txs,
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val f = Finance(data, today)
        assertEquals(67000L, f.balance) // compra no cartão não sai do saldo
        val h = f.health()
        assertEquals(210000L, h.free) // 70% de 3000, sem fixas
        assertEquals(38000L, h.spent)
        // esperado no dia 10: 2100 × 10/30 = 700; gasto 380 -> ritmo ~54%
        assertEquals(HealthLevel.OK, h.level)
    }
}
