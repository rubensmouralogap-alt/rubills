package com.rubills.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rubills.app.data.PlanStatus
import com.rubills.app.domain.Dates
import com.rubills.app.domain.Finance
import com.rubills.app.domain.Money
import java.time.LocalDate

@Composable
fun HomeScreen(vm: AppViewModel, f: Finance, nav: NavHostController) {
    val h = f.health()
    val b = f.budget()
    val plan = f.planFor(f.cycle)
    val today = f.today

    ScreenScaffold(
        title = "Rubills",
        actions = {
            IconButton(onClick = { nav.navigate("check") }) { Icon(Icons.Filled.Refresh, contentDescription = "Conferir saldo") }
        },
        fab = {
            ExtendedFloatingActionButton(
                onClick = { nav.navigate("entry") },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Lançar") },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---------- avisos
            if (plan == null) OpenMonthCard(vm, f, nav)
            else if (plan.status == PlanStatus.PENDING) {
                SectionCard(title = "Seu plano do mês está esperando", containerColor = MaterialTheme.colorScheme.primaryContainer,
                    onClick = { nav.navigate("plan") }) {
                    Text("Veja quanto guardar em cada meta e confirme.")
                }
            }
            f.invoicesToConfirm.forEach { inv ->
                val card = f.card(inv.cardId)
                val isToday = inv.dueEpoch == today.toEpochDay()
                SectionCard(
                    title = if (isToday) "Hoje é o dia do pagamento do ${card?.name ?: "cartão"}"
                    else "Fatura do ${card?.name ?: "cartão"} aguardando confirmação",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    onClick = { nav.navigate("invoice/${inv.id}?confirm=true") },
                ) {
                    Text("Vencimento ${Dates.full(inv.dueEpoch)} · fatura estimada ${Money.format(f.invoiceTotal(inv))}")
                    Text("Toque para confirmar o valor e o pagamento.", style = MaterialTheme.typography.bodySmall)
                }
            }
            val dueFixed = f.fixedFor(f.cycle).filter { it.paidTx == null && !it.dueDate.isAfter(today.plusDays(1)) }
            if (dueFixed.isNotEmpty()) {
                SectionCard(title = "Contas fixas para pagar", onClick = { nav.navigate("fixed") }) {
                    dueFixed.forEach { LabelValue("${it.fixed.name} · ${Dates.short(it.dueDate.toEpochDay())}", Money.format(it.fixed.value)) }
                }
            }
            if (f.uncategorizedCount > 0) {
                SectionCard(onClick = { nav.navigate("history?filter=uncat") }) {
                    Text("${f.uncategorizedCount} lançamento(s) sem categoria. Toque para classificar.")
                }
            }

            // ---------- saúde financeira
            SectionCard {
                Text("Saldo disponível", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.format(h.balance), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(Palette.health(h.level), 12)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when (h.level) {
                            com.rubills.app.domain.HealthLevel.OK -> "Saudável"
                            com.rubills.app.domain.HealthLevel.WARN -> "Atenção"
                            com.rubills.app.domain.HealthLevel.CRIT -> "Crítico"
                        },
                        fontWeight = FontWeight.SemiBold, color = Palette.health(h.level),
                    )
                }
                Text(h.reason, style = MaterialTheme.typography.bodyMedium)
            }

            SectionCard(title = "Este mês (${Dates.short(f.cycle.startDay)} a ${Dates.short(f.cycle.endDay)})") {
                LabelValue("Pode gastar por dia", Money.format(h.perDayAllowed), bold = true)
                LabelValue("Você está gastando por dia", Money.format(h.avgPerDay))
                LabelValue("Gasto livre usado", "${Money.format(h.spent)} de ${Money.format(h.free)}")
                val frac = if (h.free > 0) (h.spent.toFloat() / h.free).coerceIn(0f, 1f) else if (h.spent > 0) 1f else 0f
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = Palette.health(h.level))
                LabelValue("Faltam", "${h.daysLeft} dia(s)")
                LabelValue("Guardado nas metas", Money.format(h.saved))
            }

            SectionCard(title = "Compromissos do mês", onClick = { nav.navigate("plan") }) {
                LabelValue("Renda", Money.format(b.income))
                LabelValue("Para poupanças (${b.savingsPercent}%)", Money.format(b.savingsAmount))
                LabelValue("Despesas fixas", Money.format(b.fixed))
                if (b.installments > 0) LabelValue("Parcelas no cartão", Money.format(b.installments))
                val due = f.invoicesDueIn(f.cycle).sumOf { f.invoiceTotal(it) }
                if (due > 0) LabelValue("Faturas a pagar até ${Dates.short(f.cycle.endDay)}", Money.format(due))
                LabelValue("Saldo previsto no fim do mês", Money.format(h.projectedEnd),
                    valueColor = if (h.projectedEnd < 0) Palette.crit else androidx.compose.ui.graphics.Color.Unspecified, bold = true)
            }

            val cats = f.categoryBreakdown()
            SectionCard(title = "Gastos por categoria") {
                if (cats.isEmpty()) Text("Nenhum gasto neste mês ainda.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                cats.forEach { cs ->
                    val c = f.category(cs.categoryId)
                    val pct = if (b.income > 0) Money.percent(cs.value.toDouble() / b.income) else "-"
                    val trend = when {
                        cs.previous == 0L -> ""
                        cs.value > cs.previous -> " ▲"
                        cs.value < cs.previous -> " ▼"
                        else -> ""
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${c?.emoji ?: "❔"} ${c?.name ?: "Sem categoria"}", Modifier.weight(1f))
                        Text("$pct  ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Money.format(cs.value) + trend, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (cats.any { it.previous > 0 }) {
                    Text("▲▼ comparado ao mês anterior · % da renda", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(72.dp))
        }
    }
}

@Composable
private fun OpenMonthCard(vm: AppViewModel, f: Finance, nav: NavHostController) {
    var income by remember { mutableStateOf(Money.toInput(f.data.settings.monthlyIncome)) }
    SectionCard(title = "Abrir o mês", containerColor = MaterialTheme.colorScheme.primaryContainer) {
        Text("O salário deste ciclo (${Dates.short(f.cycle.startDay)} a ${Dates.short(f.cycle.endDay)}) já caiu? Confirme o valor:")
        MoneyField(income, { income = it }, "Renda do mês")
        val v = Money.parse(income)
        Button(
            enabled = v != null && v > 0,
            onClick = { vm.run(then = { nav.navigate("plan") }) { openMonth(f.cycle, v!!, LocalDate.now()) } },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Recebi o salário") }
    }
}
