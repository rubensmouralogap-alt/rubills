// Regras de cálculo do Rubills (mesma lógica do app Android, domain/Finance.kt).
// Datas são "epoch days" (dias desde 01/01/1970, em UTC). Valores em centavos.

export const Kind = {
  OPENING: 'OPENING', INCOME: 'INCOME', EXPENSE: 'EXPENSE',
  GOAL_DEPOSIT: 'GOAL_DEPOSIT', GOAL_WITHDRAW: 'GOAL_WITHDRAW', CARD_PAYMENT: 'CARD_PAYMENT',
};
export const Tag = { NONE: '', SALARY: 'SALARY', ADJUST: 'ADJUST', UNIDENTIFIED: 'UNIDENTIFIED', DEBT: 'DEBT', PLAN: 'PLAN' };
export const InvoiceStatus = { OPEN: 'OPEN', PAID: 'PAID', PARTIAL: 'PARTIAL', UNPAID: 'UNPAID' };
export const PlanStatus = { PENDING: 'PENDING', ACCEPTED: 'ACCEPTED', SKIPPED: 'SKIPPED' };

// ------------------------------------------------------------------ datas
const DAY_MS = 86400000;
export const ed = (y, m, d) => Math.floor(Date.UTC(y, m - 1, d) / DAY_MS);
export const ymd = (e) => { const t = new Date(e * DAY_MS); return [t.getUTCFullYear(), t.getUTCMonth() + 1, t.getUTCDate()]; };
export const dim = (y, m) => new Date(Date.UTC(y, m, 0)).getUTCDate();
export const addMonths = (y, m, k) => { const t = (y * 12 + (m - 1)) + k; return [Math.floor(t / 12), (t % 12 + 12) % 12 + 1]; };
export const dayIn = (y, m, day) => ed(y, m, Math.min(Math.max(day, 1), dim(y, m)));
export const todayEd = () => { const n = new Date(); return ed(n.getFullYear(), n.getMonth() + 1, n.getDate()); };
export const plusMonthsEd = (e, k) => { const [y, m, d] = ymd(e); const [y2, m2] = addMonths(y, m, k); return dayIn(y2, m2, d); };
const ymKey = (e) => { const [y, m] = ymd(e); return y * 12 + (m - 1); };

const pad = (n) => String(n).padStart(2, '0');
export const fmtDate = (e) => { const [y, m, d] = ymd(e); return `${pad(d)}/${pad(m)}/${y}`; };
export const fmtShort = (e) => { const [, m, d] = ymd(e); return `${pad(d)}/${pad(m)}`; };
const MONTHS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];
export const fmtMonthYear = (e) => { const [y, m] = ymd(e); return `${MONTHS[m - 1]}/${y}`; };
export const isoToEd = (s) => { const [y, m, d] = s.split('-').map(Number); return ed(y, m, d); };
export const edToIso = (e) => { const [y, m, d] = ymd(e); return `${y}-${pad(m)}-${pad(d)}`; };

// ------------------------------------------------------------------ dinheiro
export function fmtMoney(cents) {
  const neg = cents < 0; const a = Math.abs(Math.round(cents));
  const reais = Math.floor(a / 100).toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  const s = `R$ ${reais},${pad(a % 100)}`;
  return neg ? `-${s}` : s;
}
/** "1.234,56", "1234,56", "1234.56", "R$ 30" → centavos; null se inválido. */
export function parseMoney(input) {
  let s = String(input ?? '').trim().replace(/R\$/g, '').replace(/\s/g, '');
  if (!s) return null;
  const neg = s.startsWith('-'); if (neg) s = s.slice(1);
  const dots = (s.match(/\./g) || []).length;
  if (s.includes(',')) s = s.replace(/\./g, '').replace(',', '.');
  else if (dots > 1) s = s.replace(/\./g, '');
  else if (dots === 1 && s.length - s.lastIndexOf('.') - 1 === 3) s = s.replace('.', '');
  if (!/^\d+(\.\d+)?$/.test(s)) return null;
  const v = Math.round(parseFloat(s) * 100);
  return neg ? -v : v;
}
export const toInput = (cents) => fmtMoney(cents).replace('R$ ', '');
/** Máscara de digitação: só números, os dois últimos são centavos (3277 → 32,77). */
export function maskMoney(text) {
  const neg = String(text).trim().startsWith('-');
  const digits = String(text).replace(/\D/g, '').replace(/^0+/, '').slice(0, 12);
  if (!digits) return neg ? '-' : '';
  return (neg ? '-' : '') + toInput(Number(digits));
}
export const fmtPct = (x) => `${Math.round(x * 100)}%`;
export const ceilDiv = (a, b) => (b <= 0 || a <= 0) ? 0 : Math.ceil(a / b);

