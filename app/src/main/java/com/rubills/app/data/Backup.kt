package com.rubills.app.data

import com.rubills.app.domain.Dates
import org.json.JSONArray
import org.json.JSONObject

/** Converte todos os dados para JSON e de volta (backup e restauração). */
object Backup {
    private const val VERSION = 1

    private fun JSONObject.optLongOrNull(k: String): Long? = if (isNull(k) || !has(k)) null else getLong(k)
    private fun JSONObject.optIntOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else getInt(k)
    private fun JSONObject.putN(k: String, v: Any?): JSONObject = put(k, v ?: JSONObject.NULL)

    private fun <T> list(arr: JSONArray?, f: (JSONObject) -> T): List<T> =
        if (arr == null) emptyList() else (0 until arr.length()).map { f(arr.getJSONObject(it)) }

    private fun <T> arr(items: List<T>, f: (T) -> JSONObject): JSONArray = JSONArray().also { a -> items.forEach { a.put(f(it)) } }

    fun toJson(b: BackupData): String {
        val root = JSONObject()
        root.put("app", "Rubills")
        root.put("version", VERSION)
        b.settings?.let { s ->
            root.put("settings", JSONObject().put("onboarded", s.onboarded).put("monthlyIncome", s.monthlyIncome)
                .put("payday", s.payday).put("rule", s.rule))
        }
        root.put("categories", arr(b.categories) { c ->
            JSONObject().put("id", c.id).put("name", c.name).put("emoji", c.emoji).put("color", c.color)
                .put("archived", c.archived).put("sort", c.sort)
        })
        root.put("transactions", arr(b.transactions) { t ->
            JSONObject().put("id", t.id).put("kind", t.kind).put("value", t.value).put("epochDay", t.epochDay)
                .put("competenceDay", t.competenceDay).putN("categoryId", t.categoryId).put("description", t.description)
                .putN("cardId", t.cardId).putN("invoiceId", t.invoiceId).putN("groupId", t.groupId)
                .put("installment", t.installment).put("installments", t.installments).putN("fixedId", t.fixedId)
                .putN("goalId", t.goalId).put("tag", t.tag)
        })
        root.put("fixed", arr(b.fixed) { f ->
            JSONObject().put("id", f.id).put("name", f.name).put("value", f.value).putN("categoryId", f.categoryId)
                .put("dueDay", f.dueDay).put("active", f.active).putN("remaining", f.remaining).put("startDay", f.startDay)
        })
        root.put("goals", arr(b.goals) { g ->
            JSONObject().put("id", g.id).put("name", g.name).put("emoji", g.emoji).put("target", g.target)
                .putN("deadlineDay", g.deadlineDay).put("priority", g.priority).put("createdDay", g.createdDay)
                .put("archived", g.archived)
        })
        root.put("cards", arr(b.cards) { c ->
            JSONObject().put("id", c.id).put("name", c.name).put("bestDay", c.bestDay).put("dueDay", c.dueDay)
                .putN("creditLimit", c.creditLimit).put("color", c.color).put("archived", c.archived)
        })
        root.put("invoices", arr(b.invoices) { i ->
            JSONObject().put("id", i.id).put("cardId", i.cardId).put("closingEpoch", i.closingEpoch).put("dueEpoch", i.dueEpoch)
                .put("status", i.status).putN("confirmedTotal", i.confirmedTotal).putN("paid", i.paid)
        })
        root.put("plans", arr(b.plans) { p ->
            JSONObject().put("cycleStart", p.cycleStart).put("income", p.income).put("rule", p.rule)
                .put("status", p.status).put("savingsTarget", p.savingsTarget)
        })
        return root.toString(2)
    }

