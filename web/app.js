// Rubills web — telas. Mesmas funções do app Android (29 user stories do MVP).
import * as F from './finance.js';
import { Store } from './store.js';

const { Kind, Tag, InvoiceStatus, PlanStatus, Rules, fmtMoney: $m, fmtDate, fmtShort, parseMoney, toInput } = F;
const store = new Store();
window.rubills = store; // útil para suporte

// =================================================================== utilidades de DOM
function h(tag, attrs, ...kids) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null || v === false) continue;
    if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === 'class') el.className = v;
    else if (k === 'style') el.style.cssText = v;
    else if (k === 'value') el.value = v;
    else if (k === 'checked') el.checked = !!v;
    else if (v === true) el.setAttribute(k, '');
    else el.setAttribute(k, v);
  }
  kids.flat(Infinity).forEach((c) => { if (c != null && c !== false) el.append(c instanceof Node ? c : String(c)); });
  return el;
}
const card = (opts, ...kids) => h('div', {
  class: `card${opts.onclick ? ' tap' : ''}${opts.tone ? ` ${opts.tone}` : ''}`, onclick: opts.onclick,
}, opts.title ? h('h2', {}, opts.title) : null, ...kids);
const row = (l, v, o = {}) => h('div', { class: 'row' }, h('span', { class: 'l' }, l), h('span', { class: `v${o.b ? ' b' : ''}${o.cls ? ` ${o.cls}` : ''}` }, v));
const bar = (frac, color) => h('div', { class: 'bar' }, h('i', { style: `width:${Math.round(Math.min(1, Math.max(0, frac)) * 100)}%;${color ? `background:${color}` : ''}` }));
const field = (label, input) => h('label', { class: 'field' }, h('span', {}, label), input);
/** Campo de dinheiro: digite só números, a vírgula entra sozinha (3277 → 32,77). */
function moneyInput(cents, attrs = {}) {
  const inp = h('input', { class: 'input', inputmode: 'numeric', autocomplete: 'off', placeholder: '0,00', value: cents ? toInput(cents) : '', ...attrs });
  inp.addEventListener('input', () => {
    const v = F.maskMoney(inp.value);
    if (v !== inp.value) { inp.value = v; try { inp.setSelectionRange(v.length, v.length); } catch { /* ok */ } }
  });
  inp.addEventListener('focus', () => setTimeout(() => { try { inp.setSelectionRange(inp.value.length, inp.value.length); } catch { /* ok */ } }, 0));
  return h('div', { class: 'money' }, inp);
}
const moneyVal = (wrap) => parseMoney(wrap.querySelector('input').value);
const textInput = (value, attrs = {}) => h('input', { class: 'input', value: value ?? '', autocomplete: 'off', ...attrs });
const dayInput = (value, attrs = {}) => h('input', { class: 'input', inputmode: 'numeric', maxlength: '2', value: value ?? '', ...attrs });
const dateInput = (e) => h('input', { class: 'input', type: 'date', value: F.edToIso(e) });
const empty = (t) => h('div', { class: 'empty' }, t);
const hex = (c) => `#${(Number(c) % 0x1000000).toString(16).padStart(6, '0')}`;
const healthColor = (l) => ({ OK: 'var(--ok)', WARN: 'var(--warn)', CRIT: 'var(--crit)' }[l]);
const healthName = (l) => ({ OK: 'Saudável', WARN: 'Atenção', CRIT: 'Crítico' }[l]);

/** Grupo de chips de escolha única. Retorna { el, get() }. */
function chips(options, selected, onSelect, disabled = false) {
  let cur = selected;
  const el = h('div', { class: 'chips' });
  const btns = options.map((o) => {
    const b = h('button', { class: `chip${o.value === cur ? ' on' : ''}`, type: 'button', disabled }, o.label);
    b.addEventListener('click', () => {
      cur = o.value; btns.forEach((x, i) => x.classList.toggle('on', options[i].value === cur)); onSelect?.(cur);
    });
    return b;
  });
  el.append(...btns);
  return { el, get: () => cur };
}
const categoryChips = (f, selected, onSelect) => chips(
  [{ value: null, label: 'Sem categoria' }, ...f.data.categories.filter((c) => !c.archived).map((c) => ({ value: c.id, label: `${c.emoji} ${c.name}` }))],
  selected ?? null, onSelect,
);

function toast(msg) {
  const t = document.getElementById('toast'); t.textContent = msg; t.classList.add('show');
  clearTimeout(toast.timer); toast.timer = setTimeout(() => t.classList.remove('show'), 2600);
}

/** Folha (modal) que sobe de baixo. actions: [{label, kind, onClick → false mantém aberto}] */
function modal(title, body, actions = []) {
  const root = document.getElementById('modal-root');
  const close = () => { root.innerHTML = ''; };
  const backdrop = h('div', { class: 'backdrop' });
  backdrop.addEventListener('click', (e) => { if (e.target === backdrop) close(); });
  const btns = actions.map((a) => {
    const b = h('button', { class: `btn ${a.kind || ''}`, type: 'button' }, a.label);
    b.addEventListener('click', () => { if (a.onClick?.() !== false) close(); });
    return b;
  });
  backdrop.append(h('div', { class: 'sheet' }, h('h3', {}, title), body, btns.length ? h('div', { class: 'btns' }, btns) : null));
  root.innerHTML = ''; root.append(backdrop);
  return { close, buttons: btns };
}
const confirmModal = (title, text, label, onOk) => modal(title, h('p', { class: 'muted', style: 'margin:0' }, text), [
  { label: 'Cancelar', kind: 'secondary' }, { label, onClick: onOk },
]);
function moneyModal(title, initial, label, message, onOk) {
  const inp = moneyInput(initial);
  const m = modal(title, h('div', { class: 'field' }, message ? h('p', { class: 'muted', style: 'margin:0' }, message) : null, inp), [
    { label: 'Cancelar', kind: 'secondary' },
    { label, onClick: () => { const v = moneyVal(inp); if (!(v > 0)) { toast('Informe um valor.'); return false; } onOk(v); return true; } },
  ]);
  setTimeout(() => inp.querySelector('input').focus(), 50);
  return m;
}

