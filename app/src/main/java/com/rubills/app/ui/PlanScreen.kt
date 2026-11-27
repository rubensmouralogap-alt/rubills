package com.rubills.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rubills.app.data.PlanStatus
import com.rubills.app.domain.Band
import com.rubills.app.domain.Dates
import com.rubills.app.domain.Finance
import com.rubills.app.domain.Money
import com.rubills.app.domain.Planner
import com.rubills.app.domain.Rules
import java.time.LocalDate

/** US-19 a 22: regra de divisão, sugestão por meta, aceitar/ajustar/recusar e o porquê. */
@Composable
fun PlanScreen(vm: AppViewModel, f: Finance, nav: NavHostController) {
    val cycle = f.cycle
    val plan = f.planFor(cycle)
    val b = f.budget(cycle)
    val locked = plan?.status == PlanStatus.ACCEPTED
    var editingRule by remember { mutableStateOf(false) }

    val goals = f.data.goals.filter { !it.archived }
    val suggestions = remember(f.data, b.savingsAmount) {
        Planner.suggest(goals, { f.goalSaved(it) }, b.savingsAmount, cycle.start)
    }
    val edits = remember(suggestions) { mutableStateMapOf<Long, String>() }
    val expanded = remember { mutableStateMapOf<Long, Boolean>() }
    fun valueOf(goalId: Long, suggested: Long): Long = edits[goalId]?.let { Money.parse(it) ?: 0 } ?: suggested
    val allocated = suggestions.sumOf { valueOf(it.goal.id, it.amount) }

    ScreenScaffold(title = "Plano do mês", onBack = { nav.popBackStack() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("${Dates.full(cycle.startDay)} a ${Dates.full(cycle.endDay)}", color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (plan == null) {
                SectionCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Text("Abra o mês na tela inicial (\"Recebi o salário\") para confirmar a renda deste ciclo. " +
                        "Abaixo está uma prévia com a renda cadastrada.")
                }
            }

            SectionCard(title = "Regra de divisão") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Rules.presets.forEach { r ->
                        FilterChip(
                            selected = b.rule == r, enabled = !locked,
                            onClick = { vm.run { setRule(r, cycle) } },
                            label = { Text(Rules.label(r)) },
                        )
                    }
                    FilterChip(
                        selected = b.rule !in Rules.presets, enabled = !locked,
                        onClick = { editingRule = true }, label = { Text("Personalizada") },
                    )
                }
                Rules.parse(b.rule).forEach { band ->
                    LabelValue("${band.name} (${band.percent}%)" + if (band.savings) " · poupança" else "",
                        Money.format(b.income * band.percent / 100))
                }
            }

            SectionCard(title = "Quanto sobra para gastar") {
                LabelValue("Renda", Money.format(b.income))
                LabelValue("Para poupanças (${b.savingsPercent}%)", "− ${Money.format(b.savingsAmount)}")
                LabelValue("Despesas fixas", "− ${Money.format(b.fixed)}")
                if (b.installments > 0) LabelValue("Parcelas de compras anteriores", "− ${Money.format(b.installments)}")
                LabelValue("Gasto livre no mês", Money.format(b.free), bold = true,
                    valueColor = if (b.free < 0) Palette.crit else androidx.compose.ui.graphics.Color.Unspecified)
                LabelValue("Por dia (${cycle.days} dias)", Money.format(if (b.free > 0) b.free / cycle.days else 0))
                if (b.free < 0) {
                    Text("As fixas e parcelas passam da faixa de gastos. Considere uma regra com menos poupança, como 80/20.",
                        color = Palette.crit, style = MaterialTheme.typography.bodySmall)
                }
                val due = f.invoicesDueIn(cycle).sumOf { f.invoiceTotal(it) }
                if (due > 0) {
                    Text("Faturas de cartão que vencem até ${Dates.short(cycle.endDay)}: ${Money.format(due)} " +
                        "(compras já contadas nos meses em que foram feitas).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SectionCard(title = "Sugestão para as poupanças") {
                if (locked) {
                    Text("Plano aceito: ${Money.format(plan!!.savingsTarget)} guardados neste mês.", fontWeight = FontWeight.SemiBold)
                    Text("Para guardar mais, use \"Guardar\" dentro de cada meta.", style = MaterialTheme.typography.bodySmall)
                } else if (goals.isEmpty()) {
                    Text("Crie uma meta para receber sugestões.")
                    OutlinedButton(onClick = { nav.navigate("goalEdit/0") }) { Text("Criar meta") }
                } else {
                    if (suggestions.isEmpty()) Text("Todas as metas já foram atingidas. 🎉")
                    suggestions.forEach { s ->
                        val v = valueOf(s.goal.id, s.amount)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${s.goal.emoji} ${s.goal.name}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                TextButton(onClick = { expanded[s.goal.id] = !(expanded[s.goal.id] ?: false) }) {
                                    Text(if (expanded[s.goal.id] == true) "Ocultar" else "Por quê?")
                                }
                            }
                            MoneyField(
                                edits[s.goal.id] ?: Money.toInput(s.amount),
                                { edits[s.goal.id] = it },
                                "Sugerido: ${Money.format(s.amount)}",
                            )
                            if (expanded[s.goal.id] == true) {
                                Text(s.why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (v != s.amount) Text("Ajustado por você", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    LabelValue("Total a guardar", Money.format(allocated), bold = true)
                    val diff = b.savingsAmount - allocated
                    if (diff > 0) LabelValue("Fica no saldo", Money.format(diff))
                    if (diff < 0) LabelValue("Acima da faixa de poupança", Money.format(-diff), valueColor = Palette.warn)
                    if (allocated > f.balance) {
                        Text("Seu saldo disponível (${Money.format(f.balance)}) é menor que o total a guardar.",
                            color = Palette.crit, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { vm.run(then = { nav.popBackStack() }) { skipPlan(cycle, b.income, b.rule) } },
                            modifier = Modifier.weight(1f),
                        ) { Text("Pular este mês") }
                        Button(
                            enabled = allocated > 0,
                            onClick = {
                                val alloc = suggestions.associate { it.goal.id to valueOf(it.goal.id, it.amount) }
                                vm.run(then = { nav.popBackStack() }) { acceptPlan(cycle, b.income, b.rule, alloc, LocalDate.now()) }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Aceitar") }
                    }
                    if (plan?.status == PlanStatus.SKIPPED) {
                        Text("Você pulou este mês. Ainda pode aceitar o plano.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    if (editingRule) {
        RuleEditorDialog(b.rule, onSave = { r -> vm.run { setRule(r, cycle) } }, onDismiss = { editingRule = false })
    }
}

@Composable
private fun RuleEditorDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val bands = remember {
        mutableStateListOf<Band>().apply {
            addAll(if (current in Rules.presets) Rules.parse("Gastos:70;Lazer:10;Poupanças:20*") else Rules.parse(current))
        }
    }
    val error = Rules.validate(bands)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Regra personalizada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("De 2 a 4 faixas, somando 100%. Marque qual é a poupança.", style = MaterialTheme.typography.bodySmall)
                bands.forEachIndexed { i, band ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RadioButton(selected = band.savings, onClick = {
                            bands.indices.forEach { j -> bands[j] = bands[j].copy(savings = j == i) }
                        })
                        TextInput(band.name, { bands[i] = band.copy(name = it) }, "Nome", Modifier.weight(1f))
                        DayField(band.percent.toString(), { bands[i] = band.copy(percent = it.toIntOrNull() ?: 0) }, "%", Modifier.width(64.dp))
                        if (bands.size > 2) IconButton(onClick = { bands.removeAt(i) }) { Icon(Icons.Filled.Delete, contentDescription = "Remover") }
                    }
                }
                if (bands.size < 4) TextButton(onClick = { bands.add(Band("Nova faixa", 0, false)) }) { Text("+ Adicionar faixa") }
                Text(error ?: "Soma: 100% ✓", color = if (error != null) Palette.crit else Palette.ok, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = error == null, onClick = { onSave(Rules.serialize(bands)); onDismiss() }) { Text("Usar esta regra") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