    /** Lança exceção se o arquivo não for um backup do Rubills. */
    fun fromJson(text: String): BackupData {
        val root = JSONObject(text)
        require(root.optString("app") == "Rubills") { "Este arquivo não é um backup do Rubills." }
        val settings = root.optJSONObject("settings")?.let { s ->
            Settings(onboarded = s.optBoolean("onboarded", true), monthlyIncome = s.getLong("monthlyIncome"),
                payday = s.getInt("payday"), rule = s.getString("rule"))
        }
        return BackupData(
            settings = settings,
            categories = list(root.optJSONArray("categories")) { c ->
                Category(c.getLong("id"), c.getString("name"), c.getString("emoji"), c.getLong("color"),
                    c.optBoolean("archived"), c.optInt("sort"))
            },
            transactions = list(root.optJSONArray("transactions")) { t ->
                Tx(t.getLong("id"), t.getString("kind"), t.getLong("value"), t.getLong("epochDay"), t.getLong("competenceDay"),
                    t.optLongOrNull("categoryId"), t.optString("description"), t.optLongOrNull("cardId"),
                    t.optLongOrNull("invoiceId"), t.optLongOrNull("groupId"), t.optInt("installment"),
                    t.optInt("installments"), t.optLongOrNull("fixedId"), t.optLongOrNull("goalId"), t.optString("tag"))
            },
            fixed = list(root.optJSONArray("fixed")) { f ->
                FixedExpense(f.getLong("id"), f.getString("name"), f.getLong("value"), f.optLongOrNull("categoryId"),
                    f.getInt("dueDay"), f.optBoolean("active", true), f.optIntOrNull("remaining"), f.getLong("startDay"))
            },
            goals = list(root.optJSONArray("goals")) { g ->
                Goal(g.getLong("id"), g.getString("name"), g.optString("emoji", "🎯"), g.getLong("target"),
                    g.optLongOrNull("deadlineDay"), g.optInt("priority", 2), g.getLong("createdDay"), g.optBoolean("archived"))
            },
            cards = list(root.optJSONArray("cards")) { c ->
                Card(c.getLong("id"), c.getString("name"), c.getInt("bestDay"), c.getInt("dueDay"),
                    c.optLongOrNull("creditLimit"), c.optLong("color", 0xFF6750A4), c.optBoolean("archived"))
            },
            invoices = list(root.optJSONArray("invoices")) { i ->
                Invoice(i.getLong("id"), i.getLong("cardId"), i.getLong("closingEpoch"), i.getLong("dueEpoch"),
                    i.getString("status"), i.optLongOrNull("confirmedTotal"), i.optLongOrNull("paid"))
            },
            plans = list(root.optJSONArray("plans")) { p ->
                MonthPlan(p.getLong("cycleStart"), p.getLong("income"), p.getString("rule"), p.getString("status"),
                    p.optLong("savingsTarget"))
            },
        )
    }

    /** Extrato em CSV (abre no Excel/Planilhas). */
    fun toCsv(b: BackupData): String {
        val cats = b.categories.associateBy { it.id }
        val cards = b.cards.associateBy { it.id }
        val goals = b.goals.associateBy { it.id }
        fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("Data;Tipo;Valor;Categoria;Descrição;Cartão;Parcela;Meta\n")
        b.transactions.sortedBy { it.epochDay }.forEach { t ->
            val tipo = when (t.kind) {
                Kind.OPENING -> "Saldo inicial"; Kind.INCOME -> "Entrada"; Kind.EXPENSE -> "Gasto"
                Kind.GOAL_DEPOSIT -> "Guardado na meta"; Kind.GOAL_WITHDRAW -> "Retirado da meta"
                Kind.CARD_PAYMENT -> "Pagamento de fatura"; else -> t.kind
            }
            val valor = "%d,%02d".format(t.value / 100, kotlin.math.abs(t.value % 100))
            sb.append(listOf(
                Dates.full(t.epochDay), tipo, valor, esc(cats[t.categoryId]?.name ?: ""), esc(t.description),
                esc(cards[t.cardId]?.name ?: ""), if (t.installments > 0) "${t.installment}/${t.installments}" else "",
                esc(goals[t.goalId]?.name ?: ""),
            ).joinToString(";")).append('\n')
        }
        return sb.toString()
    }
}