// =================================================================== navegação
const TABS = [
  ['home', 'Início', '🏠'], ['history', 'Extrato', '📋'], ['goals', 'Metas', '🎯'], ['cards', 'Cartões', '💳'], ['more', 'Mais', '☰'],
];
const route = () => {
  const raw = location.hash.replace(/^#\/?/, '') || 'home';
  const [path, qs] = raw.split('?');
  const parts = path.split('/');
  return { name: parts[0], id: parts[1] != null ? Number(parts[1]) : null, q: new URLSearchParams(qs || '') };
};
const go = (p) => { location.hash = `#/${p}`; };
const back = () => { if (history.length > 1) history.back(); else go('home'); };

function screen({ title, backBtn = false, actions = [], fab = null, tab = null }, ...content) {
  const top = h('header', { class: 'topbar' },
    backBtn ? h('button', { class: 'icon-btn', onclick: back, 'aria-label': 'Voltar' }, '‹') : null,
    h('h1', {}, title), ...actions);
  const nav = tab ? h('nav', { class: 'bottomnav' }, TABS.map(([r, l, ic]) =>
    h('a', { href: `#/${r}`, class: r === tab ? 'on' : '' }, h('span', { class: 'ic' }, ic), l))) : null;
  return h('div', { class: `screen${tab ? ' with-nav' : ''}` }, top, h('main', { class: 'content' }, content), fab, nav);
}
const fabBtn = (label, onclick, withNav = true) => h('button', { class: `fab${withNav ? '' : ' no-nav'}`, onclick }, label);

// =================================================================== renderização
let unlocked = sessionStorage.getItem('rubills.unlocked') === '1';

function render() {
  const app = document.getElementById('app');
  const d = store.data;
  let view;
  if (d.pinHash && !unlocked) view = LockScreen();
  else if (!d.settings.onboarded) view = Onboarding();
  else {
    const f = new F.Finance(d, F.todayEd());
    const r = route();
    const screens = {
      home: () => Home(f), history: () => History(f, r.q.get('f') || 'all'), goals: () => Goals(f), cards: () => Cards(f),
      more: () => More(), entry: () => Entry(f), goal: () => GoalDetail(f, r.id), goalEdit: () => GoalEdit(f, r.id),
      card: () => CardDetail(f, r.id), cardEdit: () => CardEdit(f, r.id), invoice: () => InvoiceView(f, r.id, r.q.get('confirm') === '1'),
      plan: () => Plan(f), fixed: () => Fixed(f), categories: () => Categories(f), check: () => CheckBalance(f),
      settings: () => SettingsView(f), backup: () => BackupView(), security: () => Security(), forecast: () => Forecast(f),
    };
    view = (screens[r.name] || screens.home)();
  }
  const y = window.scrollY; const same = render.last === location.hash;
  app.replaceChildren(view);
  render.last = location.hash;
  window.scrollTo(0, same ? y : 0);
}
store.onChange(() => { document.getElementById('modal-root').innerHTML = ''; render(); });
window.addEventListener('hashchange', () => { document.getElementById('modal-root').innerHTML = ''; render(); });

/** Pergunta do dia do salário: N-ésimo dia útil (padrão) ou dia fixo do mês. */
function paydayPicker(day, business) {
  let mode = business !== false;
  const num = dayInput(String(day ?? 5));
  const label = h('span', {});
  const preview = h('span', { class: 'small hint' });
  const upd = () => {
    label.textContent = mode ? 'Seu salário cai em qual dia útil do mês?' : 'Em que dia do mês o salário cai?';
    const n = Number(num.value);
    if (!(n >= 1 && n <= (mode ? 23 : 31))) { preview.textContent = ''; return; }
    const [y, m] = F.ymd(F.todayEd()); const [y2, m2] = F.addMonths(y, m, 1);
    const spec = { day: n, business: mode };
    preview.textContent = `${F.paydayLabel(spec)}: ${fmtDate(F.paydayIn(y, m, spec))} neste mês e ${fmtDate(F.paydayIn(y2, m2, spec))} no próximo.`;
  };
  const kind = chips([{ value: true, label: 'Dia útil' }, { value: false, label: 'Dia fixo do mês' }], mode, (v) => { mode = v; upd(); });
  num.addEventListener('input', upd); upd();
  const el = h('div', { class: 'field' }, label, kind.el, num, preview,
    h('span', { class: 'small muted' }, 'Dias úteis: segunda a sexta, sem feriados nacionais, Carnaval, Sexta-feira Santa e Corpus Christi.'));
  return { el, get: () => ({ day: Number(num.value), business: mode }), valid: () => { const n = Number(num.value); return n >= 1 && n <= (mode ? 23 : 31); } };
}

// =================================================================== M1 primeiro uso
function Onboarding() {
  const inc = moneyInput(0); const bal = moneyInput(0); const pay = paydayPicker(5, true);
  const standalone = window.matchMedia('(display-mode: standalone)').matches || navigator.standalone;
  return h('div', { class: 'center' },
    h('p', { class: 'brand' }, 'Rubills'),
    h('p', { style: 'margin:0;font-size:18px' }, 'Suas finanças, do seu jeito. Vamos começar com três números.'),
    field('Quanto você ganha por mês', inc), field('Quanto tem hoje na conta', bal), pay.el,
    h('p', { class: 'muted small', style: 'margin:0' }, 'Seus dados ficam só neste aparelho. Nada é enviado para a internet.'),
    h('button', { class: 'btn', onclick: () => {
      const i = moneyVal(inc); const b = moneyVal(bal) ?? 0;
      if (!(i > 0)) return toast('Informe sua renda.');
      if (!pay.valid()) return toast('Confira o dia do salário.');
      const p = pay.get();
      store.completeOnboarding(i, b, p.day, F.todayEd(), p.business);
    } }, 'Começar'),
    !standalone ? card({ tone: 'tertiary' }, h('b', {}, 'Dica para o iPhone'),
      h('span', { class: 'small' }, 'No Safari, toque em Compartilhar (□↑) → "Adicionar à Tela de Início". O Rubills vira um app e funciona sem internet.')) : null,
    h('button', { class: 'btn ghost', onclick: () => go('backup') }, 'Já tenho um backup'),
  );
}

// =================================================================== M8 início / saúde
function Home(f) {
  const hl = f.health(); const b = f.budget(); const plan = f.planFor(f.cycle); const today = f.today;
  const alerts = [];
  if (plan && plan.status === PlanStatus.PENDING) {
    alerts.push(card({ title: 'Seu plano do mês está esperando', tone: 'primary', onclick: () => go('plan') },
      h('span', {}, 'Veja quanto guardar em cada meta e confirme.')));
  }
  if (f.scheduledDue.length) {
    alerts.push(card({ title: 'Agendados para confirmar' },
      f.scheduledDue.map((t) => h('div', { class: 'row', style: 'align-items:center;cursor:pointer', onclick: () => confirmScheduled(f, t) },
        h('span', {}, `${txTitle(f, t)} · ${fmtShort(t.epochDay)}`),
        h('span', { class: 'v' }, h('b', {}, $m(t.value)), ' ', h('span', { class: 'hint' }, 'Confirmar ›'))))));
  }
  f.invoicesToConfirm.forEach((inv) => {
    const c = f.card(inv.cardId); const isToday = inv.dueEpoch === today;
    alerts.push(card({ title: isToday ? `Hoje é o dia do pagamento do ${c?.name || 'cartão'}` : `Fatura do ${c?.name || 'cartão'} aguardando confirmação`,
      tone: 'tertiary', onclick: () => go(`invoice/${inv.id}?confirm=1`) },
    h('span', {}, `Vencimento ${fmtDate(inv.dueEpoch)} · fatura estimada ${$m(f.invoiceTotal(inv))}`),
    h('span', { class: 'small' }, 'Toque para confirmar o valor e o pagamento.')));
  });
  const dueFixed = f.fixedFor(f.cycle).filter((s) => !s.paidTx && s.dueDate <= today + 1);
  if (dueFixed.length) alerts.push(card({ title: 'Contas fixas para pagar', onclick: () => go('fixed') },
    dueFixed.map((s) => row(`${s.fixed.name} · ${fmtShort(s.dueDate)}`, $m(s.fixed.value)))));
  if (f.uncategorizedCount > 0) alerts.push(card({ onclick: () => go('history?f=uncat') },
    h('span', {}, `${f.uncategorizedCount} lançamento(s) sem categoria. Toque para classificar.`)));

  const frac = hl.free > 0 ? hl.spent / hl.free : (hl.spent > 0 ? 1 : 0);
  const due = f.invoicesDueIn(f.cycle).reduce((a, i) => a + f.invoiceTotal(i), 0);
  const cats = f.categoryBreakdown();

  return screen({ title: 'Rubills', tab: 'home',
    actions: [h('button', { class: 'icon-btn', onclick: () => go('check'), 'aria-label': 'Conferir saldo' }, '⟳')],
    fab: fabBtn('+ Lançar', () => go('entry')) },
  alerts,
  card({},
    h('span', { class: 'label' }, 'Saldo disponível'),
    h('div', { class: 'big' }, $m(hl.balance)),
    h('div', { class: 'health', style: `color:${healthColor(hl.level)}` }, h('span', { class: 'dot', style: `background:${healthColor(hl.level)}` }), healthName(hl.level)),
    h('span', {}, hl.reason)),
  card({ title: `Este mês (${fmtShort(f.cycle.start)} a ${fmtShort(f.cycle.end)})` },
    row('Pode gastar por dia', $m(hl.perDayAllowed), { b: true }),
    row('Você está gastando por dia', $m(hl.avgPerDay)),
    row('Gasto livre usado', `${$m(hl.spent)} de ${$m(hl.free)}`),
    bar(frac, healthColor(hl.level)),
    row('Faltam', `${hl.daysLeft} dia(s)`),
    row('Guardado nas metas', $m(hl.saved))),
  card({ title: 'Compromissos do mês', onclick: () => go('plan') },
    row('Renda', $m(b.income)),
    !plan && f.cycle.start <= today ? h('span', { class: 'small hint', onclick: (e) => { e.stopPropagation(); go('settings'); } },
      `Salário de ${fmtShort(f.cycle.start)} ainda não registrado · Registrar ›`) : null,
    row(`Para poupanças (${b.savingsPercent}%)`, $m(b.savingsAmount)),
    row('Despesas fixas', $m(b.fixed)),
    b.installments > 0 ? row('Parcelas no cartão', $m(b.installments)) : null,
    due > 0 ? row(`Faturas a pagar até ${fmtShort(f.cycle.end)}`, $m(due)) : null,
    row('Saldo previsto no fim do mês', $m(hl.projectedEnd), { b: true, cls: hl.projectedEnd < 0 ? 'neg' : '' })),
  (() => {
    const fc = F.forecast(f, 4).rows.slice(1);
    return card({ title: 'Próximos meses', onclick: () => go('forecast') },
      fc.map((r) => h('div', { class: 'row', style: 'align-items:center' },
        h('span', { class: 'l' }, h('span', { class: 'dot', style: `background:${healthColor(r.level)};margin-right:8px` }), MONTH_NAMES[F.ymd(r.from)[1] - 1]),
        h('span', { class: `v b${r.end < 0 ? ' neg' : ''}` }, $m(r.end)))),
      h('span', { class: 'small hint' }, 'Saldo previsto no fim de cada mês · ver previsão ›'));
  })(),
  card({ title: 'Gastos por categoria' },
    cats.length ? null : h('span', { class: 'muted' }, 'Nenhum gasto neste mês ainda.'),
    cats.map((cs) => {
      const c = f.category(cs.categoryId);
      const pct = b.income > 0 ? F.fmtPct(cs.value / b.income) : '-';
      const trend = !cs.previous ? '' : cs.value > cs.previous ? ' ▲' : cs.value < cs.previous ? ' ▼' : '';
      return h('div', { class: 'row' }, h('span', {}, `${c?.emoji || '❔'} ${c?.name || 'Sem categoria'}`),
        h('span', { class: 'v' }, h('span', { class: 'muted small' }, `${pct}  `), h('b', {}, $m(cs.value) + trend)));
    }),
    cats.some((c) => c.previous > 0) ? h('span', { class: 'muted small' }, '▲▼ comparado ao mês anterior · % da renda') : null),
  );
}

// =================================================================== M2 lançamento
function Entry(f) {
  let income = false; let installments = 1;
  const cards = f.data.cards.filter((c) => !c.archived);
  const amountWrap = moneyInput(0, { class: 'input amount-input', 'aria-label': 'Valor', enterkeyhint: 'done' });
  const amountIn = amountWrap.querySelector('input');
  const value = () => moneyVal(amountWrap) ?? 0;
  const desc = textInput('', { placeholder: 'Ex.: almoço, Uber, farmácia' });
  const date = dateInput(F.todayEd());
  const cat = categoryChips(f, null);
  const fixedBox = h('input', { type: 'checkbox' });
  const instLabel = h('b', {}, '1×');
  const instInfo = h('span', { class: 'muted small' });
  const hint = h('span', { class: 'hint' });
  const schedHint = h('span', { class: 'hint' });
  const pay = chips([{ value: null, label: 'Saldo (débito/Pix)' }, ...cards.map((c) => ({ value: c.id, label: `💳 ${c.name}` }))], null, () => update());
  const fixedRow = h('label', { class: 'check' }, fixedBox, h('span', {}, 'Despesa fixa (repete todo mês)'));
  const expenseOnly = h('div', { style: 'display:flex;flex-direction:column;gap:10px' },
    h('span', { class: 'label' }, 'Pagamento'), pay.el,
    h('div', { class: 'row', style: 'align-items:center' }, h('span', {}, 'Parcelas'),
      h('span', { style: 'display:flex;gap:8px;align-items:center' },
        h('button', { class: 'chip', type: 'button', onclick: () => { if (installments > 1) installments--; update(); } }, '−'), instLabel,
        h('button', { class: 'chip', type: 'button', onclick: () => { if (installments < 48) installments++; update(); } }, '+'))),
    instInfo, hint, fixedRow);
  const details = h('div', { style: 'display:none;flex-direction:column;gap:10px' },
    field('Descrição', desc), h('span', { class: 'label' }, 'Categoria'), cat.el, expenseOnly);
  const toggle = h('button', { class: 'btn ghost', type: 'button', onclick: () => {
    const open = details.style.display === 'none'; details.style.display = open ? 'flex' : 'none';
    toggle.textContent = open ? 'Esconder detalhes' : 'Mais detalhes (opcional)';
  } }, 'Mais detalhes (opcional)');
  const typeChips = chips([{ value: false, label: 'Gasto' }, { value: true, label: 'Entrada' }], false, (v) => { income = v; update(); });
  const save = h('button', { class: 'btn', disabled: true }, 'Salvar');
  const title = h('h1', {}, 'Novo gasto');
  const dateEd = () => (date.value ? F.isoToEd(date.value) : F.todayEd());

  function update() {
    amountIn.classList.toggle('pos', income);
    title.textContent = income ? 'Nova entrada' : 'Novo gasto';
    expenseOnly.style.display = income ? 'none' : 'flex';
    instLabel.textContent = `${installments}×`;
    const cardSel = cards.find((c) => c.id === pay.get());
    instInfo.textContent = installments > 1 && value() > 0 ? `${installments}× de ${$m(F.split(value(), installments).at(-1))}` : '';
    if (cardSel) {
      const sl = F.slots(dateEd(), cardSel.bestDay, cardSel.dueDay, 1)[0];
      hint.textContent = `Vai cair na fatura que vence em ${fmtDate(sl.due)}${installments > 1 ? ' (1ª parcela)' : ''}.`;
    } else hint.textContent = installments > 1 ? 'A 1ª parcela sai do saldo agora; as demais viram conta fixa nos próximos meses.' : '';
    fixedRow.style.display = !cardSel && installments === 1 ? 'flex' : 'none';
    const future = dateEd() > F.todayEd();
    schedHint.textContent = future ? `Data futura: fica agendado para ${fmtDate(dateEd())} e só entra no saldo quando você confirmar nesse dia.` : '';
    save.textContent = future ? 'Agendar' : 'Salvar';
    save.disabled = value() <= 0;
  }
  amountIn.addEventListener('input', update);
  amountIn.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); if (!save.disabled) save.click(); } });
  date.addEventListener('change', update);
  save.addEventListener('click', () => {
    const cardSel = cards.find((c) => c.id === pay.get());
    const future = dateEd() > F.todayEd();
    store.addEntry({
      isIncome: income, value: value(), date: dateEd(), categoryId: cat.get(),
      description: desc.value.trim(), cardId: income ? null : (cardSel?.id ?? null), installments: income ? 1 : installments,
      fixed: !income && !cardSel && installments === 1 && fixedBox.checked,
    }, F.todayEd());
    toast(future ? 'Agendado!' : 'Lançado!'); back();
  });
  const s = h('div', { class: 'screen' },
    h('header', { class: 'topbar' }, h('button', { class: 'icon-btn', onclick: back, 'aria-label': 'Voltar' }, '‹'), title),
    h('main', { class: 'content' }, typeChips.el, amountWrap, field('Data', date), schedHint, toggle, details, save));
  update();
  setTimeout(() => amountIn.focus(), 60);
  return s;
}