// ------------------------------------------------------------------ regras de divisão
export const Rules = {
  presets: ['Gastos:70;Poupanças:30*', 'Necessidades:50;Desejos:30;Poupanças:20*', 'Gastos:80;Poupanças:20*'],
  parse(rule) {
    return rule.split(';').map((p) => p.trim()).filter(Boolean).map((p) => {
      const savings = p.endsWith('*'); const c = savings ? p.slice(0, -1) : p; const i = c.lastIndexOf(':');
      if (i <= 0) return null; const pct = parseInt(c.slice(i + 1), 10); if (Number.isNaN(pct)) return null;
      return { name: c.slice(0, i).trim(), percent: pct, savings };
    }).filter(Boolean);
  },
  serialize: (bands) => bands.map((b) => `${b.name.replace(/[;:]/g, ' ')}:${b.percent}${b.savings ? '*' : ''}`).join(';'),
  savingsPercent: (rule) => Rules.parse(rule).filter((b) => b.savings).reduce((a, b) => a + b.percent, 0),
  label: (rule) => Rules.parse(rule).map((b) => b.percent).join('/'),
  validate(bands) {
    const sum = bands.reduce((a, b) => a + b.percent, 0);
    if (bands.length < 2 || bands.length > 4) return 'Use de 2 a 4 faixas.';
    if (bands.some((b) => !(b.percent > 0))) return 'Cada faixa precisa ter mais de 0%.';
    if (bands.some((b) => !b.name.trim())) return 'Dê um nome a cada faixa.';
    if (bands.filter((b) => b.savings).length !== 1) return 'Marque exatamente uma faixa como poupança.';
    if (sum !== 100) return `As faixas somam ${sum}%. Precisam somar 100%.`;
    return null;
  },
};

// ------------------------------------------------------------------ dias úteis (feriados nacionais)
/** Domingo de Páscoa (algoritmo de Meeus/Jones/Butcher). */
export function easter(y) {
  const a = y % 19, b = Math.floor(y / 100), c = y % 100, d = Math.floor(b / 4), e = b % 4;
  const f = Math.floor((b + 8) / 25), g = Math.floor((b - f + 1) / 3), h = (19 * a + b - d - g + 15) % 30;
  const i = Math.floor(c / 4), k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451);
  const month = Math.floor((h + l - 7 * m + 114) / 31), day = ((h + l - 7 * m + 114) % 31) + 1;
  return ed(y, month, day);
}
const holidayCache = {};
/** Feriados nacionais e dias sem expediente bancário (Carnaval, Sexta-feira Santa, Corpus Christi). */
export function holidays(y) {
  if (holidayCache[y]) return holidayCache[y];
  const p = easter(y);
  const set = new Set([
    ed(y, 1, 1), ed(y, 4, 21), ed(y, 5, 1), ed(y, 9, 7), ed(y, 10, 12), ed(y, 11, 2), ed(y, 11, 15), ed(y, 11, 20), ed(y, 12, 25),
    p - 48, p - 47, p - 2, p + 60,
  ]);
  holidayCache[y] = set;
  return set;
}
/** Seg. a sex., fora feriados. 01/01/1970 foi quinta-feira. */
export const isBusinessDay = (e) => { const wd = ((e % 7) + 7 + 4) % 7; return wd >= 1 && wd <= 5 && !holidays(ymd(e)[0]).has(e); };
/** N-ésimo dia útil do mês (se não existir, o último dia útil). */
export function nthBusinessDay(y, m, n) {
  let count = 0; let last = null;
  for (let d = 1; d <= dim(y, m); d++) {
    const e = ed(y, m, d);
    if (isBusinessDay(e)) { count++; last = e; if (count === Math.max(1, n)) return e; }
  }
  return last ?? ed(y, m, dim(y, m));
}

// ------------------------------------------------------------------ ciclo do mês
/** payday: número (dia fixo do mês) ou { day, business } (N-ésimo dia útil). */
export const paydaySpec = (settings) => ({ day: settings.payday, business: settings.paydayBusiness !== false });
export const paydayIn = (y, m, payday) => (typeof payday === 'object' && payday.business
  ? nthBusinessDay(y, m, payday.day) : dayIn(y, m, typeof payday === 'object' ? payday.day : payday));
export const paydayLabel = (payday) => (payday.business ? `${payday.day}º dia útil` : `dia ${payday.day}`);

