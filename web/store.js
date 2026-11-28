// Dados do Rubills, guardados só neste navegador (localStorage).
// Operações equivalentes ao Repository.kt do app Android.
import { Kind, Tag, InvoiceStatus, PlanStatus, cycleOf, nextCycle, slots, split, ymd, fmtDate, paydaySpec } from './finance.js';

const KEY = 'rubills.v1';

export const emptyData = () => ({
  settings: { onboarded: false, monthlyIncome: 0, payday: 5, paydayBusiness: true, rule: 'Gastos:70;Poupanças:30*' },
  categories: [], transactions: [], fixed: [], goals: [], cards: [], invoices: [], plans: [],
  nextId: 1, pinHash: null,
});

const tx = (o) => ({
  id: 0, kind: Kind.EXPENSE, value: 0, epochDay: 0, competenceDay: 0, categoryId: null, description: '',
  cardId: null, invoiceId: null, groupId: null, installment: 0, installments: 0, fixedId: null, goalId: null, tag: Tag.NONE, ...o,
});

const DEFAULT_CATEGORIES = [
  ['Alimentação', '🍔', 0xFFE57373], ['Mercado', '🛒', 0xFF81C784], ['Moradia', '🏠', 0xFF64B5F6],
  ['Transporte', '🚌', 0xFFFFB74D], ['Saúde', '💊', 0xFFBA68C8], ['Roupas', '👕', 0xFF4DB6AC],
  ['Lazer', '🎉', 0xFFF06292], ['Viagem', '✈️', 0xFF4FC3F7], ['Assinaturas', '📺', 0xFF9575CD],
  ['Educação', '📚', 0xFFAED581], ['Outros', '📦', 0xFF90A4AE],
];

export class Store {
  constructor() {
    this.listeners = [];
    try { const raw = localStorage.getItem(KEY); this.data = raw ? { ...emptyData(), ...JSON.parse(raw) } : emptyData(); }
    catch { this.data = emptyData(); }
    try { navigator.storage?.persist?.(); } catch { /* opcional */ }
    // versão anterior não tinha "dia útil": passa a usar dia útil e realinha os meses já abertos
    if (this.data.settings.paydayBusiness === undefined) {
      const old = { day: this.data.settings.payday, business: false };
      this.data.settings.paydayBusiness = true;
      this.realign(old);
      localStorage.setItem(KEY, JSON.stringify(this.data));
    }
  }
  /** Ao mudar o dia do salário, move os planos e salários já registrados para o novo início do mês. */
  realign(oldSpec) {
    const spec = paydaySpec(this.data.settings);
    const map = (start) => cycleOf(cycleOf(start, oldSpec).start + 10, spec).start;
    const seen = new Set();
    this.data.plans = this.data.plans.map((p) => ({ ...p, cycleStart: map(p.cycleStart) }))
      .filter((p) => (seen.has(p.cycleStart) ? false : seen.add(p.cycleStart)));
    this.data.transactions.forEach((t) => { if (t.tag === Tag.SALARY) t.competenceDay = map(t.competenceDay); });
  }
  onChange(f) { this.listeners.push(f); }
  save() {
    localStorage.setItem(KEY, JSON.stringify(this.data));
    this.listeners.forEach((f) => f());
  }
  id() { return this.data.nextId++; }
  addTx(o) { const t = tx({ ...o, id: this.id() }); this.data.transactions.push(t); return t; }

  // ---------------------------------------------------------------- M1
  completeOnboarding(income, balance, payday, today, business = true) {
    const d = this.data;
    if (!d.categories.length) DEFAULT_CATEGORIES.forEach(([name, emoji, color], i) =>
      d.categories.push({ id: this.id(), name, emoji, color, archived: false, sort: i }));
    d.settings = { ...d.settings, onboarded: true, monthlyIncome: income, payday, paydayBusiness: business };
    if (balance !== 0) this.addTx({ kind: Kind.OPENING, value: balance, epochDay: today, competenceDay: today, description: 'Saldo inicial' });
    this.save();
  }
  saveSettings(s) {
    const old = paydaySpec(this.data.settings);
    this.data.settings = { ...this.data.settings, ...s };
    const now = paydaySpec(this.data.settings);
    if (old.day !== now.day || old.business !== now.business) this.realign(old);
    this.save();
  }