/** Confirmar um lançamento agendado quando a data chega. */
function confirmScheduled(f, t) {
  const val = moneyInput(t.value);
  const cd = f.card(t.cardId);
  modal('Confirmar lançamento agendado', h('div', { style: 'display:flex;flex-direction:column;gap:10px' },
    h('span', {}, `${txTitle(f, t)} · agendado para ${fmtDate(t.epochDay)}${cd ? ` · 💳 ${cd.name}` : ''}${t.installments > 1 ? ` · ${t.installments}×` : ''}`),
    field('Valor que aconteceu', val),
    h('span', { class: 'small muted' }, t.kind === Kind.INCOME ? 'Ao confirmar, o valor entra no saldo.' : cd ? 'Ao confirmar, a compra entra na fatura do cartão.' : 'Ao confirmar, o valor sai do saldo.'),
    h('button', { class: 'btn danger', type: 'button', onclick: () => confirmModal('Não aconteceu?', 'O agendamento será excluído.', 'Excluir', () => store.deleteTx(t)) }, 'Não aconteceu (excluir)')), [
    { label: 'Depois', kind: 'secondary' },
    { label: 'Confirmar', onClick: () => { const v = moneyVal(val); if (!(v > 0)) { toast('Informe o valor.'); return false; } store.confirmScheduled(t, v); toast('Confirmado.'); return true; } },
  ]);
}

// =================================================================== M9 extrato
const FILTERS = [['all', 'Todos'], ['expense', 'Gastos'], ['income', 'Entradas'], ['sched', 'Agendados'], ['goal', 'Metas'], ['card', 'Cartão'], ['uncat', 'Sem categoria']];
let historyRange = null;

function txTitle(f, t) {
  if (t.description) return t.description;
  const c = f.category(t.categoryId); if (c) return c.name;
  const g = f.data.goals.find((x) => x.id === t.goalId)?.name || 'meta';
  return { OPENING: 'Saldo inicial', INCOME: 'Entrada', GOAL_DEPOSIT: `Guardado em ${g}`, GOAL_WITHDRAW: `Retirado de ${g}`, CARD_PAYMENT: 'Pagamento de fatura' }[t.kind] || 'Gasto';
}
function txItem(f, t, onclick) {
  const c = f.category(t.categoryId); const cd = f.card(t.cardId);
  const positive = [Kind.INCOME, Kind.OPENING, Kind.GOAL_WITHDRAW].includes(t.kind) ? true : (t.kind === Kind.EXPENSE && t.cardId != null ? null : false);
  const em = c ? c.emoji : t.goalId != null ? '🎯' : t.kind === Kind.CARD_PAYMENT ? '💳' : (t.kind === Kind.INCOME || t.kind === Kind.OPENING) ? '💰' : '❔';
  const extra = [t.scheduled ? (t.epochDay <= f.today ? '⏳ confirmar' : '⏳ agendado') : null, fmtShort(t.epochDay), cd ? `💳 ${cd.name}` : null,
    t.scheduled ? (t.installments > 1 ? `${t.installments}×` : null) : (t.installments > 0 ? `${t.installment}/${t.installments}` : null),
    t.fixedId != null ? 'fixa' : null].filter(Boolean).join(' · ');
  return h('div', { class: `item${t.scheduled ? ' sched' : ''}`, onclick },
    h('span', { class: 'em' }, em),
    h('div', { class: 'mid' }, h('div', { class: 't' }, txTitle(f, t)), h('div', { class: 's' }, extra)),
    h('span', { class: `amt${positive === true ? ' pos' : positive === null ? ' muted' : ''}` }, `${positive === true ? '+ ' : positive === false ? '− ' : ''}${$m(t.value)}`));
}

function History(f, filter) {
  if (!historyRange) historyRange = F.monthRange(f.today);
  const r = historyRange;
  let catFilter = null;
  const listEl = h('div', { class: 'list' });
  const summaryEl = h('div');
  const inRange = (t) => t.competenceDay >= r.from && t.competenceDay <= r.to;
  const draw = () => {
    const list = f.allTx.filter((t) => (filter === 'uncat' || inRange(t)) && ({
      sched: !!t.scheduled,
      expense: t.kind === Kind.EXPENSE, income: t.kind === Kind.INCOME || t.kind === Kind.OPENING, goal: t.goalId != null,
      card: t.cardId != null, uncat: t.kind === Kind.EXPENSE && t.categoryId == null && t.tag === Tag.NONE && !t.scheduled,
    }[filter] ?? true) && (catFilter == null || t.categoryId === catFilter))
      .sort((x, y) => y.competenceDay - x.competenceDay || y.id - x.id);
    listEl.replaceChildren(...(list.length ? list.map((t) => txItem(f, t, () => (t.scheduled && t.epochDay <= f.today ? confirmScheduled(f, t) : editTx(f, t)))) : [empty('Nenhum lançamento aqui.')]));
  };
  const typeChips = chips(FILTERS.map(([v, l]) => ({ value: v, label: l })), filter, (v) => go(`history?f=${v}`));
  const activeCats = f.data.categories.filter((x) => !x.archived);
  const cats = chips(activeCats.map((x) => ({ value: x.id, label: `${x.emoji} ${x.name}` })), null, (v) => {
    catFilter = catFilter === v ? null : v;
    [...cats.el.children].forEach((btn, i) => btn.classList.toggle('on', activeCats[i].id === catFilter));
    draw();
  });
  draw();

  // ---------- período (editável; padrão: mês do 1º ao último dia)
  let periodEl = null;
  if (filter !== 'uncat') {
    const [y, m] = F.ymd(r.from); const full = r.from === F.monthRange(r.from).from && r.to === F.monthRange(r.from).to;
    const MONTHS = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', 'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro'];
    const label = full ? `${MONTHS[m - 1]} de ${y}` : `${fmtDate(r.from)} a ${fmtDate(r.to)}`;
    const fromIn = dateInput(r.from); const toIn = dateInput(r.to);
    const custom = h('div', { class: 'two', style: 'display:none' }, field('De', fromIn), field('Até', toIn));
    const apply = () => {
      if (!fromIn.value || !toIn.value) return;
      let a1 = F.isoToEd(fromIn.value); let b1 = F.isoToEd(toIn.value); if (a1 > b1) [a1, b1] = [b1, a1];
      historyRange = { from: a1, to: b1 }; render();
    };
    fromIn.addEventListener('change', apply); toIn.addEventListener('change', apply);
    periodEl = h('div', { style: 'display:flex;flex-direction:column;gap:8px' },
      h('div', { class: 'row', style: 'align-items:center' },
        h('button', { class: 'icon-btn', onclick: () => { historyRange = F.shiftRange(r, -1); render(); }, 'aria-label': 'Período anterior' }, '‹'),
        h('button', { class: 'btn ghost', style: 'font-size:17px;color:var(--text)', onclick: () => { custom.style.display = custom.style.display === 'none' ? 'grid' : 'none'; } }, `${label} ▾`),
        h('button', { class: 'icon-btn', onclick: () => { historyRange = F.shiftRange(r, 1); render(); }, 'aria-label': 'Próximo período' }, '›')),
      custom,
      !full || r.from !== F.monthRange(f.today).from ? h('button', { class: 'btn ghost small', onclick: () => { historyRange = F.monthRange(f.today); render(); } }, 'Voltar para o mês atual') : null,
      r.from > f.today ? h('button', { class: 'btn ghost small', onclick: () => go('forecast') }, '🔮 Ver a previsão completa deste e dos próximos meses ›') : null);

    // ---------- receitas x despesas e saldo do período
    const sm = F.periodSummary(f.allTx, r.from, r.to);
    const catName = (id) => { const c = f.category(id); return c ? `${c.emoji} ${c.name}` : '❔ Sem categoria'; };
    const group = (title, total, items, cls) => {
      const body = h('div', { style: 'display:none;flex-direction:column;gap:4px;padding:4px 0 4px 12px' },
        items.length ? items.map((x) => row(catName(x.categoryId), $m(x.value))) : h('span', { class: 'small muted' }, 'Nada no período.'));
      const head = h('div', { class: 'row', style: 'cursor:pointer', onclick: () => { body.style.display = body.style.display === 'none' ? 'flex' : 'none'; } },
        h('span', {}, `${title} ▾`), h('b', { class: cls }, $m(total)));
      return [head, body];
    };
    // ---------- previsão: salário ainda não registrado + agendados
    const expected = f.expectedSalaries(r.from, r.to);
    const expTotal = expected.reduce((a, x) => a + x.value, 0);
    let forecast = null;
    if (expected.length || sm.scheduledCount) {
      const projected = sm.balance + expTotal + sm.scheduledIncome - sm.scheduledExpense;
      forecast = h('div', { style: 'display:flex;flex-direction:column;gap:6px;background:var(--surface-2);border-radius:12px;padding:10px 12px;margin-top:4px' },
        h('span', { class: 'label' }, 'Previsto (ainda não aconteceu)'),
        expected.map((x) => h('div', { class: 'row', style: 'cursor:pointer', onclick: () => go('settings') },
          h('span', { class: 'l' }, `💰 Salário previsto · ${fmtShort(x.date)}`), h('span', { class: 'v pos' }, `+ ${$m(x.value)}`))),
        sm.scheduledIncome ? row('⏳ Entradas agendadas', `+ ${$m(sm.scheduledIncome)}`, { cls: 'pos' }) : null,
        sm.scheduledExpense ? row('⏳ Gastos agendados', `− ${$m(sm.scheduledExpense)}`) : null,
        h('div', { class: 'row' }, h('b', {}, 'Saldo previsto do período'), h('b', { class: projected < 0 ? 'neg' : 'pos' }, $m(projected))),
        expected.length && expected[0].date <= f.today
          ? h('button', { class: 'btn ghost small', style: 'align-self:flex-start;padding:4px 0', onclick: () => go('settings') }, 'O salário já caiu? Registrar ›') : null);
    }
    summaryEl.replaceChildren(card({},
      group('Receitas', sm.income, sm.incomeByCategory, 'pos'),
      group('Despesas', sm.expense, sm.expenseByCategory, ''),
      h('div', { style: 'border-top:1px solid var(--line);margin:4px 0' }),
      h('div', { class: 'row' }, h('b', {}, 'Saldo do período'),
        h('b', { class: sm.balance < 0 ? 'neg' : 'pos', style: 'font-size:20px' }, $m(sm.balance))),
      sm.balance < 0 ? h('span', { class: 'small neg' }, 'Você gastou mais do que recebeu neste período.') : null,
      sm.saved ? h('span', { class: 'small muted' }, `Guardado nas metas no período: ${$m(sm.saved)} (não entra no saldo do período).`) : null,
      forecast,
      h('span', { class: 'small muted' }, 'Toque em Receitas ou Despesas para ver por categoria. Compras no cartão contam na data da compra.')));
  }
  return screen({ title: 'Extrato', tab: 'history', fab: fabBtn('+ Lançar', () => go('entry')) }, periodEl, summaryEl, typeChips.el, cats.el, listEl);
}