/** O mês começa no dia do salário. */
export function cycleOf(e, payday) {
  const [y, m] = ymd(e);
  const thisMonth = paydayIn(y, m, payday);
  let start;
  if (e >= thisMonth) start = thisMonth; else { const [py, pm] = addMonths(y, m, -1); start = paydayIn(py, pm, payday); }
  const [sy, sm] = ymd(start); const [ny, nm] = addMonths(sy, sm, 1);
  return { start, end: paydayIn(ny, nm, payday) - 1 };
}
export const prevCycle = (c, payday) => cycleOf(c.start - 1, payday);
export const nextCycle = (c, payday) => cycleOf(c.end + 1, payday);
export const inCycle = (c, e) => e >= c.start && e <= c.end;
export const cycleDays = (c) => c.end - c.start + 1;
export function dateInCycle(c, day) {
  const [y, m] = ymd(c.start); let d = dayIn(y, m, day);
  if (d < c.start) { const [y2, m2] = addMonths(y, m, 1); d = dayIn(y2, m2, day); }
  return d > c.end ? c.end : d;
}

// ------------------------------------------------------------------ cartão
/** Fechamento = melhor dia de compra − 1. */
export const closingFor = (y, m, bestDay) => dayIn(y, m, bestDay) - 1;
export function dueAfter(closing, dueDay) {
  const [y, m] = ymd(closing); const d = dayIn(y, m, dueDay);
  if (d > closing) return d; const [y2, m2] = addMonths(y, m, 1); return dayIn(y2, m2, dueDay);
}
/** Faturas em que cada parcela cai. A compra entra no próximo fechamento a partir da data dela. */
export function slots(purchase, bestDay, dueDay, n) {
  let [y, m] = ymd(purchase); [y, m] = addMonths(y, m, -1);
  while (closingFor(y, m, bestDay) < purchase) [y, m] = addMonths(y, m, 1);
  const out = [];
  for (let k = 0; k < Math.max(1, n); k++) {
    const [yk, mk] = addMonths(y, m, k); const c = closingFor(yk, mk, bestDay);
    out.push({ closing: c, due: dueAfter(c, dueDay) });
  }
  return out;
}
/** Divide o total em parcelas; os centavos que sobram vão na primeira. */
export function split(total, n) {
  const c = Math.max(1, n); const base = Math.trunc(total / c); const rest = total - base * c;
  return Array.from({ length: c }, (_, i) => (i === 0 ? base + rest : base));
}

// ------------------------------------------------------------------ sugestão do plano
export const monthsUntil = (from, deadline) => Math.max(1, ymKey(deadline) - ymKey(from));
const PRIORITY = { 1: 'baixa', 2: 'média', 3: 'alta' };

