// Local preview of the payment push. Nothing here touches Cloudflare, Firestore or FCM: fetch and
// crypto.subtle are stubbed, and the worker's own run() is imported unchanged.
//
//   node worker/test/pay-preview.mjs [path/to/older/index.js]
//
// The pay line is the app's, rebuilt exactly as PushService.java (1.60+) builds it: the app owns
// the notification text, the worker only supplies the fields it reads. With an older worker path
// the same bookings run through both files, so the change in what the phone shows is visible.
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const FS = 'https://firestore.googleapis.com/v1/projects/joe-sharm-travel-demo/databases/(default)/documents';
const s = (v) => ({ stringValue: String(v) });
const n = (v) => ({ integerValue: String(v) });
const pays = (list) => ({ arrayValue: { values: list.map((p) => ({ mapValue: { fields: p } })) } });

const BOOKINGS = [
  // Fawzi's real 66 USD payment (code HE9MYX, Super Safari, 16 Dec 9:58 PM), after a 55 USD first payment.
  { id: 'kR7dQ2mNpLxT4wZs9AbC', fields: { code: s('HE9MYX'), ts: n(100), status: s('confirmed'), uid: s('u1'),
      name: s('Abdeelatif Fawzi'), title: s('Super Safari'), lastPaymentTs: n(2000),
      payments: pays([{ amount: n(50), ts: n(1000), by: s('Joe Fun'), opId: s('op-1'), amountUsd: n(55) },
                      { amount: n(60), ts: n(2000), by: s('Joe Fun'), opId: s('op-2'), amountUsd: n(66) }]) } },
  // A 55 USD single payment.
  { id: 'fH2jK8nQ5rT1vW3xY6zA', fields: { code: s('XGC4GH'), ts: n(100), status: s('confirmed'), uid: s('u1'),
      name: s('Sam Martin'), title: s('Tiran Island boat trip'), lastPaymentTs: n(3000),
      payments: pays([{ amount: n(50), ts: n(3000), by: s('Joe Fun'), opId: s('op-3'), amountUsd: n(55) }]) } },
  // Old booking: euro only, no amountUsd, no opId (written before the app recorded dollars).
  { id: 'qW8eR4tY6uI2oP0aS3dF', fields: { code: s('OLD001'), ts: n(100), status: s('confirmed'), uid: s('u1'),
      name: s('Mia Wilson'), title: s('Ras Mohammed'), lastPaymentTs: n(4000),
      payments: pays([{ amount: n(50), ts: n(4000), by: s('Joe Fun') }]) } },
  // Old booking whose euro amount is not a round dollar figure, and with no code on the document.
  { id: 'zX1cV5bN7mQ3wE9rT2yU', fields: { ts: n(100), status: s('confirmed'), uid: s('u1'),
      name: s('Tom Volkov'), title: s('Bedouin dinner'), lastPaymentTs: n(5000),
      payments: pays([{ amount: n(45), ts: n(5000), by: s('Joe Fun') }]) } },
  // 5 USD typed at the desk, stored as 5 euro: the estimate would say 6, the real field says 5.
  { id: 'pL4kJ8hG6fD2sA0qW9eR', fields: { code: s('RND005'), ts: n(100), status: s('confirmed'), uid: s('u1'),
      name: s('Omar Adel'), title: s('Submarine'), lastPaymentTs: n(6000),
      payments: pays([{ amount: n(5), ts: n(6000), by: s('Joe Fun'), opId: s('op-5'), amountUsd: n(5) }]) } },
];

let sent = [];
const docOf = (id, fields) => ({ document: { name: `projects/joe-sharm-travel-demo/databases/(default)/documents/bookings/${id}`, fields } });
const ok = (obj) => ({ ok: true, status: 200, json: async () => obj, text: async () => JSON.stringify(obj) });
Object.defineProperty(globalThis, 'crypto', { configurable: true, writable: true,
  value: { subtle: { importKey: async () => ({}), sign: async () => new ArrayBuffer(16) } } });
globalThis.fetch = async (url, opts = {}) => {
  if (url === 'https://oauth2.googleapis.com/token') return ok({ access_token: 'tok', expires_in: 3600 });
  if (url.includes('messages:send')) { sent.push(JSON.parse(opts.body).message.data); return ok({ name: 'm' }); }
  if (url.startsWith(FS + ':runQuery')) {
    const q = JSON.parse(opts.body).structuredQuery;
    const col = q.from[0].collectionId, field = q.where.fieldFilter.field.fieldPath;
    if (col === 'bookings' && field === 'lastPaymentTs') return ok(BOOKINGS.map((b) => docOf(b.id, b.fields)));
    if (col === 'userTokens') return ok([{ document: { name: 'projects/joe-sharm-travel-demo/databases/(default)/documents/userTokens/tok1', fields: { token: s('DEVICE_TOKEN'), uid: s('u1') } } }]);
    return ok([]);
  }
  if (url.startsWith(FS + '/adminTokens')) return ok({ documents: [] });
  throw new Error('unexpected fetch ' + url);
};

