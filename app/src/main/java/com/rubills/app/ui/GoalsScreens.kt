package com.rubills.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rubills.app.data.Goal
import com.rubills.app.domain.Dates
import com.rubills.app.domain.Finance
import com.rubills.app.domain.GoalStatus
import com.rubills.app.domain.Money
import java.time.LocalDate

/** US-15: lista de poupanças. */
@Composable
fun GoalsScreen(f: Finance, nav: NavHostController) {
    val goals = f.data.goals.filter { !it.archived }
    ScreenScaffold(
        title = "Metas",
        fab = { FloatingActionButton(onClick = { nav.navigate("goalEdit/0") }) { Icon(Icons.Filled.Add, contentDescription = "Nova meta") } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard {
                    LabelValue("Total guardado", Money.format(f.totalSaved), bold = true)
                    LabelValue("Guardado neste mês", Money.format(f.savedIn(f.cycle)))
                }
            }
            if (goals.isEmpty()) item { EmptyState("Crie sua primeira meta, como uma viagem ou uma reserva de emergência.") }
            items(goals, key = { it.id }) { g ->
                val s = f.goalStatus(g)
                SectionCard(onClick = { nav.navigate("goal/${g.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.emoji, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(g.name, fontWeight = FontWeight.SemiBold)
                            Text("${Money.format(s.saved)} de ${Money.format(g.target)}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(Money.percent(s.progress.toDouble()), fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().height(8.dp))
                    Text(etaText(s), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

fun etaText(s: GoalStatus): String = when {
    s.missing == 0L -> "Meta atingida! 🎉"
    s.eta == null -> "Sem depósitos recentes para estimar a chegada."
    else -> "No ritmo atual, chega em ${Dates.monthYear(s.eta)}" +
        when (s.onTrack) { true -> " · dentro do prazo"; false -> " · atrasado"; null -> "" }
}

/** US-16/17: detalhe, estimativa, depósito e retirada. */
@Composable
fun GoalDetailScreen(vm: AppViewModel, f: Finance, nav: NavHostController, id: Long) {
    val g = f.data.goals.firstOrNull { it.id == id }
    if (g == null) { EmptyState("Meta não encontrada."); return }
    val s = f.goalStatus(g)
    var deposit by remember { mutableStateOf(false) }
    var withdraw by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = "${g.emoji} ${g.name}",
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = { nav.navigate("goalEdit/${g.id}") }) { Icon(Icons.Filled.Edit, contentDescription = "Editar") }
            IconButton(onClick = { delete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Excluir") }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text(Money.format(s.saved), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("de ${Money.format(g.target)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { deposit = true }, modifier = Modifier.weight(1f)) { Text("Guardar") }
                    OutlinedButton(onClick = { withdraw = true }, enabled = s.saved > 0, modifier = Modifier.weight(1f)) { Text("Retirar") }
                }
            }
            SectionCard(title = "Estimativa") {
                LabelValue("Falta", Money.format(s.missing), bold = true)
                g.deadlineDay?.let { LabelValue("Prazo", Dates.full(it)) }
                s.requiredPerMonth?.let { LabelValue("Precisa guardar por mês", Money.format(it)) }
                LabelValue("Você guardou em média (últimos 3 meses)", Money.format(s.avgPerMonth))
                s.monthsToGo?.let { if (it > 0) LabelValue("Meses até chegar no ritmo atual", it.toString()) }
                Text(etaText(s), fontWeight = FontWeight.SemiBold,
                    color = if (s.onTrack == false) Palette.crit else MaterialTheme.colorScheme.primary)
                Text(
                    "Cálculo: falta ÷ média mensal dos últimos 3 meses" +
                        if (s.requiredPerMonth != null) ". Necessário por mês = falta ÷ meses até o prazo." else ".",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SectionCard(title = "Histórico") {
                val hist = f.goalHistory(g.id)
                if (hist.isEmpty()) Text("Nenhum depósito ainda.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                hist.forEach { t ->
                    val dep = t.kind == com.rubills.app.data.Kind.GOAL_DEPOSIT
                    LabelValue("${Dates.full(t.epochDay)} · ${t.description}", (if (dep) "+ " else "− ") + Money.format(t.value),
                        valueColor = if (dep) Palette.income else Palette.crit)
                }
            }
        }
    }
    if (deposit) {
        MoneyDialog("Guardar em ${g.name}", 0, "Guardar", "O valor sai do seu saldo disponível (${Money.format(f.balance)}).",
            onConfirm = { v -> vm.run { moveGoal(g.id, v, true, LocalDate.now()) } }, onDismiss = { deposit = false })
    }
    if (withdraw) {
        MoneyDialog("Retirar de ${g.name}", 0, "Retirar", "Disponível na meta: ${Money.format(s.saved)}. O valor volta para o saldo.",
            onConfirm = { v -> vm.run { moveGoal(g.id, minOf(v, s.saved), false, LocalDate.now()) } }, onDismiss = { withdraw = false })
    }
    if (delete) {
        ConfirmDialog("Excluir meta?", "O valor guardado (${Money.format(s.saved)}) volta para o saldo. Não dá para desfazer.", "Excluir",
            onConfirm = { vm.run(then = { nav.popBackStack() }) { deleteGoal(g.id) } }, onDismiss = { delete = false })
    }
}

/** US-15: criar ou editar meta. */
@Composable
fun GoalEditScreen(vm: AppViewModel, f: Finance, nav: NavHostController, id: Long) {
    val existing = f.data.goals.firstOrNull { it.id == id }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var emoji by remember { mutableStateOf(existing?.emoji ?: "🎯") }
    var target by remember { mutableStateOf(existing?.let { Money.toInput(it.target) } ?: "") }
    var hasDeadline by remember { mutableStateOf(existing?.deadlineDay != null) }
    var deadline by remember { mutableStateOf(existing?.deadlineDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now().plusMonths(12)) }
    var priority by remember { mutableIntStateOf(existing?.priority ?: 2) }
    val t = Money.parse(target)

    ScreenScaffold(title = if (existing == null) "Nova meta" else "Editar meta", onBack = { nav.popBackStack() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(emoji, { emoji = it.take(4) }, "Ícone", Modifier.width(96.dp))
                TextInput(name, { name = it }, "Nome (ex.: Viagem)", Modifier.weight(1f))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("🎯", "✈️", "🏠", "🚗", "🛟", "🎓", "💍", "📱").forEach { e ->
                    FilterChip(selected = emoji == e, onClick = { emoji = e }, label = { Text(e) })
                }
            }
            MoneyField(target, { target = it }, "Quanto quer juntar")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = hasDeadline, onCheckedChange = { hasDeadline = it })
                Text("Tem prazo")
            }
            if (hasDeadline) DateField("Prazo", deadline, { deadline = it })
            Text("Prioridade", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Baixa", 2 to "Média", 3 to "Alta").forEach { (p, l) ->
                    FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(l) })
                }
            }
            Text("Metas com prazo recebem primeiro. A prioridade decide como o restante é dividido entre as metas sem prazo.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                enabled = name.isNotBlank() && t != null && t > 0,
                onClick = {
                    val g = (existing ?: Goal(name = "", target = 0, createdDay = LocalDate.now().toEpochDay())).copy(
                        name = name.trim(), emoji = emoji.ifBlank { "🎯" }, target = t!!,
                        deadlineDay = if (hasDeadline) deadline.toEpochDay() else null, priority = priority,
                    )
                    vm.run(then = { nav.popBackStack() }) { saveGoal(g) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Salvar") }
        }
    }
}