export function suggest(goals, saved, amount, cycleStart) {
  const active = goals.filter((g) => !g.archived && g.target - saved(g.id) > 0);
  if (!active.length) return [];
  if (amount <= 0) return active.map((g) => ({ goal: g, amount: 0, why: 'Não há valor para poupanças neste mês.' }));
  const missing = Object.fromEntries(active.map((g) => [g.id, g.target - saved(g.id)]));
  const withDl = active.filter((g) => g.deadlineDay != null);
  const noDl = active.filter((g) => g.deadlineDay == null);
  const months = Object.fromEntries(withDl.map((g) => [g.id, monthsUntil(cycleStart, g.deadlineDay)]));
  const req = Object.fromEntries(withDl.map((g) => [g.id, ceilDiv(missing[g.id], months[g.id])]));
  const reqSum = withDl.reduce((a, g) => a + req[g.id], 0);
  const res = {}; const why = {};
  const mes = (n) => (n === 1 ? 'mês' : 'meses');

  if (reqSum >= amount) {
    let given = 0;
    withDl.forEach((g) => { const a = Math.floor(amount * req[g.id] / reqSum); res[g.id] = a; given += a; });
    if (withDl.length) res[withDl[0].id] += amount - given;
    withDl.forEach((g) => {
      const a = res[g.id]; const m = months[g.id]; const eta = a > 0 ? ceilDiv(missing[g.id], a) : null;
      const delay = eta != null ? Math.max(0, eta - m) : 0;
      why[g.id] = `Faltam ${fmtMoney(missing[g.id])} em ${m} ${mes(m)}, então seriam ${fmtMoney(req[g.id])} por mês. ` +
        `O valor do mês (${fmtMoney(amount)}) não cobre todas as metas com prazo (${fmtMoney(reqSum)}), então cada uma recebe a sua proporção: ` +
        `${fmtMoney(amount)} × ${fmtMoney(req[g.id])} ÷ ${fmtMoney(reqSum)} = ${fmtMoney(a)}.` +
        (eta != null ? ` Nesse ritmo, chega em ${eta} meses${delay > 0 ? ` (${delay} de atraso).` : '.'}` : '');
    });
    noDl.forEach((g) => { res[g.id] = 0; why[g.id] = 'Meta sem prazo. Este mês todo o valor foi para as metas com prazo.'; });
  } else {
    withDl.forEach((g) => {
      const m = months[g.id]; res[g.id] = req[g.id];
      why[g.id] = `Faltam ${fmtMoney(missing[g.id])} até ${fmtDate(g.deadlineDay)} (${m} ${mes(m)}): ` +
        `${fmtMoney(missing[g.id])} ÷ ${m} = ${fmtMoney(req[g.id])} por mês.`;
    });
    const rest = amount - reqSum; const alloc = {}; let pool = rest; let open = [...noDl]; let guard = 0;
    while (pool > 0 && open.length && guard++ < 10) {
      const w = open.reduce((a, g) => a + g.priority, 0); const roundPool = pool;
      const shares = open.map((g) => Math.floor(roundPool * g.priority / w));
      shares[0] += roundPool - shares.reduce((a, b) => a + b, 0);
      let used = 0;
      open.forEach((g, i) => { const cap = missing[g.id] - (alloc[g.id] || 0); const give = Math.min(shares[i], cap); alloc[g.id] = (alloc[g.id] || 0) + give; used += give; });
      pool -= used; open = open.filter((g) => missing[g.id] - (alloc[g.id] || 0) > 0);
      if (used === 0) break;
    }
    const wAll = noDl.reduce((a, g) => a + g.priority, 0);
    noDl.forEach((g) => {
      const a = alloc[g.id] || 0; res[g.id] = a; const eta = a > 0 ? ceilDiv(missing[g.id], a) : null;
      why[g.id] = `Meta sem prazo, prioridade ${PRIORITY[g.priority] || g.priority} (peso ${g.priority} de ${wAll}). ` +
        `Recebe parte do que sobrou depois das metas com prazo (${fmtMoney(rest)}): ${fmtMoney(a)}.` +
        (eta != null ? ` Faltam ${fmtMoney(missing[g.id])}; nesse ritmo, chega em ${eta} ${mes(eta)}.` : '');
    });
  }
  return active.map((g) => ({ goal: g, amount: res[g.id] || 0, why: why[g.id] || '' }));
}

// ------------------------------------------------------------------ cálculos sobre os dados
const sum = (arr, f) => arr.reduce((a, x) => a + f(x), 0);

export class Finance {
  constructor(data, today) {
    // Agendados (data futura) não contam em nada até serem confirmados.
    this.allTx = data.transactions;
    this.scheduled = data.transactions.filter((t) => t.scheduled);
    this.scheduledDue = this.scheduled.filter((t) => t.epochDay <= today).sort((a, b) => a.epochDay - b.epochDay);
    data = { ...data, transactions: data.transactions.filter((t) => !t.scheduled) };
    this.data = data; this.today = today;
    this.payday = paydaySpec(data.settings);
    this.cycle = cycleOf(today, this.payday);
    this.balance = sum(data.transactions, (t) => {
      switch (t.kind) {
        case Kind.OPENING: case Kind.INCOME: case Kind.GOAL_WITHDRAW: return t.value;
        case Kind.EXPENSE: return t.cardId == null ? -t.value : 0;
        case Kind.GOAL_DEPOSIT: case Kind.CARD_PAYMENT: return -t.value;
        default: return 0;
      }
    });
    this._saved = {};
    data.transactions.forEach((t) => {
      if (t.goalId == null) return;
      const v = t.kind === Kind.GOAL_DEPOSIT ? t.value : t.kind === Kind.GOAL_WITHDRAW ? -t.value : 0;
      this._saved[t.goalId] = (this._saved[t.goalId] || 0) + v;
    });
  }

  goalSaved(id) { return this._saved[id] || 0; }
  get totalSaved() { return sum(this.data.goals, (g) => this.goalSaved(g.id)); }
  savedIn(c, goalId = null) {
    return sum(this.data.transactions.filter((t) => inCycle(c, t.competenceDay) && (goalId == null ? t.goalId != null : t.goalId === goalId)),
      (t) => (t.kind === Kind.GOAL_DEPOSIT ? t.value : t.kind === Kind.GOAL_WITHDRAW ? -t.value : 0));
  }
  category(id) { return this.data.categories.find((c) => c.id === id) || null; }
  get uncategorizedCount() { return this.data.transactions.filter((t) => t.kind === Kind.EXPENSE && t.categoryId == null && t.tag === Tag.NONE).length; }