// One run of one worker file, in a fresh KV, and the pushes it would send.
async function pushes(file) {
  const tmp = path.join(fs.mkdtempSync(path.join(os.tmpdir(), 'jsw-')), 'index.mjs');
  fs.copyFileSync(file, tmp);
  const mod = await import(tmp);
  const store = new Map();
  const STATE = { async get(k) { return store.has(k) ? store.get(k) : null; }, async put(k, v) { store.set(k, v); } };
  const t0 = Date.now() - 60000;
  store.set('last', JSON.stringify({ b: t0, r: t0, c: t0, p: t0, t: t0, m: t0, q: t0, v: t0 }));
  store.set('rinit', '1');
  sent = [];
  const res = await mod.run({ SA: JSON.stringify({ client_email: 'svc@joe-sharm.iam.gserviceaccount.com',
    private_key: '-----BEGIN PRIVATE KEY-----\nMIIB\n-----END PRIVATE KEY-----\n' }), STATE }, false, Date.now());
  return { res, out: sent.slice() };
}

// PushService.java (1.60+), "pay" branch: code · name · <usd> USD · trip.
// Title comes from the app's own string table (notif_pay_t = "Payment recorded"), not the payload.
function pushText(d) {
  const usd = !d.lastUsd ? (d.amount || '') : d.lastUsd;
  let out = '';
  if (d.code) out += d.code + ' \u00B7 ';
  if (d.name) out += d.name + ' \u00B7 ';
  out += usd + ' USD';
  if (d.trip) out += ' \u00B7 ' + d.trip;
  return out;
}
// 1.58 and older, which the worker cannot tell apart from 1.60+: paid / amount cur · trip.
function oldAppText(d) {
  return (d.paid || '') + ' / ' + (d.amount || '') + ' ' + (d.cur || 'EUR') + (d.trip ? ' \u00B7 ' + d.trip : '');
}
const payKey = (d) => (d.opId ? 'op:' + d.opId : 'ts:' + (d.ts || ''));
const nidKey = (d) => '3|' + d.id + '|' + payKey(d); // BookingEvents.PAYMENT = 3

const NEW = path.resolve(process.argv[2] || new URL('../src/index.js', import.meta.url).pathname);
const OLD = process.argv[3] ? path.resolve(process.argv[3]) : '';

const lines = [];
const say = (t = '') => { lines.push(t); console.log(t); };

say('NEW worker: ' + NEW);
const now = await pushes(NEW);
say('run() -> ' + JSON.stringify(now.res));
say('pushes: ' + now.out.length);

let old = null;
if (OLD) { old = await pushes(OLD); say('OLD worker: ' + OLD); say('run() -> ' + JSON.stringify(old.res)); }

for (const d of now.out) {
  const b = BOOKINGS.find((x) => x.id === d.id);
  const vals = b.fields.payments.arrayValue.values;
  const euroTotal = vals.reduce((a, v) => a + Number(v.mapValue.fields.amount.integerValue), 0);
  const last = vals[vals.length - 1].mapValue.fields;
  const realUsd = last.amountUsd ? Number(last.amountUsd.integerValue) : null;
  const inAppKey = '3|' + d.id + '|' + ((last.opId && last.opId.stringValue) ? 'op:' + last.opId.stringValue : 'ts:' + last.ts.integerValue);
  const oldPush = old && old.out.find((x) => x.id === d.id);
  say('');
  say('== ' + d.id + '  ' + b.fields.title.stringValue + '  (guest ' + b.fields.name.stringValue + ')');
  if (oldPush) {
    say('  before, payload : ' + JSON.stringify(oldPush));
    say('  before, on 1.60+ : ' + pushText(oldPush));
    say('  before, on 1.58- : ' + oldAppText(oldPush) + '   id ' + nidKey(oldPush));
  }
  say('  after,  payload : ' + JSON.stringify(d));
  say('  after,  on 1.60+ : ' + pushText(d));
  say('  after,  on 1.58- : ' + oldAppText(d) + '   id ' + nidKey(d));
  say('  checks: paid=' + d.paid + ' = euro total ' + euroTotal + ' -> ' + (Number(d.paid) === euroTotal ? 'ok' : 'MISMATCH')
    + ' | lastUsd=' + d.lastUsd + (realUsd === null ? ' (estimated: no amountUsd on this payment)' : ' = amountUsd ' + realUsd + ' -> ' + (Number(d.lastUsd) === realUsd ? 'ok' : 'MISMATCH'))
    + ' | id ' + nidKey(d) + ' = in-app listener ' + inAppKey + ' -> ' + (nidKey(d) === inAppKey ? 'ok' : 'MISMATCH'));
  const text = pushText(d);
  say('  text rules: no "$" ' + (!text.includes('$')) + ' | no emoji ' + (!/[\u{1F300}-\u{1FAFF}\u2600-\u27BF]/u.test(text))
    + ' | no time ' + (!/\d{1,2}:\d{2}/.test(text)) + ' | one language ' + (!/[\u0600-\u06FF]/.test(text)));
}
fs.writeFileSync(path.resolve('pay-preview-output.txt'), lines.join('\n') + '\n');