function editTx(f, t) {
  const isGroup = t.groupId != null && t.cardId != null;
  const canEditDate = !!t.scheduled || (t.cardId == null && t.fixedId == null && t.goalId == null && t.tag === Tag.NONE);
  const val = moneyInput(t.value); const desc = textInput(t.description);
  const cat = categoryChips(f, t.categoryId); const date = dateInput(t.epochDay);
  const body = h('div', { style: 'display:flex;flex-direction:column;gap:10px' },
    field(isGroup ? 'Valor desta parcela' : 'Valor', val), field('Descrição', desc),
    (t.kind === Kind.EXPENSE || t.kind === Kind.INCOME) ? [h('span', { class: 'label' }, 'Categoria'), cat.el] : null,
    canEditDate ? field('Data', date) : null,
    h('button', { class: 'btn danger', type: 'button', onclick: () => confirmModal('Excluir?', 'O saldo será recalculado. Esta ação não pode ser desfeita.',
      'Excluir', () => store.deleteTx(t)) }, isGroup ? `Excluir todas as ${t.installments} parcelas` : 'Excluir lançamento'));
  modal('Editar lançamento', body, [
    { label: 'Cancelar', kind: 'secondary' },
    { label: 'Salvar', onClick: () => {
      const v = moneyVal(val); if (v == null || v === 0) { toast('Valor inválido.'); return false; }
      const day = canEditDate ? F.isoToEd(date.value) : null;
      if (t.scheduled && day != null && day <= f.today) { toast('Para uma data de hoje ou passada, use "Confirmar".'); }
      store.updateTx({ ...t, value: v, description: desc.value.trim(), categoryId: cat.get(),
        epochDay: day ?? t.epochDay, competenceDay: day ?? t.competenceDay });
      return true;
    } },
  ]);
}

// =================================================================== M5 metas
const etaText = (s) => (s.missing === 0 ? 'Meta atingida! 🎉' : s.eta == null ? 'Sem depósitos recentes para estimar a chegada.'
  : `No ritmo atual, chega em ${F.fmtMonthYear(s.eta)}${s.onTrack === true ? ' · dentro do prazo' : s.onTrack === false ? ' · atrasado' : ''}`);

function Goals(f) {
  const goals = f.data.goals.filter((g) => !g.archived);
  return screen({ title: 'Metas', tab: 'goals', fab: fabBtn('+ Meta', () => go('goalEdit/0')) },
    card({}, row('Total guardado', $m(f.totalSaved), { b: true }), row('Guardado neste mês', $m(f.savedIn(f.cycle)))),
    goals.length ? null : empty('Crie sua primeira meta, como uma viagem ou uma reserva de emergência.'),
    goals.map((g) => {
      const s = f.goalStatus(g);
      return card({ onclick: () => go(`goal/${g.id}`) },
        h('div', { class: 'row', style: 'align-items:center' },
          h('span', { style: 'font-size:28px' }, g.emoji),
          h('div', { style: 'flex:1' }, h('b', {}, g.name), h('div', { class: 'small muted' }, `${$m(s.saved)} de ${$m(g.target)}`)),
          h('b', {}, F.fmtPct(s.progress))),
        bar(s.progress), h('span', { class: 'small muted' }, etaText(s)));
    }));
}

function GoalDetail(f, id) {
  const g = f.data.goals.find((x) => x.id === id); if (!g) { go('goals'); return h('div'); }
  const s = f.goalStatus(g);
  return screen({ title: `${g.emoji} ${g.name}`, backBtn: true, actions: [
    h('button', { class: 'icon-btn', onclick: () => go(`goalEdit/${g.id}`), 'aria-label': 'Editar' }, '✎'),
    h('button', { class: 'icon-btn', onclick: () => confirmModal('Excluir meta?', `O valor guardado (${$m(s.saved)}) volta para o saldo. Não dá para desfazer.`,
      'Excluir', () => { store.deleteGoal(g.id); go('goals'); }), 'aria-label': 'Excluir' }, '🗑')] },
  card({},
    h('div', { class: 'big' }, $m(s.saved)), h('span', { class: 'muted' }, `de ${$m(g.target)}`), bar(s.progress),
    h('div', { class: 'btns' },
      h('button', { class: 'btn', onclick: () => moneyModal(`Guardar em ${g.name}`, 0, 'Guardar', `O valor sai do seu saldo disponível (${$m(f.balance)}).`,
        (v) => store.moveGoal(g.id, v, true, F.todayEd())) }, 'Guardar'),
      h('button', { class: 'btn secondary', disabled: s.saved <= 0, onclick: () => moneyModal(`Retirar de ${g.name}`, 0, 'Retirar',
        `Disponível na meta: ${$m(s.saved)}. O valor volta para o saldo.`, (v) => store.moveGoal(g.id, Math.min(v, s.saved), false, F.todayEd())) }, 'Retirar'))),
  card({ title: 'Estimativa' },
    row('Falta', $m(s.missing), { b: true }),
    g.deadlineDay != null ? row('Prazo', fmtDate(g.deadlineDay)) : null,
    s.requiredPerMonth != null ? row('Precisa guardar por mês', $m(s.requiredPerMonth)) : null,
    row('Você guardou em média (últimos 3 meses)', $m(s.avgPerMonth)),
    s.monthsToGo > 0 ? row('Meses até chegar no ritmo atual', String(s.monthsToGo)) : null,
    h('b', { class: s.onTrack === false ? 'neg' : 'ok' }, etaText(s)),
    h('span', { class: 'small muted' }, `Cálculo: falta ÷ média mensal dos últimos 3 meses${s.requiredPerMonth != null ? '. Necessário por mês = falta ÷ meses até o prazo.' : '.'}`)),
  card({ title: 'Histórico' },
    f.goalHistory(g.id).length ? f.goalHistory(g.id).map((t) => {
      const dep = t.kind === Kind.GOAL_DEPOSIT;
      return row(`${fmtDate(t.epochDay)} · ${t.description}`, `${dep ? '+ ' : '− '}${$m(t.value)}`, { cls: dep ? 'pos' : 'neg' });
    }) : h('span', { class: 'muted' }, 'Nenhum depósito ainda.')));
}

function GoalEdit(f, id) {
  const g = f.data.goals.find((x) => x.id === id);
  const name = textInput(g?.name, { placeholder: 'Ex.: Viagem' });
  const emoji = textInput(g?.emoji || '🎯', { maxlength: '4', style: 'width:72px;text-align:center' });
  const target = moneyInput(g?.target || 0);
  const hasDl = h('input', { type: 'checkbox', checked: g?.deadlineDay != null });
  const dl = dateInput(g?.deadlineDay ?? F.plusMonthsEd(F.todayEd(), 12));
  const dlField = field('Prazo', dl); dlField.style.display = hasDl.checked ? '' : 'none';
  hasDl.addEventListener('change', () => { dlField.style.display = hasDl.checked ? '' : 'none'; });
  const emojis = chips(['🎯', '✈️', '🏠', '🚗', '🛟', '🎓', '💍', '📱'].map((e) => ({ value: e, label: e })), g?.emoji || '🎯', (e) => { emoji.value = e; });
  const prio = chips([{ value: 1, label: 'Baixa' }, { value: 2, label: 'Média' }, { value: 3, label: 'Alta' }], g?.priority || 2);
  return screen({ title: g ? 'Editar meta' : 'Nova meta', backBtn: true },
    h('div', { style: 'display:flex;gap:8px;align-items:end' }, field('Ícone', emoji), h('div', { style: 'flex:1' }, field('Nome', name))),
    emojis.el, field('Quanto quer juntar', target),
    h('label', { class: 'check' }, hasDl, h('span', {}, 'Tem prazo')), dlField,
    h('span', { class: 'label' }, 'Prioridade'), prio.el,
    h('span', { class: 'small muted' }, 'Metas com prazo recebem primeiro. A prioridade decide como o restante é dividido entre as metas sem prazo.'),
    h('button', { class: 'btn', onclick: () => {
      const t = moneyVal(target);
      if (!name.value.trim()) return toast('Dê um nome à meta.');
      if (!(t > 0)) return toast('Informe o valor da meta.');
      store.saveGoal({ ...(g || { id: 0, createdDay: F.todayEd(), archived: false }), name: name.value.trim(), emoji: emoji.value.trim() || '🎯',
        target: t, deadlineDay: hasDl.checked ? F.isoToEd(dl.value) : null, priority: prio.get() });
      back();
    } }, 'Salvar'));
}