  // cartões
  card(id) { return this.data.cards.find((c) => c.id === id) || null; }
  invoiceItems(inv) { return this.data.transactions.filter((t) => t.invoiceId === inv.id && t.kind === Kind.EXPENSE); }
  invoiceTotal(inv) { return sum(this.invoiceItems(inv), (t) => t.value); }
  invoicesOf(cardId) { return this.data.invoices.filter((i) => i.cardId === cardId).sort((a, b) => a.dueEpoch - b.dueEpoch); }
  limitUsed(card) { return sum(this.data.invoices.filter((i) => i.cardId === card.id && i.status === InvoiceStatus.OPEN), (i) => this.invoiceTotal(i)); }
  currentInvoice(card) { return this.invoicesOf(card.id).find((i) => i.status === InvoiceStatus.OPEN && i.closingEpoch >= this.today) || null; }
  get invoicesToConfirm() { return this.data.invoices.filter((i) => i.status === InvoiceStatus.OPEN && i.dueEpoch <= this.today).sort((a, b) => a.dueEpoch - b.dueEpoch); }
  get debt() {
    return sum(this.data.invoices.filter((i) => i.status === InvoiceStatus.OPEN),
      (i) => sum(this.invoiceItems(i).filter((t) => t.tag === Tag.DEBT), (t) => t.value));
  }

  // plano
  planFor(c) { return this.data.plans.find((p) => p.cycleStart === c.start) || null; }
  incomeFor(c) { const p = this.planFor(c); return p ? p.income : this.data.settings.monthlyIncome; }
  ruleFor(c) { const p = this.planFor(c); return p ? p.rule : this.data.settings.rule; }

  // fixas
  fixedFor(c) {
    return this.data.fixed.map((f) => {
      const paid = this.data.transactions.find((t) => t.fixedId === f.id && inCycle(c, t.competenceDay)) || null;
      if (f.startDay > c.end && !paid) return null;
      if (!f.active && !paid) return null;
      return { fixed: f, dueDate: dateInCycle(c, f.dueDay), paidTx: paid };
    }).filter(Boolean).sort((a, b) => a.dueDate - b.dueDate);
  }
  fixedCommitment(c) { return sum(this.fixedFor(c), (s) => (s.paidTx ? s.paidTx.value : s.fixed.value)); }
  installmentsCommitment(c) {
    return sum(this.data.transactions.filter((t) => t.kind === Kind.EXPENSE && t.cardId != null && t.installment > 1 && t.tag === Tag.NONE && inCycle(c, t.competenceDay)), (t) => t.value);
  }
  isVariable(t) { return t.kind === Kind.EXPENSE && t.fixedId == null && t.installment <= 1 && (t.tag === Tag.NONE || t.tag === Tag.UNIDENTIFIED); }
  variableSpent(c) { return sum(this.data.transactions.filter((t) => this.isVariable(t) && inCycle(c, t.competenceDay)), (t) => t.value); }
  invoicesDueIn(c) { return this.data.invoices.filter((i) => i.status === InvoiceStatus.OPEN && i.dueEpoch <= c.end); }

  budget(c = this.cycle) {
    const income = this.incomeFor(c); const rule = this.ruleFor(c); const sp = Rules.savingsPercent(rule);
    const savings = Math.floor(income * sp / 100); const band = income - savings;
    const fixed = this.fixedCommitment(c); const inst = this.installmentsCommitment(c);
    return { income, rule, savingsPercent: sp, savingsAmount: savings, spendBand: band, fixed, installments: inst, free: band - fixed - inst };
  }

  categoryBreakdown(c = this.cycle) {
    const prev = prevCycle(c, this.payday);
    const group = (cy) => {
      const m = new Map();
      this.data.transactions.filter((t) => t.kind === Kind.EXPENSE && t.tag !== Tag.DEBT && inCycle(cy, t.competenceDay))
        .forEach((t) => m.set(t.categoryId ?? null, (m.get(t.categoryId ?? null) || 0) + t.value));
      return m;
    };
    const now = group(c); const before = group(prev);
    const keys = [...new Set([...now.keys(), ...before.keys()])];
    return keys.map((k) => ({ categoryId: k, value: now.get(k) || 0, previous: before.get(k) || 0 }))
      .filter((x) => x.value !== 0 || x.previous !== 0).sort((a, b) => b.value - a.value);
  }

