package com.rubills.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rubills.app.data.Card
import com.rubills.app.data.Invoice
import com.rubills.app.data.InvoiceStatus
import com.rubills.app.domain.Dates
import com.rubills.app.domain.Finance
import com.rubills.app.domain.Money
import java.time.LocalDate

fun statusLabel(f: Finance, inv: Invoice): String = when (inv.status) {
    InvoiceStatus.PAID -> "Paga"
    InvoiceStatus.PARTIAL -> "Paga em parte"
    InvoiceStatus.UNPAID -> "Não paga"
    else -> when {
        inv.dueEpoch <= f.today.toEpochDay() -> "Aguardando confirmação"
        inv.closingEpoch >= f.today.toEpochDay() -> "Aberta"
        else -> "Fechada"
    }
}

/** US-38: lista de cartões com fatura atual e limite. */
@Composable
fun CardsScreen(f: Finance, nav: NavHostController) {
    val cards = f.data.cards.filter { !it.archived }
    ScreenScaffold(
        title = "Cartões",
        fab = { FloatingActionButton(onClick = { nav.navigate("cardEdit/0") }) { Icon(Icons.Filled.Add, contentDescription = "Novo cartão") } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (cards.isEmpty()) item { EmptyState("Cadastre seus cartões para o app saber em que fatura cada compra cai.") }
            items(cards, key = { it.id }) { c ->
                val inv = f.currentInvoice(c)
                val used = f.limitUsed(c)
                SectionCard(onClick = { nav.navigate("card/${c.id}") }) {
                    Text("💳 ${c.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Melhor dia de compra: ${c.bestDay} · Vencimento: dia ${c.dueDay}", style = MaterialTheme.typography.bodySmall)
                    if (inv != null) {
                        LabelValue("Fatura atual (vence ${Dates.short(inv.dueEpoch)})", Money.format(f.invoiceTotal(inv)), bold = true)
                    } else {
                        LabelValue("Fatura atual", Money.format(0))
                    }
                    c.creditLimit?.let { lim ->
                        LabelValue("Limite usado", "${Money.format(used)} de ${Money.format(lim)}")
                        LinearProgressIndicator(
                            progress = { if (lim > 0) (used.toFloat() / lim).coerceIn(0f, 1f) else 0f },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CardDetailScreen(f: Finance, nav: NavHostController, id: Long) {
    val c = f.data.cards.firstOrNull { it.id == id }
    if (c == null) { EmptyState("Cartão não encontrado."); return }
    val invoices = f.invoicesOf(c.id)
    val open = invoices.filter { it.status == InvoiceStatus.OPEN }
    val closed = invoices.filter { it.status != InvoiceStatus.OPEN }.reversed()

    ScreenScaffold(
        title = "💳 ${c.name}",
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate("cardEdit/${c.id}") }) { Icon(Icons.Filled.Edit, contentDescription = "Editar") } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard {
                    LabelValue("Melhor dia de compra", "dia ${c.bestDay}")
                    LabelValue("Fechamento", "dia ${if (c.bestDay > 1) c.bestDay - 1 else 31} (véspera do melhor dia)")
                    LabelValue("Vencimento", "dia ${c.dueDay}")
                    c.creditLimit?.let { LabelValue("Limite usado", "${Money.format(f.limitUsed(c))} de ${Money.format(it)}") }
                }
            }
            item { Text("Faturas abertas e futuras", style = MaterialTheme.typography.titleMedium) }
            if (open.isEmpty()) item { Text("Nenhuma compra lançada neste cartão.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(open, key = { it.id }) { inv -> InvoiceRow(f, inv) { nav.navigate("invoice/${inv.id}") } }
            if (closed.isNotEmpty()) item { Text("Faturas anteriores", style = MaterialTheme.typography.titleMedium) }
            items(closed, key = { it.id }) { inv -> InvoiceRow(f, inv) { nav.navigate("invoice/${inv.id}") } }
        }
    }
}

@Composable
private fun InvoiceRow(f: Finance, inv: Invoice, onClick: () -> Unit) {
    SectionCard(onClick = onClick) {
        LabelValue("Vence ${Dates.full(inv.dueEpoch)}", Money.format(inv.confirmedTotal ?: f.invoiceTotal(inv)), bold = true)
        Text("${statusLabel(f, inv)} · fecha ${Dates.short(inv.closingEpoch)} · ${f.invoiceItems(inv).size} item(ns)",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** US-39: itens da fatura e confirmação do pagamento. */
@Composable
fun InvoiceScreen(vm: AppViewModel, f: Finance, nav: NavHostController, id: Long, autoConfirm: Boolean) {
    val inv = f.data.invoices.firstOrNull { it.id == id }
    if (inv == null) { EmptyState("Fatura não encontrada."); return }
    val card = f.card(inv.cardId)
    val items = f.invoiceItems(inv).sortedByDescending { it.epochDay }
    var confirm by remember { mutableStateOf(autoConfirm && inv.status == InvoiceStatus.OPEN) }
    var editing by remember { mutableStateOf<com.rubills.app.data.Tx?>(null) }

    ScreenScaffold(title = "Fatura ${card?.name ?: ""}", onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                SectionCard(Modifier.padding(16.dp)) {
                    LabelValue("Vencimento", Dates.full(inv.dueEpoch))
                    LabelValue("Fechamento", Dates.full(inv.closingEpoch))
                    LabelValue("Situação", statusLabel(f, inv))
                    LabelValue("Total estimado", Money.format(f.invoiceTotal(inv)), bold = true)
                    inv.confirmedTotal?.let { LabelValue("Total confirmado", Money.format(it)) }
                    inv.paid?.let { LabelValue("Valor pago", Money.format(it)) }
                    if (inv.status == InvoiceStatus.OPEN) {
                        Button(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) { Text("Confirmar pagamento") }
                    }
                }
            }
            if (items.isEmpty()) item { EmptyState("Fatura sem itens.") }
            items(items, key = { it.id }) { t -> TxRow(f, t) { editing = t } }
        }
    }
    if (confirm && card != null) {
        ConfirmInvoiceDialog(
            f, inv, card,
            onConfirm = { total, paid -> vm.run { confirmInvoice(inv, f.invoiceTotal(inv), total, paid, LocalDate.now()) } },
            onDismiss = { confirm = false },
        )
    }
    editing?.let { t -> EditTxDialog(vm, f, t) { editing = null } }
}

@Composable
private fun ConfirmInvoiceDialog(f: Finance, inv: Invoice, card: Card, onConfirm: (Long, Long) -> Unit, onDismiss: () -> Unit) {
    val estimated = f.invoiceTotal(inv)
    var total by remember { mutableStateOf(Money.toInput(estimated)) }
    var paid by remember { mutableStateOf(Money.toInput(estimated)) }
    var outcome by remember { mutableStateOf(InvoiceStatus.PAID) }
    val t = Money.parse(total)
    val p = when (outcome) { InvoiceStatus.UNPAID -> 0L; InvoiceStatus.PAID -> t; else -> Money.parse(paid) }
    val isToday = inv.dueEpoch == f.today.toEpochDay()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isToday) "Hoje é o dia do pagamento" else "Confirmar fatura") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cartão ${card.name}, vencimento ${Dates.full(inv.dueEpoch)}.")
                Text("Fatura estimada: ${Money.format(estimated)}", fontWeight = FontWeight.SemiBold)
                MoneyField(total, { total = it }, "Valor total da fatura")
                Text("Esta dívida foi paga?", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = outcome == InvoiceStatus.PAID, onClick = { outcome = InvoiceStatus.PAID }, label = { Text("Total") })
                    FilterChip(selected = outcome == InvoiceStatus.PARTIAL, onClick = { outcome = InvoiceStatus.PARTIAL }, label = { Text("Parte") })
                    FilterChip(selected = outcome == InvoiceStatus.UNPAID, onClick = { outcome = InvoiceStatus.UNPAID }, label = { Text("Não paguei") })
                }
                if (outcome == InvoiceStatus.PARTIAL) MoneyField(paid, { paid = it }, "Valor total pago")
                if (t != null && t != estimated) {
                    Text("A diferença de ${Money.format(t - estimated)} vira um item \"Não identificado\" na fatura.",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (t != null && p != null && p < t) {
                    Text("Ficam ${Money.format(t - p)} em aberto, que vão para a próxima fatura como dívida.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.crit)
                }
                if (p != null && p > 0) Text("${Money.format(p)} sairão do seu saldo.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = t != null && t >= 0 && p != null && p >= 0 && p <= t, onClick = {
                onConfirm(t!!, p!!)
                onDismiss()
            }) { Text("Confirmar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Depois") } },
    )
}

/** US-35: cadastrar ou editar cartão. */
@Composable
fun CardEditScreen(vm: AppViewModel, f: Finance, nav: NavHostController, id: Long) {
    val existing = f.data.cards.firstOrNull { it.id == id }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var best by remember { mutableStateOf(existing?.bestDay?.toString() ?: "") }
    var due by remember { mutableStateOf(existing?.dueDay?.toString() ?: "") }
    var limit by remember { mutableStateOf(existing?.creditLimit?.let { Money.toInput(it) } ?: "") }
    val b = best.toIntOrNull()
    val d = due.toIntOrNull()
    val valid = name.isNotBlank() && b != null && b in 1..31 && d != null && d in 1..31

    ScreenScaffold(title = if (existing == null) "Novo cartão" else "Editar cartão", onBack = { nav.popBackStack() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextInput(name, { name = it }, "Nome (ex.: Nubank)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayField(best, { best = it }, "Melhor dia de compra", Modifier.weight(1f))
                DayField(due, { due = it }, "Dia do vencimento", Modifier.weight(1f))
            }
            MoneyField(limit, { limit = it }, "Limite (opcional)")
            if (valid) {
                val slot = com.rubills.app.domain.CardMath.slots(LocalDate.now(), b!!, d!!, 1).first()
                Text("Uma compra feita hoje cai na fatura que vence em ${Dates.full(slot.due.toEpochDay())}.",
                    color = MaterialTheme.colorScheme.primary)
            }
            Text("O fechamento é a véspera do melhor dia de compra. Compras a partir do melhor dia vão para a fatura seguinte.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                enabled = valid,
                onClick = {
                    val c = (existing ?: Card(name = "", bestDay = 1, dueDay = 1)).copy(
                        name = name.trim(), bestDay = b!!, dueDay = d!!, creditLimit = Money.parse(limit)?.takeIf { it > 0 },
                    )
                    vm.run(then = { nav.popBackStack() }) { saveCard(c) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Salvar") }
            if (existing != null) {
                TextButton(onClick = { vm.run(then = { nav.goTab("cards") }) { saveCard(existing.copy(archived = true)) } }) {
                    Text("Arquivar cartão", color = Palette.crit)
                }
            }
        }
    }
}