// =================================================================== M10 cartões
function statusLabel(f, inv) {
  return { PAID: 'Paga', PARTIAL: 'Paga em parte', UNPAID: 'Não paga' }[inv.status]
    || (inv.dueEpoch <= f.today ? 'Aguardando confirmação' : inv.closingEpoch >= f.today ? 'Aberta' : 'Fechada');
}

function Cards(f) {
  const cards = f.data.cards.filter((c) => !c.archived);
  return screen({ title: 'Cartões', tab: 'cards', fab: fabBtn('+ Cartão', () => go('cardEdit/0')) },
    cards.length ? null : empty('Cadastre seus cartões para o app saber em que fatura cada compra cai.'),
    cards.map((c) => {
      const inv = f.currentInvoice(c); const used = f.limitUsed(c);
      return card({ onclick: () => go(`card/${c.id}`) },
        h('h2', {}, `💳 ${c.name}`), h('span', { class: 'small muted' }, `Melhor dia de compra: ${c.bestDay} · Vencimento: dia ${c.dueDay}`),
        inv ? row(`Fatura atual (vence ${fmtShort(inv.dueEpoch)})`, $m(f.invoiceTotal(inv)), { b: true }) : row('Fatura atual', $m(0)),
        c.creditLimit ? [row('Limite usado', `${$m(used)} de ${$m(c.creditLimit)}`), bar(used / c.creditLimit)] : null);
    }));
}

function CardDetail(f, id) {
  const c = f.data.cards.find((x) => x.id === id); if (!c) { go('cards'); return h('div'); }
  const invs = f.invoicesOf(c.id);
  const open = invs.filter((i) => i.status === InvoiceStatus.OPEN); const closed = invs.filter((i) => i.status !== InvoiceStatus.OPEN).reverse();
  const invCard = (inv) => card({ onclick: () => go(`invoice/${inv.id}`) },
    row(`Vence ${fmtDate(inv.dueEpoch)}`, $m(inv.confirmedTotal ?? f.invoiceTotal(inv)), { b: true }),
    h('span', { class: 'small muted' }, `${statusLabel(f, inv)} · fecha ${fmtShort(inv.closingEpoch)} · ${f.invoiceItems(inv).length} item(ns)`));
  return screen({ title: `💳 ${c.name}`, backBtn: true, actions: [h('button', { class: 'icon-btn', onclick: () => go(`cardEdit/${c.id}`), 'aria-label': 'Editar' }, '✎')] },
    card({}, row('Melhor dia de compra', `dia ${c.bestDay}`), row('Fechamento', `dia ${c.bestDay > 1 ? c.bestDay - 1 : 'último do mês'} (véspera do melhor dia)`),
      row('Vencimento', `dia ${c.dueDay}`), c.creditLimit ? row('Limite usado', `${$m(f.limitUsed(c))} de ${$m(c.creditLimit)}`) : null),
    h('span', { class: 'label' }, 'Faturas abertas e futuras'),
    open.length ? open.map(invCard) : h('span', { class: 'muted' }, 'Nenhuma compra lançada neste cartão.'),
    closed.length ? [h('span', { class: 'label' }, 'Faturas anteriores'), closed.map(invCard)] : null);
}

function InvoiceView(f, id, autoConfirm) {
  const inv = f.data.invoices.find((x) => x.id === id); if (!inv) { go('cards'); return h('div'); }
  const c = f.card(inv.cardId);
  const items = f.invoiceItems(inv).sort((a, b) => b.epochDay - a.epochDay);
  if (autoConfirm && inv.status === InvoiceStatus.OPEN && c) setTimeout(() => confirmInvoice(f, inv, c), 0);
  return screen({ title: `Fatura ${c?.name || ''}`, backBtn: true },
    card({}, row('Vencimento', fmtDate(inv.dueEpoch)), row('Fechamento', fmtDate(inv.closingEpoch)), row('Situação', statusLabel(f, inv)),
      row('Total estimado', $m(f.invoiceTotal(inv)), { b: true }),
      inv.confirmedTotal != null ? row('Total confirmado', $m(inv.confirmedTotal)) : null,
      inv.paid != null ? row('Valor pago', $m(inv.paid)) : null,
      inv.status === InvoiceStatus.OPEN && c ? h('button', { class: 'btn', onclick: () => confirmInvoice(f, inv, c) }, 'Confirmar pagamento') : null),
    items.length ? h('div', { class: 'list' }, items.map((t) => txItem(f, t, () => editTx(f, t)))) : empty('Fatura sem itens.'));
}

/** US-39: "Hoje é o dia do pagamento..." */
function confirmInvoice(f, inv, c) {
  const est = f.invoiceTotal(inv);
  const total = moneyInput(est); const paid = moneyInput(est);
  const info = h('div', { class: 'small', style: 'display:flex;flex-direction:column;gap:4px' });
  const paidField = field('Valor total pago', paid); paidField.style.display = 'none';
  let outcome = 'PAID';
  const vals = () => {
    const t = moneyVal(total);
    const p = outcome === 'UNPAID' ? 0 : outcome === 'PAID' ? t : moneyVal(paid);
    return { t, p };
  };
  const upd = () => {
    const { t, p } = vals(); info.replaceChildren();
    if (t != null && t !== est) info.append(h('span', {}, `A diferença de ${$m(t - est)} vira um item "Não identificado" na fatura.`));
    if (t != null && p != null && p < t) info.append(h('span', { class: 'neg' }, `Ficam ${$m(t - p)} em aberto, que vão para a próxima fatura como dívida.`));
    if (p > 0) info.append(h('span', {}, `${$m(p)} sairão do seu saldo.`));
  };
  const out = chips([{ value: 'PAID', label: 'Total' }, { value: 'PARTIAL', label: 'Parte' }, { value: 'UNPAID', label: 'Não paguei' }], 'PAID',
    (v) => { outcome = v; paidField.style.display = v === 'PARTIAL' ? '' : 'none'; upd(); });
  total.addEventListener('input', upd); paid.addEventListener('input', upd);
  const isToday = inv.dueEpoch === f.today;
  modal(isToday ? 'Hoje é o dia do pagamento' : 'Confirmar fatura', h('div', { style: 'display:flex;flex-direction:column;gap:10px' },
    h('span', {}, `Cartão ${c.name}, vencimento ${fmtDate(inv.dueEpoch)}.`),
    h('b', {}, `Fatura estimada: ${$m(est)}`),
    field('Valor total da fatura', total),
    h('span', { class: 'label' }, 'Esta dívida foi paga?'), out.el, paidField, info), [
    { label: 'Depois', kind: 'secondary' },
    { label: 'Confirmar', onClick: () => {
      const { t, p } = vals();
      if (t == null || t < 0 || p == null || p < 0 || p > t) { toast('Confira os valores.'); return false; }
      store.confirmInvoice(inv.id, est, t, p, F.todayEd()); toast('Fatura confirmada.'); return true;
    } },
  ]);
  upd();
}

function CardEdit(f, id) {
  const c = f.data.cards.find((x) => x.id === id);
  const name = textInput(c?.name, { placeholder: 'Ex.: Nubank' });
  const best = dayInput(c?.bestDay); const due = dayInput(c?.dueDay);
  const limit = moneyInput(c?.creditLimit || 0);
  const preview = h('span', { class: 'hint' });
  const upd = () => {
    const b = Number(best.value); const d = Number(due.value);
    preview.textContent = b >= 1 && b <= 31 && d >= 1 && d <= 31
      ? `Uma compra feita hoje cai na fatura que vence em ${fmtDate(F.slots(F.todayEd(), b, d, 1)[0].due)}.` : '';
  };
  best.addEventListener('input', upd); due.addEventListener('input', upd); upd();
  return screen({ title: c ? 'Editar cartão' : 'Novo cartão', backBtn: true },
    field('Nome', name), h('div', { class: 'two' }, field('Melhor dia de compra', best), field('Dia do vencimento', due)),
    field('Limite (opcional)', limit), preview,
    h('span', { class: 'small muted' }, 'O fechamento é a véspera do melhor dia de compra. Compras a partir do melhor dia vão para a fatura seguinte.'),
    h('button', { class: 'btn', onclick: () => {
      const b = Number(best.value); const d = Number(due.value);
      if (!name.value.trim()) return toast('Dê um nome ao cartão.');
      if (!(b >= 1 && b <= 31 && d >= 1 && d <= 31)) return toast('Dias entre 1 e 31.');
      const lim = moneyVal(limit);
      store.saveCard({ ...(c || { id: 0, color: 0xFF6750A4, archived: false }), name: name.value.trim(), bestDay: b, dueDay: d, creditLimit: lim > 0 ? lim : null });
      back();
    } }, 'Salvar'),
    c ? h('button', { class: 'btn danger', onclick: () => { store.saveCard({ ...c, archived: true }); go('cards'); } }, 'Arquivar cartão') : null);
}

