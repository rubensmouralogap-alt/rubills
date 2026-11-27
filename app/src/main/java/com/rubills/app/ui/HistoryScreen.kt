package com.rubills.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rubills.app.data.Kind
import com.rubills.app.data.Tag
import com.rubills.app.data.Tx
import com.rubills.app.domain.Cycles
import com.rubills.app.domain.Dates
import com.rubills.app.domain.Finance
import com.rubills.app.domain.Money
import java.time.LocalDate

private val filters = listOf(
    "all" to "Todos", "expense" to "Gastos", "income" to "Entradas", "goal" to "Metas",
    "card" to "Cartão", "uncat" to "Sem categoria",
)

/** US-31: extrato com filtros; US-06/07: classificar, editar e excluir. */
@Composable
fun HistoryScreen(vm: AppViewModel, f: Finance, nav: NavHostController, initialFilter: String) {
    var filter by remember { mutableStateOf(initialFilter) }
    var cycle by remember { mutableStateOf(f.cycle) }
    var categoryFilter by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<Tx?>(null) }

    val list = f.data.txs.filter { t ->
        (filter == "uncat" || cycle.contains(t.competenceDay)) &&
            when (filter) {
                "expense" -> t.kind == Kind.EXPENSE
                "income" -> t.kind == Kind.INCOME || t.kind == Kind.OPENING
                "goal" -> t.goalId != null
                "card" -> t.cardId != null
                "uncat" -> t.kind == Kind.EXPENSE && t.categoryId == null && t.tag == Tag.NONE
                else -> true
            } && (categoryFilter == null || t.categoryId == categoryFilter)
    }.sortedWith(compareByDescending<Tx> { it.competenceDay }.thenByDescending { it.id })

    ScreenScaffold(
        title = "Extrato",
        fab = { FloatingActionButton(onClick = { nav.navigate("entry") }) { Icon(Icons.Filled.Add, contentDescription = "Lançar") } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (filter != "uncat") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { cycle = Cycles.previous(cycle, f.payday) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mês anterior")
                    }
                    Text("${Dates.full(cycle.startDay)} a ${Dates.full(cycle.endDay)}", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { cycle = Cycles.next(cycle, f.payday) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Próximo mês")
                    }
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { (key, label) ->
                    FilterChip(selected = filter == key, onClick = { filter = key }, label = { Text(label) })
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(f.data.categories.filter { !it.archived }, key = { it.id }) { c ->
                    FilterChip(
                        selected = categoryFilter == c.id,
                        onClick = { categoryFilter = if (categoryFilter == c.id) null else c.id },
                        label = { Text("${c.emoji} ${c.name}") },
                    )
                }
            }
            if (list.isEmpty()) EmptyState("Nenhum lançamento aqui.")
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(list, key = { it.id }) { t ->
                    TxRow(f, t) { editing = t }
                    HorizontalDivider()
                }
            }
        }
    }
    editing?.let { t -> EditTxDialog(vm, f, t) { editing = null } }
}

fun txTitle(f: Finance, t: Tx): String {
    if (t.description.isNotBlank()) return t.description
    f.category(t.categoryId)?.let { return it.name }
    return when (t.kind) {
        Kind.OPENING -> "Saldo inicial"
        Kind.INCOME -> "Entrada"
        Kind.GOAL_DEPOSIT -> "Guardado em ${f.data.goals.firstOrNull { it.id == t.goalId }?.name ?: "meta"}"
        Kind.GOAL_WITHDRAW -> "Retirado de ${f.data.goals.firstOrNull { it.id == t.goalId }?.name ?: "meta"}"
        Kind.CARD_PAYMENT -> "Pagamento de fatura"
        else -> "Gasto"
    }
}

@Composable
fun TxRow(f: Finance, t: Tx, onClick: () -> Unit) {
    val cat = f.category(t.categoryId)
    val card = f.card(t.cardId)
    val positive: Boolean? = when (t.kind) {
        Kind.INCOME, Kind.OPENING, Kind.GOAL_WITHDRAW -> true
        Kind.EXPENSE -> if (t.cardId != null) null else false
        else -> false
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            when {
                cat != null -> cat.emoji
                t.goalId != null -> "🎯"
                t.kind == Kind.CARD_PAYMENT -> "💳"
                t.kind == Kind.INCOME || t.kind == Kind.OPENING -> "💰"
                else -> "❔"
            },
            style = MaterialTheme.typography.titleLarge,
        )
        Column(Modifier.weight(1f)) {
            Text(txTitle(f, t), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            val extra = buildList {
                add(Dates.short(t.epochDay))
                if (card != null) add("💳 ${card.name}")
                if (t.installments > 0) add("${t.installment}/${t.installments}")
                if (t.fixedId != null) add("fixa")
            }.joinToString(" · ")
            Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AmountText(t.value, positive)
    }
}

@Composable
fun EditTxDialog(vm: AppViewModel, f: Finance, t: Tx, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(Money.toInput(t.value)) }
    var description by remember { mutableStateOf(t.description) }
    var categoryId by remember { mutableStateOf(t.categoryId) }
    var date by remember { mutableStateOf(LocalDate.ofEpochDay(t.epochDay)) }
    var confirmDelete by remember { mutableStateOf(false) }
    val isGroup = t.groupId != null && t.cardId != null
    val v = Money.parse(value)
    val canEditDate = t.cardId == null && t.fixedId == null && t.goalId == null && t.tag == Tag.NONE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar lançamento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(value, { value = it }, if (isGroup) "Valor desta parcela" else "Valor")
                TextInput(description, { description = it }, "Descrição")
                if (t.kind == Kind.EXPENSE || t.kind == Kind.INCOME) {
                    Text("Categoria", style = MaterialTheme.typography.labelLarge)
                    CategoryPicker(f.data.categories, categoryId) { categoryId = it }
                }
                if (canEditDate) DateField("Data", date, { date = it })
                TextButton(onClick = { confirmDelete = true }) {
                    Text(if (isGroup) "Excluir todas as ${t.installments} parcelas" else "Excluir lançamento", color = Palette.crit)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = v != null && v != 0L, onClick = {
                val day = date.toEpochDay()
                val updated = t.copy(
                    value = v!!, description = description.trim(), categoryId = categoryId,
                    epochDay = if (canEditDate) day else t.epochDay,
                    competenceDay = if (canEditDate) day else t.competenceDay,
                )
                vm.run { updateTx(updated) }
                onDismiss()
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
    if (confirmDelete) {
        ConfirmDialog(
            title = "Excluir?",
            text = "O saldo será recalculado. Esta ação não pode ser desfeita.",
            confirmLabel = "Excluir",
            onConfirm = { vm.run { deleteTx(t) }; onDismiss() },
            onDismiss = { confirmDelete = false },
        )
    }
}