  openMonth(cycle, income, today) {
    this.addTx({ kind: Kind.INCOME, value: income, epochDay: today, competenceDay: cycle.start, description: 'Salário', tag: Tag.SALARY });
    this.upsertPlan({ cycleStart: cycle.start, income, rule: this.data.settings.rule, status: PlanStatus.PENDING, savingsTarget: 0 });
    this.save();
  }
  upsertPlan(p) {
    const i = this.data.plans.findIndex((x) => x.cycleStart === p.cycleStart);
    if (i >= 0) this.data.plans[i] = p; else this.data.plans.push(p);
  }

  // ---------------------------------------------------------------- M2
  /** Data futura vira agendamento: não mexe no saldo até ser confirmado. */
  addEntry(e, today = null) {
    const day = e.date;
    if (today != null && day > today) {
      this.addTx({ kind: e.isIncome ? Kind.INCOME : Kind.EXPENSE, value: e.value, epochDay: day, competenceDay: day,
        categoryId: e.categoryId, description: e.description, cardId: e.cardId ?? null,
        installments: e.installments > 1 ? e.installments : 0, scheduled: true, schedFixed: !!e.fixed });
      return this.save();
    }
    if (e.isIncome) {
      this.addTx({ kind: Kind.INCOME, value: e.value, epochDay: day, competenceDay: day, categoryId: e.categoryId, description: e.description });
      return this.save();
    }
    const payday = paydaySpec(this.data.settings);
    const nextStart = nextCycle(cycleOf(day, payday), payday).start;
    const [, , dom] = ymd(day);
    const card = e.cardId != null ? this.data.cards.find((c) => c.id === e.cardId) : null;
    if (card) {
      const n = Math.max(1, e.installments);
      const sl = slots(day, card.bestDay, card.dueDay, n); const values = split(e.value, n);
      const group = n > 1 ? Date.now() : null;
      sl.forEach((s, k) => {
        const inv = this.invoiceFor(card.id, s.closing, s.due);
        this.addTx({ kind: Kind.EXPENSE, value: values[k], epochDay: day, competenceDay: k === 0 ? day : s.due,
          categoryId: e.categoryId, description: e.description, cardId: card.id, invoiceId: inv.id, groupId: group,
          installment: n > 1 ? k + 1 : 0, installments: n > 1 ? n : 0 });
      });
      return this.save();
    }
    if (e.installments > 1) {
      const values = split(e.value, e.installments);
      this.addTx({ kind: Kind.EXPENSE, value: values[0], epochDay: day, competenceDay: day, categoryId: e.categoryId,
        description: e.description, installment: 1, installments: e.installments });
      this.data.fixed.push({ id: this.id(), name: `${e.description || 'Compra'} (parcelado)`, value: values[1], categoryId: e.categoryId,
        dueDay: dom, active: true, remaining: e.installments - 1, startDay: nextStart });
      return this.save();
    }
    this.addTx({ kind: Kind.EXPENSE, value: e.value, epochDay: day, competenceDay: day, categoryId: e.categoryId, description: e.description });
    if (e.fixed) {
      this.data.fixed.push({ id: this.id(), name: e.description || 'Despesa fixa', value: e.value, categoryId: e.categoryId,
        dueDay: dom, active: true, remaining: null, startDay: nextStart });
    }
    this.save();
  }
  invoiceFor(cardId, closing, due) {
    let inv = this.data.invoices.find((i) => i.cardId === cardId && i.closingEpoch === closing);
    if (!inv) {
      inv = { id: this.id(), cardId, closingEpoch: closing, dueEpoch: due, status: InvoiceStatus.OPEN, confirmedTotal: null, paid: null };
      this.data.invoices.push(inv);
    }
    return inv;
  }
  /** Confirma um agendamento: vira um lançamento normal na data agendada. */
  confirmScheduled(t, value) {
    this.data.transactions = this.data.transactions.filter((x) => x.id !== t.id);
    this.addEntry({ isIncome: t.kind === Kind.INCOME, value, date: t.epochDay, categoryId: t.categoryId, description: t.description,
      cardId: t.cardId, installments: Math.max(1, t.installments), fixed: !!t.schedFixed });
  }
  updateTx(t) { const i = this.data.transactions.findIndex((x) => x.id === t.id); if (i >= 0) this.data.transactions[i] = t; this.save(); }
  deleteTx(t) {
    const d = this.data;
    if (t.groupId != null && t.cardId != null) d.transactions = d.transactions.filter((x) => x.groupId !== t.groupId);
    else d.transactions = d.transactions.filter((x) => x.id !== t.id);
    if (t.fixedId != null) {
      const f = d.fixed.find((x) => x.id === t.fixedId);
      if (f && f.remaining != null) { f.remaining += 1; f.active = true; }
    }
    this.save();
  }