// =================================================================== M6 plano do mês
function Plan(f) {
  const cycle = f.cycle; const plan = f.planFor(cycle); const b = f.budget(cycle);
  const locked = plan?.status === PlanStatus.ACCEPTED;
  const goals = f.data.goals.filter((g) => !g.archived);
  const sugg = F.suggest(goals, (id) => f.goalSaved(id), b.savingsAmount, cycle.start);
  const inputs = {};
  const totalRow = h('div'); const warn = h('div');
  const updTotals = () => {
    const alloc = sugg.reduce((a, s) => a + (moneyVal(inputs[s.goal.id]) ?? 0), 0);
    const diff = b.savingsAmount - alloc;
    totalRow.replaceChildren(...[row('Total a guardar', $m(alloc), { b: true }),
      diff > 0 ? row('Fica no saldo', $m(diff)) : null, diff < 0 ? row('Acima da faixa de poupança', $m(-diff), { cls: 'warn' }) : null].filter(Boolean));
    warn.replaceChildren(alloc > f.balance ? h('span', { class: 'neg small' }, `Seu saldo disponível (${$m(f.balance)}) é menor que o total a guardar.`) : '');
    return alloc;
  };
  const ruleChips = h('div', { class: 'chips' },
    Rules.presets.map((r) => h('button', { class: `chip${b.rule === r ? ' on' : ''}`, disabled: locked, onclick: () => store.setRule(r, cycle) }, Rules.label(r))),
    h('button', { class: `chip${!Rules.presets.includes(b.rule) ? ' on' : ''}`, disabled: locked, onclick: () => ruleEditor(b.rule, cycle) }, 'Personalizada'));
  const due = f.invoicesDueIn(cycle).reduce((a, i) => a + f.invoiceTotal(i), 0);

  let suggestionCard;
  if (locked) suggestionCard = card({ title: 'Sugestão para as poupanças' }, h('b', {}, `Plano aceito: ${$m(plan.savingsTarget)} guardados neste mês.`),
    h('span', { class: 'small muted' }, 'Para guardar mais, use "Guardar" dentro de cada meta.'));
  else if (!goals.length) suggestionCard = card({ title: 'Sugestão para as poupanças' }, h('span', {}, 'Crie uma meta para receber sugestões.'),
    h('button', { class: 'btn secondary', onclick: () => go('goalEdit/0') }, 'Criar meta'));
  else {
    suggestionCard = card({ title: 'Sugestão para as poupanças' },
      sugg.length ? null : h('span', {}, 'Todas as metas já foram atingidas. 🎉'),
      sugg.map((s) => {
        const inp = moneyInput(s.amount); inputs[s.goal.id] = inp;
        const why = h('p', { class: 'small muted', style: 'display:none;margin:0' }, s.why);
        const adj = h('span', { class: 'small hint' });
        inp.addEventListener('input', () => { adj.textContent = moneyVal(inp) !== s.amount ? 'Ajustado por você' : ''; updTotals(); });
        return h('div', { style: 'display:flex;flex-direction:column;gap:6px;padding:6px 0;border-bottom:1px solid var(--line)' },
          h('div', { class: 'row', style: 'align-items:center' }, h('b', {}, `${s.goal.emoji} ${s.goal.name}`),
            h('button', { class: 'btn ghost', type: 'button', onclick: (e) => {
              const show = why.style.display === 'none'; why.style.display = show ? 'block' : 'none'; e.target.textContent = show ? 'Ocultar' : 'Por quê?';
            } }, 'Por quê?')),
          h('span', { class: 'small muted' }, `Sugerido: ${$m(s.amount)}`), inp, adj, why);
      }),
      totalRow, warn,
      h('div', { class: 'btns' },
        h('button', { class: 'btn secondary', onclick: () => { store.skipPlan(cycle, b.income, b.rule); go('home'); } }, 'Pular este mês'),
        h('button', { class: 'btn', onclick: () => {
          const alloc = Object.fromEntries(sugg.map((s) => [s.goal.id, moneyVal(inputs[s.goal.id]) ?? 0]));
          if (!Object.values(alloc).some((v) => v > 0)) return toast('Nada para guardar.');
          store.acceptPlan(cycle, b.income, b.rule, alloc, F.todayEd()); toast('Plano aceito!'); go('home');
        } }, 'Aceitar')),
      plan?.status === PlanStatus.SKIPPED ? h('span', { class: 'small muted' }, 'Você pulou este mês. Ainda pode aceitar o plano.') : null);
  }
  const view = screen({ title: 'Plano do mês', backBtn: true },
    h('span', { class: 'muted' }, `${fmtDate(cycle.start)} a ${fmtDate(cycle.end)}`),
    !plan ? card({ onclick: () => go('settings') }, h('span', {}, 'O salário deste mês ainda não foi registrado. Abaixo está uma prévia com a renda cadastrada.'),
      h('span', { class: 'hint' }, 'Registrar salário ›')) : null,
    card({ title: 'Regra de divisão' }, ruleChips,
      Rules.parse(b.rule).map((band) => row(`${band.name} (${band.percent}%)${band.savings ? ' · poupança' : ''}`, $m(Math.floor(b.income * band.percent / 100))))),
    card({ title: 'Quanto sobra para gastar' },
      row('Renda', $m(b.income)), row(`Para poupanças (${b.savingsPercent}%)`, `− ${$m(b.savingsAmount)}`),
      row('Despesas fixas', `− ${$m(b.fixed)}`), b.installments > 0 ? row('Parcelas de compras anteriores', `− ${$m(b.installments)}`) : null,
      row('Gasto livre no mês', $m(b.free), { b: true, cls: b.free < 0 ? 'neg' : '' }),
      row(`Por dia (${F.cycleDays(cycle)} dias)`, $m(b.free > 0 ? Math.floor(b.free / F.cycleDays(cycle)) : 0)),
      b.free < 0 ? h('span', { class: 'neg small' }, 'As fixas e parcelas passam da faixa de gastos. Considere uma regra com menos poupança, como 80/20.') : null,
      due > 0 ? h('span', { class: 'small muted' }, `Faturas de cartão que vencem até ${fmtShort(cycle.end)}: ${$m(due)} (compras já contadas nos meses em que foram feitas).`) : null),
    suggestionCard);
  if (!locked && goals.length) updTotals();
  return view;
}

function ruleEditor(current, cycle) {
  const bands = Rules.presets.includes(current) ? Rules.parse('Gastos:70;Lazer:10;Poupanças:20*') : Rules.parse(current);
  const wrap = h('div', { style: 'display:flex;flex-direction:column;gap:8px' });
  const msg = h('span', { class: 'small' });
  const draw = () => {
    const err = Rules.validate(bands);
    msg.textContent = err || 'Soma: 100% ✓'; msg.className = `small ${err ? 'neg' : 'ok'}`;
    wrap.replaceChildren(h('div', { style: 'display:flex;flex-direction:column;gap:8px' }, h('span', { class: 'small muted' }, 'De 2 a 4 faixas, somando 100%. Marque qual é a poupança.'),
      ...bands.map((b, i) => {
        const name = textInput(b.name); const pct = dayInput(String(b.percent), { style: 'width:64px' });
        name.addEventListener('input', () => { b.name = name.value; msg.textContent = Rules.validate(bands) || 'Soma: 100% ✓'; });
        pct.addEventListener('input', () => { b.percent = Number(pct.value) || 0; const e = Rules.validate(bands); msg.textContent = e || 'Soma: 100% ✓'; msg.className = `small ${e ? 'neg' : 'ok'}`; });
        return h('div', { style: 'display:flex;gap:6px;align-items:center' },
          h('input', { type: 'radio', name: 'sv', checked: b.savings, style: 'width:22px;height:22px;accent-color:var(--primary)',
            onchange: () => { bands.forEach((x, j) => { x.savings = j === i; }); draw(); } }),
          name, pct, h('span', {}, '%'),
          bands.length > 2 ? h('button', { class: 'icon-btn', type: 'button', onclick: () => { bands.splice(i, 1); draw(); } }, '✕') : null);
      }),
      bands.length < 4 ? h('button', { class: 'btn ghost', type: 'button', onclick: () => { bands.push({ name: 'Nova faixa', percent: 0, savings: false }); draw(); } }, '+ Adicionar faixa') : null,
      msg));
  };
  draw();
  modal('Regra personalizada', wrap, [
    { label: 'Cancelar', kind: 'secondary' },
    { label: 'Usar esta regra', onClick: () => { const e = Rules.validate(bands); if (e) { toast(e); return false; } store.setRule(Rules.serialize(bands), cycle); return true; } },
  ]);
}

// =================================================================== previsão dos próximos meses
const MONTH_NAMES = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho', 'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro'];
const monthName = (e) => { const [y, m] = F.ymd(e); return `${MONTH_NAMES[m - 1]} de ${y}`; };
let forecastMonths = 6; let forecastVariable = true;

