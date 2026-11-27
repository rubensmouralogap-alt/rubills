package com.rubills.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rubills.app.data.Backup
import com.rubills.app.data.BackupData
import com.rubills.app.data.Category
import com.rubills.app.data.FixedExpense
import com.rubills.app.domain.Dates
import com.rubills.app.domain.FixedStatus
import com.rubills.app.domain.Finance
import com.rubills.app.domain.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// ======================================================================= Mais

@Composable
fun MoreScreen(nav: NavHostController) {
    val items = listOf(
        Triple("📊", "Plano do mês", "plan") to "Regra de divisão e sugestão para as metas",
        Triple("📌", "Despesas fixas", "fixed") to "Contas do mês, pagas e a pagar",
        Triple("🔄", "Conferir saldo", "check") to "Corrigir o saldo com o valor do banco",
        Triple("🏷️", "Categorias", "categories") to "Criar e editar setores de gasto",
        Triple("⚙️", "Renda e dia do salário", "settings") to "Configurações gerais",
        Triple("💾", "Backup e exportação", "backup") to "Salvar, restaurar e exportar CSV",
    )
    ScreenScaffold(title = "Mais") { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(items) { (t, sub) ->
                ListItem(
                    leadingContent = { Text(t.first, style = MaterialTheme.typography.titleLarge) },
                    headlineContent = { Text(t.second) },
                    supportingContent = { Text(sub) },
                    modifier = Modifier.clickable { nav.navigate(t.third) },
                )
                HorizontalDivider()
            }
        }
    }
}

// ======================================================================= M3 fixas

/** US-08/09: cadastrar fixas e confirmar o pagamento do mês. */
@Composable
fun FixedScreen(vm: AppViewModel, f: Finance, nav: NavHostController) {
    val list = f.fixedFor(f.cycle)
    var paying by remember { mutableStateOf<FixedStatus?>(null) }
    var editing by remember { mutableStateOf<FixedExpense?>(null) }
    var creating by remember { mutableStateOf(false) }
    val upcoming = f.data.fixed.filter { it.active && it.startDay > f.cycle.endDay }

    ScreenScaffold(
        title = "Despesas fixas",
        onBack = { nav.popBackStack() },
        fab = { FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, contentDescription = "Nova fixa") } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SectionCard {
                    LabelValue("Total de fixas no mês", Money.format(f.fixedCommitment(f.cycle)), bold = true)
                    LabelValue("Já pagas", Money.format(list.filter { it.paidTx != null }.sumOf { it.paidTx!!.value }))
                    LabelValue("A pagar", Money.format(list.filter { it.paidTx == null }.sumOf { it.fixed.value }))
                    Text("A fixa só sai do saldo quando você confirma o pagamento.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (list.isEmpty()) item { EmptyState("Nenhuma despesa fixa. Toque em + para cadastrar aluguel, internet etc.") }
            items(list, key = { it.fixed.id }) { st ->
                val fx = st.fixed
                val cat = f.category(fx.categoryId)
                SectionCard(onClick = { editing = fx }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${cat?.emoji ?: "📌"} ${fx.name}", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Vence ${Dates.short(st.dueDate.toEpochDay())}" +
                                    (fx.remaining?.let { " · faltam $it parcela(s)" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(Money.format(st.paidTx?.value ?: fx.value), fontWeight = FontWeight.SemiBold)
                    }
                    val paid = st.paidTx
                    if (paid != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✓ Paga em ${Dates.short(paid.epochDay)}", color = Palette.ok, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.run { deleteTx(paid) } }) { Text("Desfazer") }
                        }
                    } else {
                        Button(onClick = { paying = st }, modifier = Modifier.fillMaxWidth()) { Text("Marcar como paga") }
                    }
                }
            }
            if (upcoming.isNotEmpty()) {
                item { Text("Começam no próximo mês", style = MaterialTheme.typography.titleSmall) }
                items(upcoming, key = { "up${it.id}" }) { fx ->
                    SectionCard(onClick = { editing = fx }) { LabelValue("${fx.name} · dia ${fx.dueDay}", Money.format(fx.value)) }
                }
            }
        }
    }
    paying?.let { st ->
        MoneyDialog("Pagar ${st.fixed.name}", st.fixed.value, "Confirmar pagamento",
            "Ajuste o valor se mudou neste mês (ex.: conta de luz).",
            onConfirm = { v -> vm.run { payFixed(st.fixed, v, st.dueDate, LocalDate.now()) } },
            onDismiss = { paying = null })
    }
    if (creating || editing != null) {
        FixedEditDialog(vm, f, editing) { creating = false; editing = null }
    }
}