  health() {
    const c = this.cycle; const b = this.budget(c); const spent = this.variableSpent(c); const days = cycleDays(c);
    const elapsed = Math.min(Math.max(this.today - c.start + 1, 1), days);
    const left = Math.max(c.end - this.today + 1, 1);
    const remaining = b.free - spent;
    const perDay = remaining > 0 ? Math.floor(remaining / left) : 0;
    const avg = Math.floor(spent / elapsed);
    const expected = b.free * elapsed / days;
    const pace = expected > 0 ? spent / expected : (spent > 0 ? Infinity : null);
    const unpaidFixed = sum(this.fixedFor(c).filter((s) => !s.paidTx), (s) => s.fixed.value);
    const dueInv = sum(this.invoicesDueIn(c), (i) => this.invoiceTotal(i));
    const projected = this.balance - unpaidFixed - dueInv;
    const d = this.debt; const plan = this.planFor(c); const savedNow = this.savedIn(c);
    const fixedShare = b.income > 0 ? b.fixed / b.income : 0;
    const pacePct = pace == null ? '' : (pace === Infinity ? 'muito' : fmtPct(pace - 1));
    let level; let reason;
    if (d > 0) { level = 'CRIT'; reason = `Há ${fmtMoney(d)} de dívida no cartão. Priorize quitar antes de guardar.`; }
    else if (projected < 0) { level = 'CRIT'; reason = `Com as contas do ciclo, o saldo fica em ${fmtMoney(projected)}.`; }
    else if (pace != null && pace > 1.15) { level = 'CRIT'; reason = `Você está gastando ${pacePct} acima do ritmo do mês.`; }
    else if (pace != null && pace > 1.0) { level = 'WARN'; reason = `Gastos ${pacePct} acima do ritmo. Segure até ${fmtMoney(perDay)} por dia.`; }
    else if (fixedShare > 0.5) { level = 'WARN'; reason = `As fixas levam ${fmtPct(fixedShare)} da renda.`; }
    else if (plan && plan.status === PlanStatus.SKIPPED) { level = 'WARN'; reason = 'Você pulou o plano de poupança deste mês.'; }
    else if (plan && plan.status === PlanStatus.ACCEPTED && savedNow < plan.savingsTarget) {
      level = 'WARN'; reason = `Guardou ${fmtMoney(savedNow)} de ${fmtMoney(plan.savingsTarget)} planejados.`;
    } else { level = 'OK'; reason = `Gastos dentro do ritmo. Você pode gastar ${fmtMoney(perDay)} por dia.`; }
    return { level, reason, balance: this.balance, saved: this.totalSaved, spent, free: b.free, remainingFree: remaining,
      perDayAllowed: perDay, avgPerDay: avg, daysLeft: left, daysElapsed: elapsed, pace, projectedEnd: projected, debt: d };
  }

  goalStatus(g) {
    const saved = this.goalSaved(g.id); const missing = Math.max(0, g.target - saved);
    const progress = g.target > 0 ? Math.min(1, Math.max(0, saved / g.target)) : 0;
    const required = g.deadlineDay != null ? ceilDiv(missing, monthsUntil(this.cycle.start, g.deadlineDay)) : null;
    const cycles = [this.cycle]; for (let i = 0; i < 2; i++) cycles.push(prevCycle(cycles[cycles.length - 1], this.payday));
    let relevant = cycles.filter((c) => c.end >= g.createdDay); if (!relevant.length) relevant = [this.cycle];
    const avg = Math.trunc(sum(relevant, (c) => this.savedIn(c, g.id)) / relevant.length);
    const months = missing === 0 ? 0 : (avg > 0 ? ceilDiv(missing, avg) : null);
    const eta = months != null ? plusMonthsEd(this.cycle.start, months) : null;
    const onTrack = g.deadlineDay != null && eta != null ? eta <= g.deadlineDay : null;
    return { goal: g, saved, missing, progress, requiredPerMonth: required, avgPerMonth: avg, monthsToGo: months, eta, onTrack };
  }
  /** Salários que caem no período e ainda não foram registrados (Mais → Salário). */
  expectedSalaries(from, to) {
    const out = [];
    let c = cycleOf(from, this.payday); let guard = 0;
    while (c.start <= to && guard++ < 60) {
      const registered = this.allTx.some((t) => t.tag === Tag.SALARY && !t.scheduled && t.competenceDay === c.start);
      if (c.start >= from && !registered) out.push({ date: c.start, value: this.incomeFor(c) });
      c = nextCycle(c, this.payday);
    }
    return out;
  }
  goalHistory(goalId) { return this.data.transactions.filter((t) => t.goalId === goalId).sort((a, b) => b.epochDay - a.epochDay); }
}