  // ---------------------------------------------------------------- M3
  saveFixed(f) {
    if (f.id) { const i = this.data.fixed.findIndex((x) => x.id === f.id); this.data.fixed[i] = f; }
    else this.data.fixed.push({ ...f, id: this.id() });
    this.save();
  }
  endFixed(f) { const x = this.data.fixed.find((y) => y.id === f.id); if (x) x.active = false; this.save(); }
  payFixed(f, value, dueDate, today) {
    this.addTx({ kind: Kind.EXPENSE, value, epochDay: today, competenceDay: dueDate, categoryId: f.categoryId, description: f.name, fixedId: f.id });
    const x = this.data.fixed.find((y) => y.id === f.id);
    if (x && x.remaining != null) { x.remaining -= 1; x.active = x.remaining > 0; }
    this.save();
  }

  // ---------------------------------------------------------------- M4
  saveCategory(c) {
    if (c.id) { const i = this.data.categories.findIndex((x) => x.id === c.id); this.data.categories[i] = c; }
    else this.data.categories.push({ ...c, id: this.id(), sort: this.data.categories.length });
    this.save();
  }

  // ---------------------------------------------------------------- M5
  saveGoal(g) {
    if (g.id) { const i = this.data.goals.findIndex((x) => x.id === g.id); this.data.goals[i] = g; }
    else this.data.goals.push({ ...g, id: this.id() });
    this.save();
  }
  deleteGoal(id) {
    this.data.transactions = this.data.transactions.filter((t) => t.goalId !== id);
    this.data.goals = this.data.goals.filter((g) => g.id !== id);
    this.save();
  }
  moveGoal(goalId, value, deposit, today, description = '') {
    this.addTx({ kind: deposit ? Kind.GOAL_DEPOSIT : Kind.GOAL_WITHDRAW, value, epochDay: today, competenceDay: today, goalId,
      description: description || (deposit ? 'Depósito avulso' : 'Retirada') });
    this.save();
  }

  // ---------------------------------------------------------------- M6
  setRule(rule, cycle) {
    this.data.settings.rule = rule;
    const p = this.data.plans.find((x) => x.cycleStart === cycle.start);
    if (p && p.status === PlanStatus.PENDING) p.rule = rule;
    this.save();
  }
  acceptPlan(cycle, income, rule, allocations, today) {
    let total = 0;
    const comp = Math.min(Math.max(today, cycle.start), cycle.end);
    Object.entries(allocations).forEach(([goalId, v]) => {
      if (v > 0) { this.addTx({ kind: Kind.GOAL_DEPOSIT, value: v, epochDay: today, competenceDay: comp, goalId: Number(goalId), description: 'Plano do mês', tag: Tag.PLAN }); total += v; }
    });
    this.upsertPlan({ cycleStart: cycle.start, income, rule, status: PlanStatus.ACCEPTED, savingsTarget: total });
    this.save();
  }
  skipPlan(cycle, income, rule) { this.upsertPlan({ cycleStart: cycle.start, income, rule, status: PlanStatus.SKIPPED, savingsTarget: 0 }); this.save(); }

  // ---------------------------------------------------------------- M7
  checkBalance(real, current, today, note) {
    const diff = real - current; if (diff === 0) return;
    if (diff < 0) this.addTx({ kind: Kind.EXPENSE, value: -diff, epochDay: today, competenceDay: today, tag: Tag.UNIDENTIFIED, description: note || 'Não identificado (conferência de saldo)' });
    else this.addTx({ kind: Kind.INCOME, value: diff, epochDay: today, competenceDay: today, tag: Tag.ADJUST, description: note || 'Ajuste de saldo (conferência)' });
    this.save();
  }