@Composable
private fun FixedEditDialog(vm: AppViewModel, f: Finance, existing: FixedExpense?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var value by remember { mutableStateOf(existing?.let { Money.toInput(it.value) } ?: "") }
    var day by remember { mutableStateOf(existing?.dueDay?.toString() ?: "") }
    var categoryId by remember { mutableStateOf(existing?.categoryId) }
    val v = Money.parse(value)
    val d = day.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nova despesa fixa" else "Editar despesa fixa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(name, { name = it }, "Nome (ex.: Aluguel)")
                MoneyField(value, { value = it }, "Valor")
                DayField(day, { day = it }, "Dia do vencimento")
                Text("Categoria", style = MaterialTheme.typography.labelLarge)
                CategoryPicker(f.data.categories, categoryId) { categoryId = it }
                if (existing != null) {
                    TextButton(onClick = { vm.run { deleteFixed(existing) }; onDismiss() }) {
                        Text("Encerrar esta despesa", color = Palette.crit)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && v != null && v > 0 && d != null && d in 1..31, onClick = {
                val fx = (existing ?: FixedExpense(name = "", value = 0, dueDay = 1, startDay = f.cycle.startDay)).copy(
                    name = name.trim(), value = v!!, dueDay = d!!, categoryId = categoryId,
                )
                vm.run { saveFixed(fx) }
                onDismiss()
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ======================================================================= M4 categorias

/** US-12/13: categorias padrão e personalização. */
@Composable
fun CategoriesScreen(vm: AppViewModel, f: Finance, nav: NavHostController) {
    var editing by remember { mutableStateOf<Category?>(null) }
    var creating by remember { mutableStateOf(false) }
    ScreenScaffold(
        title = "Categorias",
        onBack = { nav.popBackStack() },
        fab = { FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, contentDescription = "Nova categoria") } },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 88.dp)) {
            items(f.data.categories, key = { it.id }) { c ->
                ListItem(
                    leadingContent = { Text(c.emoji, style = MaterialTheme.typography.titleLarge) },
                    headlineContent = {
                        Text(if (c.archived) "${c.name} (arquivada)" else c.name,
                            color = if (c.archived) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
                    },
                    trailingContent = { Dot(Color(c.color), 14) },
                    modifier = Modifier.clickable { editing = c },
                )
                HorizontalDivider()
            }
        }
    }
    if (creating || editing != null) {
        CategoryEditDialog(vm, editing, f.data.categories.size) { creating = false; editing = null }
    }
}

@Composable
private fun CategoryEditDialog(vm: AppViewModel, existing: Category?, count: Int, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var emoji by remember { mutableStateOf(existing?.emoji ?: "🏷️") }
    var color by remember { mutableStateOf(existing?.color ?: Palette.categoryColors.first()) }
    var archived by remember { mutableStateOf(existing?.archived ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nova categoria" else "Editar categoria") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextInput(emoji, { emoji = it.take(4) }, "Ícone", Modifier.width(88.dp))
                    TextInput(name, { name = it }, "Nome", Modifier.weight(1f))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Palette.categoryColors.forEach { c ->
                        FilterChip(selected = color == c, onClick = { color = c }, label = { Dot(Color(c), 16) })
                    }
                }
                if (existing != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Arquivar", Modifier.weight(1f))
                        Switch(checked = archived, onCheckedChange = { archived = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val c = (existing ?: Category(name = "", emoji = "", color = 0, sort = count)).copy(
                    name = name.trim(), emoji = emoji.ifBlank { "🏷️" }, color = color, archived = archived,
                )
                vm.run { saveCategory(c) }
                onDismiss()
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ======================================================================= M7 conferir saldo

/** US-23: informar o saldo real do banco. */
@Composable
fun CheckBalanceScreen(vm: AppViewModel, f: Finance, nav: NavHostController) {
    var real by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val r = Money.parse(real)
    val diff = r?.let { it - f.balance }
    ScreenScaffold(title = "Conferir saldo", onBack = { nav.popBackStack() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                LabelValue("Saldo no Rubills", Money.format(f.balance), bold = true)
                Text("Não inclui o que está guardado nas metas (${Money.format(f.totalSaved)}).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MoneyField(real, { real = it }, "Saldo que aparece no banco")
            TextInput(note, { note = it }, "Resumo do dia (opcional)")
            if (diff != null) {
                Text(
                    when {
                        diff < 0 -> "Diferença de ${Money.format(-diff)}. Vira um gasto \"Não identificado\" que você pode classificar depois."
                        diff > 0 -> "Diferença de ${Money.format(diff)} a mais. Vira uma entrada de ajuste."
                        else -> "Tudo certo: o saldo bate."
                    },
                    color = if (diff < 0) Palette.crit else Palette.ok,
                )
            }
            Button(
                enabled = r != null && diff != 0L,
                onClick = { vm.run(then = { nav.popBackStack() }) { checkBalance(r!!, f.balance, LocalDate.now(), note.trim()) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Atualizar saldo") }
        }
    }
}

// ======================================================================= configurações

@Composable
fun SettingsScreen(vm: AppViewModel, f: Finance, nav: NavHostController) {
    val s = f.data.settings
    var income by remember { mutableStateOf(Money.toInput(s.monthlyIncome)) }
    var payday by remember { mutableStateOf(s.payday.toString()) }
    val i = Money.parse(income)
    val p = payday.toIntOrNull()
    ScreenScaffold(title = "Renda e dia do salário", onBack = { nav.popBackStack() }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MoneyField(income, { income = it }, "Renda mensal")
            DayField(payday, { payday = it }, "Dia em que o salário cai")
            Text("O mês do Rubills começa no dia do salário.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                enabled = i != null && i > 0 && p != null && p in 1..31,
                onClick = { vm.run(then = { nav.popBackStack() }) { saveSettings(s.copy(monthlyIncome = i!!, payday = p!!)) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Salvar") }
        }
    }
}

// ======================================================================= M9 backup

/** US-33: exportar e restaurar os dados. */
@Composable
fun BackupScreen(vm: AppViewModel, nav: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<BackupData?>(null) }
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = Backup.toJson(vm.repo.exportAll())
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
                toast("Backup salvo.")
            } catch (e: Exception) { toast("Erro ao salvar: ${e.message}") }
        }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = "﻿" + Backup.toCsv(vm.repo.exportAll())
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
                toast("Extrato exportado.")
            } catch (e: Exception) { toast("Erro ao exportar: ${e.message}") }
        }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                } ?: error("Arquivo vazio")
                pending = Backup.fromJson(text)
            } catch (e: Exception) { toast("Não foi possível ler: ${e.message}") }
        }
    }

    ScreenScaffold(title = "Backup e exportação", onBack = { nav.popBackStack() }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Seus dados ficam só neste celular. Faça um backup de vez em quando e guarde no Drive ou no computador.")
            Button(onClick = { exportJson.launch("rubills-backup-${LocalDate.now()}.json") }, modifier = Modifier.fillMaxWidth()) {
                Text("Salvar backup (.json)")
            }
            OutlinedButton(onClick = { importJson.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                modifier = Modifier.fillMaxWidth()) { Text("Restaurar backup") }
            OutlinedButton(onClick = { exportCsv.launch("rubills-extrato-${LocalDate.now()}.csv") }, modifier = Modifier.fillMaxWidth()) {
                Text("Exportar extrato (.csv)")
            }
        }
    }
    pending?.let { b ->
        ConfirmDialog(
            title = "Restaurar backup?",
            text = "Isso substitui todos os dados atuais por ${b.transactions.size} lançamentos, ${b.goals.size} metas e ${b.cards.size} cartões do arquivo.",
            confirmLabel = "Restaurar",
            onConfirm = { vm.run(then = { toast("Backup restaurado.") }) { importAll(b) } },
            onDismiss = { pending = null },
        )
    }
}

// ======================================================================= M1 primeiro uso

/** US-01: configuração inicial. */
@Composable
fun OnboardingScreen(vm: AppViewModel) {
    var income by remember { mutableStateOf("") }
    var balance by remember { mutableStateOf("") }
    var payday by remember { mutableStateOf("5") }
    val i = Money.parse(income)
    val b = if (balance.isBlank()) 0L else Money.parse(balance)
    val p = payday.toIntOrNull()
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Rubills", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Suas finanças, do seu jeito. Vamos começar com três números.", style = MaterialTheme.typography.titleMedium)
        MoneyField(income, { income = it }, "Quanto você ganha por mês")
        MoneyField(balance, { balance = it }, "Quanto tem hoje na conta")
        DayField(payday, { payday = it }, "Dia em que o salário cai")
        Text("Dá para mudar tudo depois em Mais → Renda e dia do salário.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(
            enabled = i != null && i > 0 && b != null && p != null && p in 1..31,
            onClick = { vm.run { completeOnboarding(i!!, b!!, p!!, LocalDate.now()) } },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Começar") }
    }
}
