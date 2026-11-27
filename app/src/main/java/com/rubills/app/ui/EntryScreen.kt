package com.rubills.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.rubills.app.data.EntryInput
import com.rubills.app.domain.CardMath
import com.rubills.app.domain.Dates
import com.rubills.app.domain.Finance
import com.rubills.app.domain.Money
import java.time.LocalDate

/** US-04/05: lançar só o valor, com detalhes opcionais. */
@Composable
fun EntryScreen(vm: AppViewModel, f: Finance, nav: NavHostController) {
    var digits by remember { mutableStateOf("") }
    var income by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var cardId by remember { mutableStateOf<Long?>(null) }
    var installments by remember { mutableIntStateOf(1) }
    var fixed by remember { mutableStateOf(false) }
    val value = digits.toLongOrNull() ?: 0L
    val cards = f.data.cards.filter { !it.archived }

    ScreenScaffold(title = if (income) "Nova entrada" else "Novo gasto", onBack = { nav.popBackStack() }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !income, onClick = { income = false }, label = { Text("Gasto") })
                FilterChip(selected = income, onClick = { income = true; cardId = null; installments = 1; fixed = false }, label = { Text("Entrada") })
            }
            Text(
                Money.format(value),
                fontSize = 44.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                color = if (income) Palette.income else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            )

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = { details = !details }) { Text(if (details) "Esconder detalhes" else "Mais detalhes (opcional)") }
                if (details) {
                    TextInput(description, { description = it }, "Descrição")
                    DateField("Data", date, { date = it })
                    Text("Categoria", style = MaterialTheme.typography.labelLarge)
                    CategoryPicker(f.data.categories, categoryId) { categoryId = it }
                    if (!income) {
                        Text("Pagamento", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { FilterChip(selected = cardId == null, onClick = { cardId = null }, label = { Text("Saldo (débito/Pix)") }) }
                            items(cards, key = { it.id }) { c ->
                                FilterChip(selected = cardId == c.id, onClick = { cardId = c.id; fixed = false }, label = { Text("💳 ${c.name}") })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Parcelas", Modifier.weight(1f))
                            OutlinedButton(onClick = { if (installments > 1) installments-- }) { Text("−") }
                            Text("${installments}×", fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { if (installments < 48) { installments++; fixed = false } }) { Text("+") }
                        }
                        if (installments > 1 && value > 0) {
                            val parts = CardMath.split(value, installments)
                            Text("$installments× de ${Money.format(parts.last())}", style = MaterialTheme.typography.bodySmall)
                        }
                        val card = cards.firstOrNull { it.id == cardId }
                        if (card != null) {
                            val slot = CardMath.slots(date, card.bestDay, card.dueDay, 1).first()
                            Text(
                                "Vai cair na fatura que vence em ${Dates.full(slot.due.toEpochDay())}" +
                                    if (installments > 1) " (1ª parcela)." else ".",
                                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                            )
                        } else if (installments > 1) {
                            Text("A 1ª parcela sai do saldo agora; as demais viram conta fixa nos próximos meses.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (card == null && installments == 1) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = fixed, onCheckedChange = { fixed = it })
                                Text("Despesa fixa (repete todo mês, dia ${date.dayOfMonth})")
                            }
                        }
                    }
                }
            }

            Keypad(
                onDigit = { d -> if (digits.length < 10) digits = (digits + d).trimStart('0') },
                onBackspace = { digits = digits.dropLast(1) },
            )
            Button(
                enabled = value > 0,
                onClick = {
                    val input = EntryInput(
                        isIncome = income, value = value, date = date, categoryId = categoryId,
                        description = description.trim(), cardId = if (income) null else cardId,
                        installments = if (income) 1 else installments, fixed = fixed && !income,
                    )
                    vm.run(then = { nav.popBackStack() }) { addEntry(input) }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(bottom = 4.dp),
            ) { Text("Salvar", fontSize = 18.sp) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Keypad(onDigit: (String) -> Unit, onBackspace: () -> Unit) {
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", "⌫"))
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    FilledTonalButton(
                        onClick = { if (k == "⌫") onBackspace() else onDigit(k) },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Box(contentAlignment = Alignment.Center) { Text(k, fontSize = 22.sp) } }
                }
            }
        }
    }
}