function Forecast(f) {
  const fc = F.forecast(f, forecastMonths, { includeVariable: forecastVariable });
  // barras a partir da linha do zero: positivo sobe, negativo desce
  const maxPos = Math.max(0, ...fc.rows.map((r) => r.end)); const maxNeg = Math.max(0, ...fc.rows.map((r) => -r.end));
  const H = 120; const span = Math.max(1, maxPos + maxNeg);
  const upH = maxPos ? Math.max(24, Math.round(H * maxPos / span)) : 0; const downH = maxNeg ? Math.max(24, Math.round(H * maxNeg / span)) : 0;
  const chart = h('div', { style: 'display:flex;gap:6px;padding-top:18px' },
    fc.rows.map((r) => {
      const color = healthColor(r.level);
      const barUp = r.end > 0 ? Math.max(3, Math.round(upH * r.end / Math.max(1, maxPos))) : 0;
      const barDown = r.end < 0 ? Math.max(3, Math.round(downH * -r.end / Math.max(1, maxNeg))) : 0;
      const lbl = h('span', { style: `font-size:10px;font-weight:700;white-space:nowrap;color:${r.end < 0 ? 'var(--crit)' : 'var(--text)'}` }, compactMoney(r.end));
      return h('div', { style: 'flex:1;display:flex;flex-direction:column;align-items:center;min-width:0' },
        h('div', { style: `height:${upH + 14}px;display:flex;flex-direction:column;justify-content:flex-end;align-items:center;width:100%` },
          r.end >= 0 ? lbl : null,
          h('div', { style: `width:100%;max-width:40px;height:${barUp}px;border-radius:6px 6px 0 0;background:${color};opacity:${r.isCurrent ? 0.6 : 1}` })),
        h('div', { style: 'width:100%;height:1px;background:var(--muted)' }),
        h('div', { style: `height:${downH + (maxNeg ? 14 : 0)}px;display:flex;flex-direction:column;justify-content:flex-start;align-items:center;width:100%` },
          h('div', { style: `width:100%;max-width:40px;height:${barDown}px;border-radius:0 0 6px 6px;background:${color};opacity:${r.isCurrent ? 0.6 : 1}` }),
          r.end < 0 ? lbl : null),
        h('span', { class: 'small muted', style: 'margin-top:4px' }, MONTH_NAMES[F.ymd(r.from)[1] - 1].slice(0, 3)));
    }));
  const varBox = h('input', { type: 'checkbox', checked: forecastVariable });
  varBox.addEventListener('change', () => { forecastVariable = varBox.checked; render(); });
  const worst = fc.rows.find((r) => r.level === 'CRIT');
  return screen({ title: 'Previsão', backBtn: true },
    chips([{ value: 3, label: '3 meses' }, { value: 6, label: '6 meses' }, { value: 12, label: '12 meses' }], forecastMonths, (v) => { forecastMonths = v; render(); }).el,
    card({},
      h('span', { class: 'label' }, 'Saldo previsto no fim de cada mês'), chart,
      h('span', { class: worst ? 'neg' : 'ok', style: 'font-weight:600' }, worst
        ? `Atenção: em ${monthName(worst.from).toLowerCase()} o saldo previsto fica em ${$m(worst.end)}.`
        : `Saldo positivo em todos os meses. Fim de ${monthName(fc.rows.at(-1).from).toLowerCase()}: ${$m(fc.rows.at(-1).end)}.`),
      h('label', { class: 'check' }, varBox, h('span', { class: 'small' },
        fc.variableMonthly > 0 ? `Incluir gastos do dia a dia (~${$m(fc.variableMonthly)}/mês, ${fc.variableBasis})` : 'Incluir gastos do dia a dia (ainda sem histórico para estimar)'))),
    fc.rows.map((r) => {
      const details = h('div', { style: 'display:none;flex-direction:column;gap:4px;border-top:1px solid var(--line);padding-top:8px' },
        r.items.length ? [...r.items].sort((a, b) => b.value - a.value).map((x) => row(x.label, `${x.value > 0 ? '+ ' : '− '}${$m(Math.abs(x.value))}`, { cls: x.value > 0 ? 'pos' : '' }))
          : h('span', { class: 'small muted' }, 'Nada previsto.'));
      return card({ onclick: () => { details.style.display = details.style.display === 'none' ? 'flex' : 'none'; } },
        h('div', { class: 'row', style: 'align-items:center' }, h('h2', {}, `${monthName(r.from)}${r.isCurrent ? ' (restante)' : ''}`),
          h('span', { class: 'health small', style: `color:${healthColor(r.level)}` }, h('span', { class: 'dot', style: `background:${healthColor(r.level)}` }), healthName(r.level))),
        h('span', { class: 'small' }, r.reason),
        row(r.isCurrent ? 'Saldo hoje' : 'Saldo no início', $m(r.start)),
        row('Entra', `+ ${$m(r.inflow)}`, { cls: 'pos' }),
        row('Sai', `− ${$m(r.outflow)}`),
        row('Saldo no fim do mês', $m(r.end), { b: true, cls: r.end < 0 ? 'neg' : '' }),
        h('span', { class: 'small hint' }, 'Toque para ver os detalhes'),
        details);
    }),
    h('p', { class: 'small muted' }, 'Como é calculado: parte do saldo de hoje e soma o salário previsto e as entradas agendadas. Desconta as fixas não pagas, as faturas que vencem em cada mês (com as parcelas já lançadas), os gastos agendados, a estimativa do dia a dia e o valor para as metas pela sua regra de divisão. É uma previsão: compras novas no cartão e imprevistos mudam o resultado.'));
}
const compactMoney = (c) => { const v = c / 100; const a = Math.abs(v);
  const s = a >= 1000 ? `${(a / 1000).toFixed(a >= 10000 ? 0 : 1).replace('.', ',')} mil` : a.toFixed(0);
  return `${v < 0 ? '-' : ''}${s}`; };

// =================================================================== M3 fixas
function Fixed(f) {
  const list = f.fixedFor(f.cycle);
  const upcoming = f.data.fixed.filter((x) => x.active && x.startDay > f.cycle.end);
  return screen({ title: 'Despesas fixas', backBtn: true, fab: fabBtn('+ Fixa', () => editFixed(f, null), false) },
    card({}, row('Total de fixas no mês', $m(f.fixedCommitment(f.cycle)), { b: true }),
      row('Já pagas', $m(list.filter((s) => s.paidTx).reduce((a, s) => a + s.paidTx.value, 0))),
      row('A pagar', $m(list.filter((s) => !s.paidTx).reduce((a, s) => a + s.fixed.value, 0))),
      h('span', { class: 'small muted' }, 'A fixa só sai do saldo quando você confirma o pagamento.')),
    list.length ? null : empty('Nenhuma despesa fixa. Toque em "+ Fixa" para cadastrar aluguel, internet etc.'),
    list.map((s) => {
      const fx = s.fixed; const c = f.category(fx.categoryId);
      return card({},
        h('div', { class: 'row', style: 'cursor:pointer', onclick: () => editFixed(f, fx) },
          h('div', {}, h('b', {}, `${c?.emoji || '📌'} ${fx.name}`),
            h('div', { class: 'small muted' }, `Vence ${fmtShort(s.dueDate)}${fx.remaining != null ? ` · faltam ${fx.remaining} parcela(s)` : ''}`)),
          h('b', {}, $m(s.paidTx ? s.paidTx.value : fx.value))),
        s.paidTx
          ? h('div', { class: 'row', style: 'align-items:center' }, h('span', { class: 'ok' }, `✓ Paga em ${fmtShort(s.paidTx.epochDay)}`),
            h('button', { class: 'btn ghost', onclick: () => store.deleteTx(s.paidTx) }, 'Desfazer'))
          : h('button', { class: 'btn', onclick: () => moneyModal(`Pagar ${fx.name}`, fx.value, 'Confirmar pagamento',
            'Ajuste o valor se mudou neste mês (ex.: conta de luz).', (v) => store.payFixed(fx, v, s.dueDate, F.todayEd())) }, 'Marcar como paga'));
    }),
    upcoming.length ? [h('span', { class: 'label' }, 'Começam no próximo mês'),
      upcoming.map((fx) => card({ onclick: () => editFixed(f, fx) }, row(`${fx.name} · dia ${fx.dueDay}`, $m(fx.value))))] : null,
    h('div', { style: 'height:72px' }));
}

function editFixed(f, fx) {
  const name = textInput(fx?.name, { placeholder: 'Ex.: Aluguel' }); const val = moneyInput(fx?.value || 0);
  const day = dayInput(fx?.dueDay); const cat = categoryChips(f, fx?.categoryId);
  modal(fx ? 'Editar despesa fixa' : 'Nova despesa fixa', h('div', { style: 'display:flex;flex-direction:column;gap:10px' },
    field('Nome', name), field('Valor', val), field('Dia do vencimento', day), h('span', { class: 'label' }, 'Categoria'), cat.el,
    fx ? h('button', { class: 'btn danger', type: 'button', onclick: () => store.endFixed(fx) }, 'Encerrar esta despesa') : null), [
    { label: 'Cancelar', kind: 'secondary' },
    { label: 'Salvar', onClick: () => {
      const v = moneyVal(val); const d = Number(day.value);
      if (!name.value.trim() || !(v > 0) || !(d >= 1 && d <= 31)) { toast('Preencha nome, valor e dia (1 a 31).'); return false; }
      store.saveFixed({ ...(fx || { id: 0, active: true, remaining: null, startDay: f.cycle.start }), name: name.value.trim(), value: v, dueDay: d, categoryId: cat.get() });
      return true;
    } },
  ]);
}

// =================================================================== M4 categorias
const PALETTE = [0xFFE57373, 0xFF81C784, 0xFF64B5F6, 0xFFFFB74D, 0xFFBA68C8, 0xFF4DB6AC, 0xFFF06292, 0xFF4FC3F7, 0xFF9575CD, 0xFFAED581, 0xFF90A4AE, 0xFFA1887F];
function Categories(f) {
  return screen({ title: 'Categorias', backBtn: true, fab: fabBtn('+ Categoria', () => editCategory(f, null), false) },
    h('div', { class: 'list' }, f.data.categories.map((c) => h('div', { class: 'item', onclick: () => editCategory(f, c) },
      h('span', { class: 'em' }, c.emoji), h('div', { class: 'mid' }, h('div', { class: `t${c.archived ? ' muted' : ''}` }, c.archived ? `${c.name} (arquivada)` : c.name)),
      h('span', { class: 'dot', style: `background:${hex(c.color)};width:16px;height:16px;border-radius:8px` })))),
    h('div', { style: 'height:72px' }));
}
function editCategory(f, c) {
  const name = textInput(c?.name); const emoji = textInput(c?.emoji || '🏷️', { maxlength: '4', style: 'width:72px;text-align:center' });
  let color = c?.color ?? PALETTE[0];
  const colors = h('div', { class: 'chips' }, PALETTE.map((p) => {
    const b = h('button', { class: `chip${p === color ? ' on' : ''}`, type: 'button' }, h('span', { class: 'dot', style: `background:${hex(p)}` }));
    b.addEventListener('click', () => { color = p; [...colors.children].forEach((x) => x.classList.remove('on')); b.classList.add('on'); });
    return b;
  }));
  const arch = h('input', { type: 'checkbox', checked: c?.archived });
  modal(c ? 'Editar categoria' : 'Nova categoria', h('div', { style: 'display:flex;flex-direction:column;gap:10px' },
    h('div', { style: 'display:flex;gap:8px;align-items:end' }, field('Ícone', emoji), h('div', { style: 'flex:1' }, field('Nome', name))),
    colors, c ? h('label', { class: 'check' }, arch, h('span', {}, 'Arquivar')) : null), [
    { label: 'Cancelar', kind: 'secondary' },
    { label: 'Salvar', onClick: () => {
      if (!name.value.trim()) { toast('Dê um nome.'); return false; }
      store.saveCategory({ ...(c || { id: 0, sort: f.data.categories.length }), name: name.value.trim(), emoji: emoji.value.trim() || '🏷️', color, archived: arch.checked });
      return true;
    } },
  ]);
}