// ------------------------------------------------------------------ extrato por período
/** Do primeiro ao último dia do mês da data. */
export function monthRange(e) { const [y, m] = ymd(e); return { from: ed(y, m, 1), to: ed(y, m, dim(y, m)) }; }
/** Mesmo período deslocado: mês inteiro anda um mês; outros períodos andam o próprio tamanho. */
export function shiftRange(r, dir) {
  const [fy, fm, fd] = ymd(r.from); const full = fd === 1 && ymd(r.to + 1)[2] === 1 && ymd(r.to)[1] === fm && ymd(r.to)[0] === fy;
  if (full) { const [y, m] = addMonths(fy, fm, dir); return monthRange(ed(y, m, 1)); }
  const len = r.to - r.from + 1; return { from: r.from + dir * len, to: r.to + dir * len };
}
/**
 * Receitas e despesas do período (agendados ficam de fora até serem confirmados).
 * Receitas = entradas (sem o saldo inicial). Despesas = gastos no saldo e no cartão, pela data de competência.
 * Guardar em metas é transferência: aparece à parte e não entra no saldo do mês.
 */
export function periodSummary(txs, from, to) {
  const inRange = txs.filter((t) => t.competenceDay >= from && t.competenceDay <= to);
  const real = inRange.filter((t) => !t.scheduled);
  const incomes = real.filter((t) => t.kind === Kind.INCOME);
  const expenses = real.filter((t) => t.kind === Kind.EXPENSE && t.tag !== Tag.DEBT);
  const by = (list) => { const m = new Map(); list.forEach((t) => m.set(t.categoryId ?? null, (m.get(t.categoryId ?? null) || 0) + t.value));
    return [...m.entries()].map(([categoryId, value]) => ({ categoryId, value })).sort((a, b) => b.value - a.value); };
  const income = sum(incomes, (t) => t.value); const expense = sum(expenses, (t) => t.value);
  const saved = sum(real, (t) => (t.kind === Kind.GOAL_DEPOSIT ? t.value : t.kind === Kind.GOAL_WITHDRAW ? -t.value : 0));
  const sched = inRange.filter((t) => t.scheduled);
  return { income, expense, balance: income - expense, saved, incomeByCategory: by(incomes), expenseByCategory: by(expenses),
    scheduledCount: sched.length,
    scheduledIncome: sum(sched.filter((t) => t.kind === Kind.INCOME), (t) => t.value),
    scheduledExpense: sum(sched.filter((t) => t.kind === Kind.EXPENSE), (t) => t.value) };
}

// ------------------------------------------------------------------ previsão dos próximos meses
/**
 * Previsão por mês do calendário, olhando o dinheiro que entra e sai do saldo (fluxo de caixa):
 *  + salário previsto (não registrado) e entradas agendadas
 *  − despesas fixas ainda não pagas (parcelados no saldo respeitam as parcelas restantes)
 *  − faturas de cartão que vencem no mês (compras e parcelas já lançadas)
 *  − gastos agendados no saldo
 *  − gastos do dia a dia estimados (média dos últimos meses), se ligado
 *  − valor para as metas (plano do mês), quando o plano do mês ainda não foi aceito
 * O mês atual conta só o que ainda falta acontecer, a partir do saldo de hoje.
 */
