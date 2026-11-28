// Testes das regras (node web/finance.test.js). Mesmos casos do FinanceTest.kt.
import assert from 'node:assert/strict';
import * as F from './finance.js';
const d = (s) => F.isoToEd(s);
const t = (name, fn) => { try { fn(); console.log('PASS', name); } catch (e) { console.log('FAIL', name, e.message); process.exitCode = 1; } };

t('money', () => {
  assert.equal(F.parseMoney('1.234,56'), 123456); assert.equal(F.parseMoney('3000'), 300000);
  assert.equal(F.parseMoney('3.000'), 300000); assert.equal(F.parseMoney('10.50'), 1050);
  assert.equal(F.parseMoney('R$ 10,5'), 1050); assert.equal(F.parseMoney('abc'), null);
  assert.equal(F.fmtMoney(123456), 'R$ 1.234,56'); assert.equal(F.fmtMoney(-5), '-R$ 0,05');
  assert.equal(F.fmtMoney(100000000), 'R$ 1.000.000,00');
});
t('invoiceSlotsMatchDoc', () => {
  let s = F.slots(d('2026-12-02'), 3, 10, 1)[0]; assert.equal(s.closing, d('2026-12-02')); assert.equal(s.due, d('2026-12-10'));
  s = F.slots(d('2026-12-03'), 3, 10, 1)[0]; assert.equal(s.closing, d('2027-01-02')); assert.equal(s.due, d('2027-01-10'));
  assert.deepEqual(F.slots(d('2026-11-27'), 3, 10, 3).map((x) => x.due), [d('2026-12-10'), d('2027-01-10'), d('2027-02-10')]);
  s = F.slots(d('2026-11-20'), 28, 5, 1)[0]; assert.equal(s.closing, d('2026-11-27')); assert.equal(s.due, d('2026-12-05'));
  s = F.slots(d('2026-02-15'), 1, 8, 1)[0]; assert.equal(s.closing, d('2026-02-28')); assert.equal(s.due, d('2026-03-08'));
  assert.deepEqual(F.split(100, 3), [34, 33, 33]);
});
t('cycles', () => {
  const c = F.cycleOf(d('2026-11-27'), 5); assert.equal(c.start, d('2026-11-05')); assert.equal(c.end, d('2026-12-04'));
  assert.equal(F.cycleOf(d('2026-11-03'), 5).start, d('2026-10-05'));
  const f = F.cycleOf(d('2026-03-01'), 31); assert.equal(f.start, d('2026-02-28')); assert.equal(f.end, d('2026-03-30'));
  assert.equal(F.dateInCycle(c, 1), d('2026-12-01')); assert.equal(F.dateInCycle(c, 10), d('2026-11-10'));
  assert.equal(F.cycleOf(d('2026-12-31'), 5).end, d('2027-01-04'));
});
t('rules', () => {
  assert.equal(F.Rules.savingsPercent('Gastos:70;Poupanças:30*'), 30);
  assert.equal(F.Rules.label(F.Rules.presets[1]), '50/30/20');
  assert.equal(F.Rules.validate(F.Rules.parse(F.Rules.presets[1])), null);
  assert.ok(F.Rules.validate(F.Rules.parse('A:70;B:80*;C:10')).includes('160'));
  assert.equal(F.Rules.serialize(F.Rules.parse(F.Rules.presets[1])), F.Rules.presets[1]);
});
t('suggestionMatchesDoc', () => {
  const start = d('2026-11-05');
  const viagem = { id: 1, name: 'Viagem', target: 500000, deadlineDay: d('2027-07-30'), priority: 2, createdDay: 0 };
  const reserva = { id: 2, name: 'Reserva', target: 1000000, deadlineDay: null, priority: 2, createdDay: 0 };
  const saved = { 1: 0, 2: 200000 };
  let s = F.suggest([viagem, reserva], (id) => saved[id] || 0, 90000, start);
  assert.equal(s.find((x) => x.goal.id === 1).amount, 62500); assert.equal(s.find((x) => x.goal.id === 2).amount, 27500);
  s = F.suggest([viagem, reserva], (id) => saved[id] || 0, 50000, start);
  assert.equal(s.reduce((a, x) => a + x.amount, 0), 50000); assert.equal(s.find((x) => x.goal.id === 2).amount, 0);
  const a = { id: 3, name: 'A', target: 10000, deadlineDay: null, priority: 3, createdDay: 0 };
  const b = { id: 4, name: 'B', target: 1000000, deadlineDay: null, priority: 1, createdDay: 0 };
  s = F.suggest([a, b], () => 0, 100000, start);
  assert.equal(s.find((x) => x.goal.id === 3).amount, 10000); assert.equal(s.find((x) => x.goal.id === 4).amount, 90000);
});
t('healthAndBalance', () => {
  const today = d('2026-11-14');
  const tx = (o) => ({ id: Math.random(), categoryId: null, description: '', cardId: null, invoiceId: null, groupId: null,
    installment: 0, installments: 0, fixedId: null, goalId: null, tag: '', ...o });
  const data = { settings: { onboarded: true, monthlyIncome: 300000, payday: 5, rule: 'Gastos:70;Poupanças:30*' },
    categories: [], fixed: [], goals: [], cards: [], invoices: [], plans: [],
    transactions: [
      tx({ kind: 'OPENING', value: 100000, epochDay: today, competenceDay: d('2026-11-05') }),
      tx({ kind: 'EXPENSE', value: 33000, epochDay: today, competenceDay: today }),
      tx({ kind: 'EXPENSE', value: 5000, epochDay: today, competenceDay: today, cardId: 1 }),
    ] };
  const f = new F.Finance(data, today);
  assert.equal(f.balance, 67000);
  const h = f.health(); assert.equal(h.free, 210000); assert.equal(h.spent, 38000); assert.equal(h.level, 'OK');
});
t('businessDaysAndMask', () => {
  assert.equal(F.easter(2026), d('2026-04-05')); assert.equal(F.easter(2027), d('2027-03-28'));
  assert.equal(F.nthBusinessDay(2026, 11, 5), d('2026-11-09')); // 02/11 Finados
  assert.equal(F.nthBusinessDay(2026, 12, 5), d('2026-12-07'));
  assert.equal(F.nthBusinessDay(2027, 1, 5), d('2027-01-08')); // 01/01 feriado
  assert.equal(F.nthBusinessDay(2027, 2, 6), d('2027-02-10')); // Carnaval 08 e 09/02
  assert.equal(F.isBusinessDay(d('2027-03-26')), false); // Sexta-feira Santa
  const c = F.cycleOf(d('2026-11-27'), { day: 5, business: true });
  assert.equal(c.start, d('2026-11-09')); assert.equal(c.end, d('2026-12-06'));
  assert.equal(F.cycleOf(d('2026-11-27'), { day: 5, business: false }).start, d('2026-11-05'));
  assert.equal(F.maskMoney('3277'), '32,77'); assert.equal(F.maskMoney('327755'), '3.277,55');
  assert.equal(F.maskMoney('1'), '0,01'); assert.equal(F.maskMoney(''), '');
  assert.equal(F.parseMoney(F.maskMoney('123456789')), 123456789);
});
t('scheduledIgnoredUntilConfirmed', () => {
  const today = d('2026-11-27');
  const base = { settings: { onboarded: true, monthlyIncome: 300000, payday: 5, paydayBusiness: true, rule: 'Gastos:70;Poupanças:30*' },
    categories: [], fixed: [], goals: [], cards: [], invoices: [], plans: [] };
  const mk = (o) => ({ id: 1, kind: 'EXPENSE', value: 5000, epochDay: d('2026-11-30'), competenceDay: d('2026-11-30'), categoryId: null,
    description: '', cardId: null, invoiceId: null, groupId: null, installment: 0, installments: 0, fixedId: null, goalId: null, tag: '', ...o });
  const f = new F.Finance({ ...base, transactions: [mk({ id: 1, kind: 'OPENING', value: 100000, epochDay: today, competenceDay: today }), mk({ id: 2, scheduled: true })] }, today);
  assert.equal(f.balance, 100000); assert.equal(f.health().spent, 0); assert.equal(f.scheduled.length, 1); assert.equal(f.scheduledDue.length, 0);
  assert.equal(new F.Finance({ ...base, transactions: [mk({ scheduled: true })] }, d('2026-11-30')).scheduledDue.length, 1);
});
t('periodSummary', () => {
  assert.deepEqual(F.monthRange(d('2026-11-27')), { from: d('2026-11-01'), to: d('2026-11-30') });
  assert.deepEqual(F.shiftRange(F.monthRange(d('2026-12-15')), 1), { from: d('2027-01-01'), to: d('2027-01-31') });
  assert.deepEqual(F.shiftRange(F.monthRange(d('2027-03-15')), -1), { from: d('2027-02-01'), to: d('2027-02-28') });
  assert.deepEqual(F.shiftRange({ from: d('2026-11-10'), to: d('2026-11-16') }, 1), { from: d('2026-11-17'), to: d('2026-11-23') });
  const mk = (o) => ({ categoryId: null, tag: '', competenceDay: d('2026-11-10'), ...o });
  const s = F.periodSummary([
    mk({ kind: 'INCOME', value: 300000 }), mk({ kind: 'OPENING', value: 50000 }),
    mk({ kind: 'EXPENSE', value: 100000, categoryId: 1 }), mk({ kind: 'EXPENSE', value: 5000, cardId: 1, categoryId: 2 }),
    mk({ kind: 'EXPENSE', value: 999, tag: 'DEBT' }), mk({ kind: 'CARD_PAYMENT', value: 5000 }),
    mk({ kind: 'GOAL_DEPOSIT', value: 20000 }), mk({ kind: 'EXPENSE', value: 7000, scheduled: true }),
    mk({ kind: 'EXPENSE', value: 1, competenceDay: d('2026-12-01') }),
  ], d('2026-11-01'), d('2026-11-30'));
  assert.equal(s.income, 300000); assert.equal(s.expense, 105000); assert.equal(s.balance, 195000);
  assert.equal(s.saved, 20000); assert.equal(s.scheduledExpense, 7000); assert.equal(s.expenseByCategory[0].categoryId, 1);
});
t('expectedSalaries', () => {
  const settings = { onboarded: true, monthlyIncome: 300000, payday: 5, paydayBusiness: true, rule: 'Gastos:70;Poupanças:30*' };
  const base = { settings, categories: [], fixed: [], goals: [], cards: [], invoices: [], plans: [] };
  const f0 = new F.Finance({ ...base, transactions: [] }, d('2026-11-27'));
  assert.deepEqual(f0.expectedSalaries(d('2026-11-01'), d('2026-11-30')), [{ date: d('2026-11-09'), value: 300000 }]);
  assert.equal(f0.expectedSalaries(d('2026-11-01'), d('2027-01-31')).length, 3);
  const sal = { id: 1, kind: 'INCOME', value: 310000, epochDay: d('2026-11-10'), competenceDay: d('2026-11-09'), tag: 'SALARY', categoryId: null };
  const f1 = new F.Finance({ ...base, transactions: [sal] }, d('2026-11-27'));
  assert.equal(f1.expectedSalaries(d('2026-11-01'), d('2026-11-30')).length, 0);
});
t('forecast', () => {
  const today = d('2026-11-27');
  const settings = { onboarded: true, monthlyIncome: 300000, payday: 5, paydayBusiness: true, rule: 'Gastos:70;Poupanças:30*' };
  const tx = (o) => ({ categoryId: null, description: '', cardId: null, invoiceId: null, groupId: null, installment: 0, installments: 0, fixedId: null, goalId: null, tag: '', ...o });
  const data = { settings, categories: [], goals: [], plans: [],
    cards: [{ id: 9, name: 'Nu', bestDay: 3, dueDay: 10 }],
    invoices: [{ id: 50, cardId: 9, closingEpoch: d('2026-12-02'), dueEpoch: d('2026-12-10'), status: 'OPEN' }],
    fixed: [{ id: 7, name: 'Aluguel', value: 120000, dueDay: 10, active: true, remaining: null, startDay: d('2026-11-09') },
            { id: 8, name: 'Geladeira (parcelado)', value: 10000, dueDay: 15, active: true, remaining: 2, startDay: d('2026-12-07') }],
    transactions: [
      tx({ id: 1, kind: 'OPENING', value: 100000, epochDay: today, competenceDay: today }),
      tx({ id: 2, kind: 'INCOME', value: 300000, epochDay: d('2026-11-09'), competenceDay: d('2026-11-09'), tag: 'SALARY' }),
      tx({ id: 3, kind: 'EXPENSE', value: 120000, epochDay: d('2026-11-10'), competenceDay: d('2026-11-10'), fixedId: 7 }),
      tx({ id: 4, kind: 'EXPENSE', value: 60000, epochDay: d('2026-10-15'), competenceDay: d('2026-10-15') }),
      tx({ id: 5, kind: 'EXPENSE', value: 50000, epochDay: d('2026-11-20'), competenceDay: d('2026-11-20'), cardId: 9, invoiceId: 50 }),
    ] };
  const f = new F.Finance(data, today);
  const fc = F.forecast(f, 4);
  assert.equal(fc.variableMonthly, 60000); // só outubro tem gasto do dia a dia
  const [nov, dez, jan, fev] = fc.rows;
  assert.equal(nov.start, f.balance);
  assert.ok(!nov.items.some((x) => x.type === 'fixed')); // aluguel de novembro já pago
  assert.equal(nov.items.find((x) => x.type === 'variable').value, -Math.round(60000 * 4 / 30));
  assert.ok(dez.items.some((x) => x.type === 'salary' && x.value === 300000));
  assert.ok(dez.items.some((x) => x.type === 'card' && x.value === -50000));
  assert.equal(dez.items.find((x) => x.type === 'savings').value, -90000);
  assert.equal(dez.items.filter((x) => x.type === 'fixed').length, 2);
  assert.equal(jan.items.filter((x) => x.type === 'fixed').length, 2);
  assert.equal(fev.items.filter((x) => x.type === 'fixed').length, 1); // parcelado acabou
  assert.equal(dez.end, dez.start + 300000 - 50000 - 120000 - 10000 - 60000 - 90000);
  assert.equal(fev.start, jan.end);
});