// =================================================================== M7 conferir saldo
function CheckBalance(f) {
  const real = moneyInput(0); const note = textInput('', { placeholder: 'Ex.: almoço e mercado' });
  const info = h('span', {}); const btn = h('button', { class: 'btn', disabled: true }, 'Atualizar saldo');
  real.addEventListener('input', () => {
    const r = moneyVal(real); const diff = r == null ? null : r - f.balance;
    btn.disabled = diff == null || diff === 0;
    info.className = diff < 0 ? 'neg' : 'ok';
    info.textContent = diff == null ? '' : diff < 0 ? `Diferença de ${$m(-diff)}. Vira um gasto "Não identificado" que você pode classificar depois.`
      : diff > 0 ? `Diferença de ${$m(diff)} a mais. Vira uma entrada de ajuste.` : 'Tudo certo: o saldo bate.';
  });
  btn.addEventListener('click', () => { store.checkBalance(moneyVal(real), f.balance, F.todayEd(), note.value.trim()); toast('Saldo atualizado.'); back(); });
  return screen({ title: 'Conferir saldo', backBtn: true },
    card({}, row('Saldo no Rubills', $m(f.balance), { b: true }),
      h('span', { class: 'small muted' }, `Não inclui o que está guardado nas metas (${$m(f.totalSaved)}).`)),
    field('Saldo que aparece no banco', real), field('Resumo do dia (opcional)', note), info, btn);
}

// =================================================================== Mais, configurações, backup, segurança
function More() {
  const items = [
    ['🔮', 'Previsão', 'forecast', 'Saúde financeira dos próximos meses'],
    ['📊', 'Plano do mês', 'plan', 'Regra de divisão e sugestão para as metas'],
    ['📌', 'Despesas fixas', 'fixed', 'Contas do mês, pagas e a pagar'],
    ['🔄', 'Conferir saldo', 'check', 'Corrigir o saldo com o valor do banco'],
    ['🏷️', 'Categorias', 'categories', 'Criar e editar setores de gasto'],
    ['💰', 'Salário', 'settings', 'Registrar o salário do mês, renda e dia útil'],
    ['🔒', 'Bloqueio com PIN', 'security', 'Pedir um PIN para abrir o app'],
    ['💾', 'Backup e exportação', 'backup', 'Salvar, restaurar e exportar CSV'],
  ];
  return screen({ title: 'Mais', tab: 'more' },
    h('div', { class: 'list' }, items.map(([e, t, r, s]) => h('div', { class: 'item', onclick: () => go(r) },
      h('span', { class: 'em' }, e), h('div', { class: 'mid' }, h('div', { class: 't' }, t), h('div', { class: 's' }, s)), h('span', { class: 'muted' }, '›')))),
    h('p', { class: 'small muted', style: 'text-align:center' }, 'Rubills web 1.5 · seus dados ficam só neste aparelho'));
}

function SettingsView(f) {
  const s = f.data.settings; const inc = moneyInput(s.monthlyIncome); const pay = paydayPicker(s.payday, s.paydayBusiness);
  const plan = f.planFor(f.cycle);
  const salaryTx = f.data.transactions.find((t) => t.tag === Tag.SALARY && t.competenceDay === f.cycle.start);
  let monthCard;
  if (plan && salaryTx) {
    monthCard = card({ title: 'Salário deste mês' }, row('Recebido', $m(salaryTx.value), { b: true }), row('Registrado em', fmtDate(salaryTx.epochDay)),
      h('span', { class: 'small muted' }, `Mês de ${fmtDate(f.cycle.start)} a ${fmtDate(f.cycle.end)}.`));
  } else {
    const got = moneyInput(s.monthlyIncome);
    monthCard = card({ title: 'Salário deste mês' },
      h('span', { class: 'small muted' }, `Mês de ${fmtDate(f.cycle.start)} a ${fmtDate(f.cycle.end)}. Quando o salário cair, registre aqui: ele entra no saldo e abre o plano do mês.`),
      field('Valor recebido', got),
      h('button', { class: 'btn', onclick: () => {
        const v = moneyVal(got); if (!(v > 0)) return toast('Informe o valor.');
        store.openMonth(f.cycle, v, F.todayEd()); toast('Salário registrado.'); go('plan');
      } }, 'Registrar salário recebido'));
  }
  return screen({ title: 'Salário', backBtn: true },
    monthCard,
    card({ title: 'Renda e dia do salário' },
      field('Renda mensal', inc), pay.el,
      h('span', { class: 'small muted' }, 'O mês do Rubills começa no dia em que o salário cai.'),
      h('button', { class: 'btn secondary', onclick: () => {
        const i = moneyVal(inc);
        if (!(i > 0) || !pay.valid()) return toast('Confira a renda e o dia do salário.');
        const p = pay.get();
        store.saveSettings({ monthlyIncome: i, payday: p.day, paydayBusiness: p.business }); toast('Salvo.');
      } }, 'Salvar')));
}

function download(name, text, type) {
  const blob = new Blob([text], { type }); const url = URL.createObjectURL(blob);
  const a = h('a', { href: url, download: name }); document.body.append(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
}
async function share(name, text, type) {
  const file = new File([text], name, { type });
  if (navigator.canShare?.({ files: [file] })) {
    try { await navigator.share({ files: [file], title: name }); return; } catch (e) { if (e.name === 'AbortError') return; }
  }
  download(name, text, type);
}

function BackupView() {
  const today = F.edToIso(F.todayEd());
  const fileIn = h('input', { type: 'file', accept: '.json,application/json', style: 'display:none' });
  fileIn.addEventListener('change', async () => {
    const file = fileIn.files[0]; if (!file) return;
    try {
      const b = Store.parseBackup(await file.text());
      confirmModal('Restaurar backup?', `Isso substitui todos os dados atuais por ${b.transactions.length} lançamentos, ${b.goals.length} metas e ${b.cards.length} cartões do arquivo.`,
        'Restaurar', () => { store.restore(b); toast('Backup restaurado.'); go('home'); });
    } catch (e) { toast(`Não foi possível ler: ${e.message}`); }
    fileIn.value = '';
  });
  return screen({ title: 'Backup e exportação', backBtn: true },
    card({}, h('span', {}, 'Seus dados ficam só neste aparelho, no navegador. Faça um backup de vez em quando e guarde no iCloud Drive.'),
      h('span', { class: 'small muted' }, 'O arquivo é o mesmo do app Android: dá para levar os dados de um para o outro.')),
    h('button', { class: 'btn', onclick: () => share(`rubills-backup-${today}.json`, store.toBackup(), 'application/json') }, 'Salvar backup (.json)'),
    h('button', { class: 'btn secondary', onclick: () => fileIn.click() }, 'Restaurar backup'), fileIn,
    h('button', { class: 'btn secondary', onclick: () => share(`rubills-extrato-${today}.csv`, store.toCsv(), 'text/csv') }, 'Exportar extrato (.csv)'),
    store.data.settings.onboarded ? h('button', { class: 'btn danger', onclick: () => confirmModal('Apagar todos os dados?',
      'Tudo o que está neste aparelho será apagado. Faça um backup antes. Não dá para desfazer.', 'Apagar tudo', () => { store.wipe(); go('home'); }) }, 'Apagar todos os dados') : null);
}

// ---------- PIN (bloqueio de abertura; os dados não são criptografados)
async function sha(text) {
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(`rubills:${text}`));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
}
function pinPad(onDone) {
  let pin = '';
  const dots = h('div', { class: 'pin-dots' }); const drawDots = () => dots.replaceChildren(...[0, 1, 2, 3].map((i) => h('i', { class: i < pin.length ? 'f' : '' })));
  drawDots();
  const pad = h('div', { class: 'keypad' }, ['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', '⌫'].map((k) => (k === '' ? h('span') : h('button', { type: 'button', onclick: () => {
    if (k === '⌫') pin = pin.slice(0, -1); else if (pin.length < 4) pin += k;
    drawDots();
    if (pin.length === 4) { const p = pin; pin = ''; setTimeout(() => { drawDots(); onDone(p); }, 120); }
  } }, k))));
  return h('div', {}, dots, pad);
}
function LockScreen() {
  const msg = h('p', { class: 'muted', style: 'text-align:center;margin:0' }, 'Digite seu PIN');
  return h('div', { class: 'center' }, h('p', { class: 'brand', style: 'text-align:center' }, 'Rubills'), msg,
    pinPad(async (p) => {
      if (await sha(p) === store.data.pinHash) { unlocked = true; sessionStorage.setItem('rubills.unlocked', '1'); render(); }
      else { msg.textContent = 'PIN incorreto. Tente de novo.'; msg.className = 'neg'; msg.style.textAlign = 'center'; }
    }),
    h('p', { class: 'small muted', style: 'text-align:center' }, 'Esqueceu? Sem o PIN, o jeito é apagar os dados do site nas configurações do Safari e restaurar um backup.'));
}
function Security() {
  const has = !!store.data.pinHash;
  const setPin = () => {
    let first = null;
    const title = h('p', { class: 'muted', style: 'text-align:center;margin:0' }, 'Escolha um PIN de 4 dígitos');
    const m = modal('Definir PIN', h('div', {}, title, pinPad(async (p) => {
      if (!first) { first = p; title.textContent = 'Digite de novo para confirmar'; return; }
      if (p !== first) { first = null; title.textContent = 'Não confere. Escolha de novo.'; return; }
      store.data.pinHash = await sha(p); unlocked = true; sessionStorage.setItem('rubills.unlocked', '1');
      m.close(); store.save(); toast('PIN ativado.');
    })), [{ label: 'Cancelar', kind: 'secondary' }]);
  };
  return screen({ title: 'Bloqueio com PIN', backBtn: true },
    card({}, h('span', {}, has ? 'O PIN está ativo. O app pede o PIN sempre que é aberto.' : 'Peça um PIN de 4 dígitos para abrir o Rubills.'),
      h('span', { class: 'small muted' }, 'O PIN impede que alguém com seu celular desbloqueado abra o app. Os dados continuam só neste aparelho.')),
    h('button', { class: 'btn', onclick: setPin }, has ? 'Trocar PIN' : 'Ativar PIN'),
    has ? h('button', { class: 'btn secondary', onclick: () => { store.data.pinHash = null; store.save(); toast('PIN removido.'); } }, 'Remover PIN') : null);
}

// ao voltar para o app depois de um tempo, pede o PIN de novo
document.addEventListener('visibilitychange', () => {
  if (document.hidden) { sessionStorage.setItem('rubills.hiddenAt', String(Date.now())); return; }
  const t = Number(sessionStorage.getItem('rubills.hiddenAt') || 0);
  if (store.data.pinHash && t && Date.now() - t > 60000) { unlocked = false; sessionStorage.removeItem('rubills.unlocked'); render(); }
});

render();