export function forecast(fin, months = 6, { includeVariable = true } = {}) {
  const today = fin.today;
  const settings = fin.data.settings;
  const savingsPct = Rules.savingsPercent(settings.rule) / 100;

  // gastos do dia a dia: média dos últimos 3 meses completos com gasto; sem histórico, projeta o mês atual
  const cur = monthRange(today);
  const variableIn = (from, to) => sum(fin.data.transactions.filter((t) => fin.isVariable(t) && t.competenceDay >= from && t.competenceDay <= to), (t) => t.value);
  const past = []; let r = cur;
  for (let i = 0; i < 3; i++) { r = shiftRange(r, -1); const v = variableIn(r.from, r.to); if (v > 0) past.push(v); }
  let variableMonthly; let variableBasis;
  if (past.length) { variableMonthly = Math.round(sum(past, (x) => x) / past.length); variableBasis = `média de ${past.length} ${past.length === 1 ? 'mês' : 'meses'} anterior${past.length === 1 ? '' : 'es'}`; }
  else {
    const spent = variableIn(cur.from, today); const elapsed = today - cur.from + 1; const days = cur.to - cur.from + 1;
    variableMonthly = Math.round(spent / elapsed * days); variableBasis = 'ritmo deste mês';
  }

  const rows = []; let balance = fin.balance;
  let range = cur;
  // ocorrências futuras de cada fixa (para respeitar parcelas restantes)
  const fixedUsed = new Map();
  for (let i = 0; i < months; i++, range = shiftRange(range, 1)) {
    const isCurrent = i === 0;
    const from = isCurrent ? today : range.from; const to = range.to;
    const items = [];
    // salário
    fin.expectedSalaries(isCurrent ? range.from : from, to).forEach((x) => items.push({ type: 'salary', label: `Salário previsto · ${fmtShort(x.date)}`, value: x.value }));
    // entradas e gastos agendados
    fin.scheduled.filter((t) => t.epochDay >= (isCurrent ? range.from : from) && t.epochDay <= to).forEach((t) => {
      if (t.kind === Kind.INCOME) items.push({ type: 'schedIn', label: `Agendado: ${t.description || 'entrada'} · ${fmtShort(t.epochDay)}`, value: t.value });
      else if (t.cardId == null) items.push({ type: 'schedOut', label: `Agendado: ${t.description || 'gasto'} · ${fmtShort(t.epochDay)}`, value: -t.value });
    });
    // agendados no cartão caem na fatura correspondente
    fin.scheduled.filter((t) => t.kind === Kind.EXPENSE && t.cardId != null).forEach((t) => {
      const card = fin.card(t.cardId); if (!card) return;
      const n = Math.max(1, t.installments); const vals = split(t.value, n);
      slots(t.epochDay, card.bestDay, card.dueDay, n).forEach((s, k) => {
        if (s.due >= from && s.due <= to) items.push({ type: 'card', label: `Agendado no ${card.name}: ${t.description || 'compra'}${n > 1 ? ` (${k + 1}/${n})` : ''}`, value: -vals[k] });
      });
    });
    // fixas
    fin.data.fixed.filter((fx) => fx.active).forEach((fx) => {
      const [y, m] = ymd(range.from); const due = dayIn(y, m, fx.dueDay);
      if (due < fx.startDay) return;
      const paid = fin.data.transactions.some((t) => t.fixedId === fx.id && t.competenceDay >= range.from && t.competenceDay <= range.to);
      if (paid) return;
      const used = fixedUsed.get(fx.id) || 0;
      if (fx.remaining != null && used >= fx.remaining) return;
      fixedUsed.set(fx.id, used + 1);
      items.push({ type: 'fixed', label: `${fx.name} · dia ${fx.dueDay}`, value: -fx.value });
    });
    // faturas que vencem no mês (no mês atual, também as vencidas ainda não confirmadas)
    fin.data.invoices.filter((inv) => inv.status === InvoiceStatus.OPEN && inv.dueEpoch <= to && (isCurrent || inv.dueEpoch >= from)).forEach((inv) => {
      const total = fin.invoiceTotal(inv); const card = fin.card(inv.cardId);
      if (total) items.push({ type: 'card', label: `Fatura ${card?.name || 'cartão'} · vence ${fmtShort(inv.dueEpoch)}`, value: -total });
    });
    // gastos do dia a dia
    if (includeVariable && variableMonthly > 0) {
      const days = range.to - range.from + 1; const left = to - from + 1;
      const v = isCurrent ? Math.round(variableMonthly * left / days) : variableMonthly;
      if (v > 0) items.push({ type: 'variable', label: `Gastos do dia a dia (estimativa: ${variableBasis})`, value: -v });
    }
    // metas: plano do mês ainda não aceito
    const salaryIn = items.filter((x) => x.type === 'salary').reduce((a, x) => a + x.value, 0);
    if (salaryIn > 0 && savingsPct > 0) items.push({ type: 'savings', label: `Para as metas (${Math.round(savingsPct * 100)}% do salário)`, value: -Math.floor(salaryIn * savingsPct) });
    if (isCurrent) {
      // salário já registrado, mas o plano do mês ainda não foi aceito: o valor das metas ainda vai sair
      const pend = fin.data.plans.filter((p) => p.status === PlanStatus.PENDING && p.cycleStart >= range.from && p.cycleStart <= range.to);
      pend.forEach((p) => { const v = Math.floor(p.income * Rules.savingsPercent(p.rule) / 100); if (v > 0) items.push({ type: 'savings', label: 'Para as metas (plano do mês ainda não aceito)', value: -v }); });
    }

    const inflow = sum(items.filter((x) => x.value > 0), (x) => x.value);
    const outflow = -sum(items.filter((x) => x.value < 0), (x) => x.value);
    const start = balance; const result = inflow - outflow; balance += result;
    const level = balance < 0 ? 'CRIT' : result < 0 ? 'WARN' : 'OK';
    const reason = balance < 0 ? `O saldo fica negativo: ${fmtMoney(balance)}.`
      : result < 0 ? `Sai mais do que entra (${fmtMoney(result)}); o saldo cobre.` : `Sobra ${fmtMoney(result)} no mês.`;
    rows.push({ from: range.from, to: range.to, isCurrent, items, inflow, outflow, result, start, end: balance, level, reason });
  }
  return { rows, variableMonthly, variableBasis };
}