  // ---------------------------------------------------------------- M10
  saveCard(c) {
    if (c.id) { const i = this.data.cards.findIndex((x) => x.id === c.id); this.data.cards[i] = c; }
    else this.data.cards.push({ ...c, id: this.id() });
    this.save();
  }
  /** US-39: confirma a fatura; diferença vira "Não identificado"; o que ficar em aberto vai para a próxima fatura. */
  confirmInvoice(invId, estimated, confirmedTotal, paid, today) {
    const inv = this.data.invoices.find((i) => i.id === invId); if (!inv) return;
    const card = this.data.cards.find((c) => c.id === inv.cardId); if (!card) return;
    const diff = confirmedTotal - estimated;
    if (diff !== 0) this.addTx({ kind: Kind.EXPENSE, value: diff, epochDay: inv.closingEpoch, competenceDay: inv.closingEpoch, cardId: card.id, invoiceId: inv.id, tag: Tag.UNIDENTIFIED, description: 'Não identificado na fatura' });
    if (paid > 0) this.addTx({ kind: Kind.CARD_PAYMENT, value: paid, epochDay: today, competenceDay: today, cardId: card.id, invoiceId: inv.id, description: `Pagamento da fatura ${card.name}` });
    const open = confirmedTotal - paid;
    inv.status = open <= 0 ? InvoiceStatus.PAID : paid > 0 ? InvoiceStatus.PARTIAL : InvoiceStatus.UNPAID;
    inv.confirmedTotal = confirmedTotal; inv.paid = paid;
    if (open > 0) {
      const s = slots(inv.closingEpoch + 1, card.bestDay, card.dueDay, 1)[0];
      const next = this.invoiceFor(card.id, s.closing, s.due);
      this.addTx({ kind: Kind.EXPENSE, value: open, epochDay: today, competenceDay: today, cardId: card.id, invoiceId: next.id, tag: Tag.DEBT, description: 'Saldo devedor da fatura anterior' });
    }
    this.save();
  }

  // ---------------------------------------------------------------- M9 backup (mesmo formato do app Android)
  toBackup() {
    const d = this.data;
    return JSON.stringify({ app: 'Rubills', version: 1, settings: d.settings, categories: d.categories, transactions: d.transactions,
      fixed: d.fixed, goals: d.goals, cards: d.cards, invoices: d.invoices, plans: d.plans }, null, 2);
  }
  static parseBackup(text) {
    const r = JSON.parse(text);
    if (r.app !== 'Rubills') throw new Error('Este arquivo não é um backup do Rubills.');
    const arr = (x) => (Array.isArray(x) ? x : []);
    const s = r.settings || {};
    return {
      settings: { onboarded: s.onboarded ?? true, monthlyIncome: s.monthlyIncome ?? 0, payday: s.payday ?? 5, paydayBusiness: s.paydayBusiness ?? true, rule: s.rule || 'Gastos:70;Poupanças:30*' },
      categories: arr(r.categories), transactions: arr(r.transactions).map((t) => tx(t)), fixed: arr(r.fixed),
      goals: arr(r.goals).map((g) => ({ emoji: '🎯', priority: 2, archived: false, deadlineDay: null, ...g })),
      cards: arr(r.cards).map((c) => ({ creditLimit: null, color: 0xFF6750A4, archived: false, ...c })),
      invoices: arr(r.invoices), plans: arr(r.plans),
    };
  }
  restore(b) {
    const all = [...b.categories, ...b.transactions, ...b.fixed, ...b.goals, ...b.cards, ...b.invoices];
    const maxId = all.reduce((m, x) => Math.max(m, Number(x.id) || 0), 0);
    this.data = { ...emptyData(), ...b, nextId: maxId + 1, pinHash: this.data.pinHash };
    this.save();
  }
  toCsv() {
    const d = this.data;
    const cat = (id) => d.categories.find((c) => c.id === id)?.name || '';
    const card = (id) => d.cards.find((c) => c.id === id)?.name || '';
    const goal = (id) => d.goals.find((g) => g.id === id)?.name || '';
    const esc = (s) => `"${String(s).replace(/"/g, '""')}"`;
    const tipos = { OPENING: 'Saldo inicial', INCOME: 'Entrada', EXPENSE: 'Gasto', GOAL_DEPOSIT: 'Guardado na meta', GOAL_WITHDRAW: 'Retirado da meta', CARD_PAYMENT: 'Pagamento de fatura' };
    const rows = [...d.transactions].sort((a, b) => a.epochDay - b.epochDay).map((t) => [
      fmtDate(t.epochDay), tipos[t.kind] || t.kind, (t.value / 100).toFixed(2).replace('.', ','), esc(cat(t.categoryId)), esc(t.description),
      esc(card(t.cardId)), t.installments > 0 ? `${t.installment}/${t.installments}` : '', esc(goal(t.goalId)),
    ].join(';'));
    return '﻿Data;Tipo;Valor;Categoria;Descrição;Cartão;Parcela;Meta\n' + rows.join('\n') + '\n';
  }
  wipe() { const pin = this.data.pinHash; this.data = emptyData(); this.data.pinHash = pin; this.save(); }
}
