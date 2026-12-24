// Joe Sharm Travel: closed-app push. Runs every minute on Cloudflare's free plan.
// Reads new bookings, reviews, cancellations, payments and trip edits from Firestore and sends
// an FCM data message. Admin events go to adminTokens; a tourist's own events go to their
// userTokens only. The service account key lives only in the SA secret.
const PROJECT = 'joe-sharm-travel-demo';
// The one currency pair this app has. FX is the same fixed rate as rateOf() in the app
// (Store.java): euro on the ledger, dollar on every screen and every notification. Change it
// in both places or a payment shows two different numbers. CUR is the code the app prints
// after the number ("55 USD"), never a symbol: "$" is ambiguous in Egypt.
const FX = 1.1;
const CUR = 'USD';
const FS = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents`;
let cached = { token: '', exp: 0 };
// Dedupe state kept in ONE KV value ("sent") so a run costs 1 read + 1 write
// instead of two subrequests per event per device (free plan caps at 50).
let seen = {}, seenDirty = false, aCache = {};
// Free plan allows 50 subrequests per invocation. Count them and stop before the cap,
// because a run that dies halfway is what re-sent notifications.
let sreq = 0;
const SREQ_MAX = 45, SREQ_SOFT = 30;
async function f2(url, opts) { sreq++; return globalThis.fetch(url, opts); }
function seenAt(k) { const e = seen[k]; return e ? e > Date.now() : false; }
function markSeen(k, ttlSec) {
  seen[k] = Date.now() + (ttlSec || 2592000) * 1000;
  seenDirty = true;
}

const b64u = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const enc = (s) => new TextEncoder().encode(s);

async function accessToken(sa) {
  if (cached.token && Date.now() < cached.exp) return cached.token;
  const now = Math.floor(Date.now() / 1000);
  const head = b64u(enc(JSON.stringify({ alg: 'RS256', typ: 'JWT' })));
  const claim = b64u(enc(JSON.stringify({ iss: sa.client_email, scope: 'https://www.googleapis.com/auth/cloud-platform', aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3000 })));
  const pem = sa.private_key.replace(/-----[A-Z ]+-----/g, '').replace(/\s+/g, '');
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey('pkcs8', der, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const sig = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, enc(head + '.' + claim));
  const r = await f2('https://oauth2.googleapis.com/token', {
    method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: 'grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=' + head + '.' + claim + '.' + b64u(sig) });
  if (!r.ok) throw new Error('token ' + r.status);
  const j = await r.json();
  cached = { token: j.access_token, exp: Date.now() + (j.expires_in - 300) * 1000 };
  return cached.token;
}

async function query(tok, collection, field, after) {
  const body = { structuredQuery: { from: [{ collectionId: collection }],
    where: { fieldFilter: { field: { fieldPath: field }, op: 'GREATER_THAN', value: { integerValue: String(after) } } },
    orderBy: [{ field: { fieldPath: field }, direction: 'ASCENDING' }], limit: 50 } };
  const r = await f2(FS + ':runQuery', { method: 'POST', headers: { authorization: 'Bearer ' + tok, 'content-type': 'application/json' }, body: JSON.stringify(body) });
  if (!r.ok) throw new Error('query ' + collection + ' ' + r.status);
  return (await r.json()).filter((x) => x.document).map((x) => x.document);
}
async function queryEq(tok, collection, field, value, limit) {
  const body = { structuredQuery: { from: [{ collectionId: collection }],
    where: { fieldFilter: { field: { fieldPath: field }, op: 'EQUAL', value: { stringValue: value } } }, limit: limit || 20 } };
  const r = await f2(FS + ':runQuery', { method: 'POST', headers: { authorization: 'Bearer ' + tok, 'content-type': 'application/json' }, body: JSON.stringify(body) });
  if (!r.ok) throw new Error('query ' + collection + ' ' + r.status);
  return (await r.json()).filter((x) => x.document).map((x) => x.document);
}
// Token documents keep their id, so a dead token can be deleted by name later.
const docPath = (name) => String(name).split('/documents/')[1] || '';
const docId = (name) => docPath(name).split('/').pop();
const tokenOf = (d) => (d.fields && d.fields.token && d.fields.token.stringValue) || '';

// Three installs per account is what a person actually uses. Every reinstal during testing left
// another live token behind, so one account held 147 of them: each got its own push, the run's
// budget was spent on the same phones, and a new device was never reached at all.
const PER_UID_CAP = 3;
function tsOf(d) {
  const v = d && d.fields && d.fields.ts;
  if (!v) return 0;
  return Number(v.integerValue != null ? v.integerValue : v.doubleValue || 0) || 0;
}
// Newest first, three kept, the rest left in the database untouched.
function capPerUid(list) {
  const byUid = new Map();
  for (const t of list) {
    const uid = String(t.id || '').split('_')[0];
    if (!byUid.has(uid)) byUid.set(uid, []);
    byUid.get(uid).push(t);
  }
  const out = [];
  for (const arr of byUid.values()) {
    arr.sort((a, b) => (b.ts || 0) - (a.ts || 0));
    out.push(...arr.slice(0, PER_UID_CAP));
  }
  return out;
}
async function tokensFor(tok, uid) {
  // Every registration for this account, not the first twenty of them: picking the newest three
  // out of an unordered page is not the same as the newest three. 300 is far above any account
  // (the worst one today holds 147), and the sort below is what decides.
  const docs = await queryEq(tok, 'userTokens', 'uid', uid, 300);
  const list = docs.filter((d) => tokenOf(d) && tsOf(d) > 0)
    .map((d) => ({ id: docId(d.name), name: d.name, token: tokenOf(d), ts: tsOf(d) }));
  list.sort((a, b) => b.ts - a.ts);
  return list.slice(0, PER_UID_CAP);
}
// Every admin device, not just the first page: pageSize alone left 94 of 144 tokens unread, so
// those phones never received a push at all.
async function allTokens(tok) {
  const out = [];
  let pageToken = '';
  for (let page = 0; page < 40; page++) {
    const url = FS + '/adminTokens?pageSize=100' + (pageToken ? '&pageToken=' + encodeURIComponent(pageToken) : '');
    const r = await f2(url, { headers: { authorization: 'Bearer ' + tok } });
    if (!r.ok) throw new Error('tokens ' + r.status);
    const j = await r.json();
    for (const d of j.documents || []) {
      // A document with no ts was never a registration from this build: it is not a device.
      if (tokenOf(d) && tsOf(d) > 0) out.push({ id: docId(d.name), name: d.name, token: tokenOf(d), ts: tsOf(d) });
    }
    pageToken = j.nextPageToken || '';
    if (!pageToken) break;
  }
  return capPerUid(out);
}

// Token ids are "<uid>_<deviceKey>", so the device part is the device itself: one event reaches
// one phone once, however many tokens that phone ever registered.
function deviceOf(id) {
  const s = String(id || '');
  const i = s.indexOf('_');
  return i >= 0 ? s.slice(i + 1) : s;
}

// A token document that can never receive a push again is deleted, not just skipped.
async function dropToken(tok, docName) {
  const p = docPath(docName);
  if (!p) return false;
  const r = await f2(FS + '/' + p, { method: 'DELETE', headers: { authorization: 'Bearer ' + tok } });
  return r.ok;
}

// adminTokens document ids are "<uid>_<hash>"; that uid must still exist in admins/.
let adminCache = {};
async function isAdmin(tok, uid) {
  if (uid in adminCache) return adminCache[uid];
  const r = await f2(FS + '/admins/' + uid, { headers: { authorization: 'Bearer ' + tok } });
  adminCache[uid] = r.ok;
  return r.ok;
}
const sv = (f, k) => (f[k] && (f[k].stringValue ?? f[k].integerValue)) ?? '';
const idOf = (doc) => doc.name.split('/').pop();
const lastPay = (f) => { try {
  const v = f.payments.arrayValue.values || []; let best = 0, amt = 0, usd = 0, op = '';
  for (const p of v) {
    const m = p.mapValue.fields; const ts = Number(m.ts.integerValue);
    if (ts >= best) {
      best = ts; amt = Number(m.amount.integerValue);
      // amountUsd is the dollar the guest actually handed over. Payments recorded before the app
      // started writing it carry euro only, so those fall back to the fixed-rate conversion.
      usd = m.amountUsd ? Number(m.amountUsd.integerValue) : 0;
      op = m.opId ? String(m.opId.stringValue || '') : '';
    }
  }
  return { ts: best, amount: amt, usd: usd, opId: op };
} catch (e) { return { ts: 0, amount: 0, usd: 0, opId: '' }; } };
const paidOf = (f) => { try { return (f.payments.arrayValue.values || []).reduce((a, v) => a + Number(v.mapValue.fields.amount.integerValue), 0); } catch (e) { return 0; } };
// The same sum in dollars, converted per payment and then added: rounding the total instead
// loses a dollar on two 5 dollar instalments (2 x round(4.55 x 1.1) = 10, not round(9.1 x 1.1) = 10).
const paidUsdOf = (f) => { try { return (f.payments.arrayValue.values || []).reduce((a, v) => {
  const m = v.mapValue.fields; const usd = m.amountUsd ? Number(m.amountUsd.integerValue) : 0;
  return a + (usd > 0 ? usd : Math.round(Number(m.amount.integerValue) * FX)); }, 0); } catch (e) { return 0; } };

// The last FCM rejection, so a refused push is visible in the KV `err` key instead of vanishing.
let fcmErr = '';

async function send(tok, token, data) {
  const r = await f2(`https://fcm.googleapis.com/v1/projects/${PROJECT}/messages:send`, {
    method: 'POST', headers: { authorization: 'Bearer ' + tok, 'content-type': 'application/json' },
    body: JSON.stringify({ message: { token, data, android: { priority: 'HIGH', ttl: '3600s' } } }) });
  if (r.status === 200) { fcmErr = ''; return { status: 200, unregistered: false }; }
  let body = '';
  try { body = (await r.text()).slice(0, 240).replace(/\s+/g, ' '); } catch (_) {}
  fcmErr = 'fcm ' + r.status + ' type=' + ((data && data.type) || '?') + ' ' + body;
  // 404 UNREGISTERED means the app was uninstalled or the token was replaced: it never comes back.
  return { status: r.status, unregistered: r.status === 404 && /UNREGISTERED|not been registered|Requested entity was not found/i.test(body) };
}

export async function run(env, dry, scheduledTime) {
  adminCache = {};
  const sa = JSON.parse(env.SA);
  const tok = await accessToken(sa);
  const now = Date.now();
  sreq = 0;
  let capped = false;
  let st = null;
  if (env.STATE) {
    st = JSON.parse((await env.STATE.get('last')) || 'null');
    if (!st) { await env.STATE.put('last', JSON.stringify({ b: now, r: now, c: now, p: now, t: now, m: now, q: now, v: now, w: now, s2: now, d2: now })); return { init: true }; }
  } else {
    // No KV bound yet: cover the last minute before this run, so a normal cron run never misses a write.
    const base = Number(scheduledTime) || now;
    st = { b: base - 60000, r: base - 60000, c: base - 60000, p: base - 60000, t: base - 60000, m: base - 60000, q: base - 60000, v: base - 60000, w: base - 60000, s2: base - 60000, d2: base - 60000 };
  }
  let { b, r, c, p, t, m, q, v, w, s2, d2 } = st;
  if (b == null) b = now; if (r == null) r = now; if (c == null) c = now;
  if (p == null) p = now; if (t == null) t = now;
  if (m == null) m = now; if (q == null) q = now; if (v == null) v = now; if (w == null) w = now;
  // The refund has two separate states and each carries its own watermark, so "an amount was
  // decided" and "the money was sent" are two independent flags, never one.
  if (s2 == null) s2 = now; if (d2 == null) d2 = now;

  const admin = [];     // events for every admin device
  const personal = [];  // {uid, data} for one tourist
  const sold = [];      // departures a booking may have filled

  for (const d of await query(tok, 'bookings', 'ts', b)) {
    const f = d.fields; b = Math.max(b, Number(sv(f, 'ts')));
    if (sv(f, 'status') !== 'confirmed') continue;
    admin.push({ k: 'b:' + idOf(d), data: { type: 'booking', id: idOf(d), name: sv(f, 'name'), trip: sv(f, 'title'), seats: String(sv(f, 'seats')) } });
    sold.push({ tripId: sv(f, 'tripId'), date: sv(f, 'date'), title: sv(f, 'title') });
  }
  for (const d of await query(tok, 'bookings', 'cancelledAt', c)) {
    const f = d.fields; c = Math.max(c, Number(sv(f, 'cancelledAt')));
    const uid = sv(f, 'uid'), by = sv(f, 'cancelledBy');
    if (by && by === uid) {
      // The tourist cancelled: the admin needs to know, the tourist already knows.
      admin.push({ k: 'c:' + idOf(d), data: { type: 'cancel', id: idOf(d), name: sv(f, 'name'), trip: sv(f, 'title'), code: sv(f, 'code'), paid: String(paidOf(f)), paidUsd: String(paidUsdOf(f)), cur: CUR } });
    } else if (uid) {
      // The admin cancelled it: tell the tourist whose booking it was.
      personal.push({ uid, k: 'cy:' + idOf(d), data: { type: 'cancel_you', id: idOf(d), trip: sv(f, 'title'), date: sv(f, 'date'), code: sv(f, 'code'), paid: String(paidOf(f)), paidUsd: String(paidUsdOf(f)), cur: CUR } });
    }
  }
  for (const d of await query(tok, 'bookings', 'lastPaymentTs', p)) {
    const f = d.fields; p = Math.max(p, Number(sv(f, 'lastPaymentTs')));
    const uid = sv(f, 'uid'); if (!uid) continue;
    const lp = lastPay(f);
    personal.push({ uid, k: 'p:' + idOf(d) + ':' + lp.ts, data: {
      type: 'pay', id: idOf(d), trip: sv(f, 'title'), code: sv(f, 'code'), name: sv(f, 'name'),
      // Legacy fields: same names, same units, same numbers as before, so an app that has not
      // updated reads exactly what it read yesterday and never shows a changed figure.
      paid: String(Math.round(paidOf(f) * FX)), amount: String(Math.round(lp.amount * FX)), cur: CUR,
      // Display fields: the real dollars, the payment identity, and its timestamp.
      paidUsd: String(paidUsdOf(f)),
      lastUsd: String(lp.usd > 0 ? lp.usd : Math.round(lp.amount * FX)),
      opId: lp.opId, ts: String(lp.ts) } });
  }
  // A new answer in a support thread: the admin stamps support/{uid}.adminTs when they reply,
  // so one cheap query finds every fresh reply without reading whole threads.
  for (const d of await query(tok, 'support', 'adminTs', m)) {
    const f = d.fields; m = Math.max(m, Number(sv(f, 'adminTs')));
    const uid = idOf(d);
    const text = String(sv(f, 'adminText') || '');
    if (!uid || !text) continue;
    personal.push({ uid, k: 'ch:' + uid + ':' + sv(f, 'adminTs'),
      data: { type: 'chat_reply', id: uid, text: text.slice(0, 120), when: String(sv(f, 'adminTs')) } });
  }
  // A new message from a tourist: the app stamps support/{uid}.userTs on the thread head when
  // the tourist writes, so the desk hears about a thread it has not opened.
  for (const d of await query(tok, 'support', 'userTs', w)) {
    const f = d.fields; w = Math.max(w, Number(sv(f, 'userTs')));
    const uid = idOf(d);
    if (!uid) continue;
    admin.push({ k: 'sn:' + uid + ':' + sv(f, 'userTs'),
      data: { type: 'support_new', id: uid, name: String(sv(f, 'userName') || '') } });
  }
  // The pickup point on a booking changed after the tourist booked it.
  for (const d of await query(tok, 'bookings', 'pickupTs', q)) {
    const f = d.fields; q = Math.max(q, Number(sv(f, 'pickupTs')));
    const uid = sv(f, 'uid'); if (!uid) continue;
    if (sv(f, 'status') !== 'confirmed') continue;
    personal.push({ uid, k: 'pk:' + idOf(d) + ':' + sv(f, 'pickupTs'),
      data: { type: 'pickup', id: idOf(d), trip: sv(f, 'title'), pickup: sv(f, 'pickup'), when: String(sv(f, 'pickupTs')) } });
  }
  // A refund decision the desk recorded: an amount, or a decision that nothing is owed. The guest
  // gets this whether or not they had the app open, and zero has its own wording.
  for (const d of await query(tok, 'bookings', 'refundSetAt', s2)) {
    const f = d.fields; s2 = Math.max(s2, Number(sv(f, 'refundSetAt')));
    const uid = sv(f, 'uid'); if (!uid) continue;
    const amount = Number(sv(f, 'refundAmount') || 0);
    const when = String(sv(f, 'refundSetAt'));
    personal.push({ uid, k: (amount > 0 ? 'rs:' : 'rn:') + idOf(d) + ':' + when,
      data: { type: amount > 0 ? 'refund_set' : 'refund_none', id: idOf(d),
              code: sv(f, 'code'), trip: sv(f, 'title'), amount: String(amount), cur: CUR, when } });
  }
  // The refund actually went out: its own state, its own flag, with the date it was sent.
  for (const d of await query(tok, 'bookings', 'refundedAt', d2)) {
    const f = d.fields; d2 = Math.max(d2, Number(sv(f, 'refundedAt')));
    const uid = sv(f, 'uid'); if (!uid) continue;
    const when = String(sv(f, 'refundedAt'));
    let sent = '';
    try { sent = new Date(Number(when)).toISOString().slice(0, 10); } catch (_) { sent = ''; }
    personal.push({ uid, k: 'rd:' + idOf(d) + ':' + when,
      data: { type: 'refund_done', id: idOf(d), code: sv(f, 'code'), trip: sv(f, 'title'),
              amount: String(Number(sv(f, 'refundAmount') || 0)), cur: CUR, date: sent, when } });
  }
  // The booking was moved to another departure: its date and time are new.
  for (const d of await query(tok, 'bookings', 'movedAt', v)) {
    const f = d.fields; v = Math.max(v, Number(sv(f, 'movedAt')));
    const uid = sv(f, 'uid'); if (!uid) continue;
    if (sv(f, 'status') !== 'confirmed') continue;
    personal.push({ uid, k: 'mv:' + idOf(d) + ':' + sv(f, 'movedAt'),
      data: { type: 'trip_time', id: idOf(d), trip: sv(f, 'title'), date: sv(f, 'date'), when: String(sv(f, 'movedAt')) } });
  }
  for (const d of await query(tok, 'trips', 'updatedAt', t)) {
    const f = d.fields; t = Math.max(t, Number(sv(f, 'updatedAt')));
    const changed = sv(f, 'changed'); if (!changed) continue;
    const tripId = idOf(d), title = sv(f, 'tEn') || sv(f, 'title'), when = String(sv(f, 'updatedAt'));
    for (const bk of await queryEq(tok, 'bookings', 'tripId', tripId)) {
      const bf = bk.fields;
      if (sv(bf, 'status') !== 'confirmed') continue;
      const uid = sv(bf, 'uid'); if (!uid) continue;
      personal.push({ uid, k: 'tc:' + tripId + ':' + when, data: { type: 'trip_change', id: tripId, trip: title, fields: changed, when } });
    }
  }
  // Reviews. The first run after this shipped starts the review watermark at "now" so the
  // reviews already in the database are not pushed as a burst of old notifications.
  if (env.STATE && !(await env.STATE.get('rinit'))) { r = now; await env.STATE.put('rinit', '1'); }
  for (const d of await query(tok, 'reviews', 'ts', r)) {
    if (sreq >= SREQ_SOFT) { capped = true; break; }
    const f = d.fields; r = Math.max(r, Number(sv(f, 'ts')));
    const tripId = sv(f, 'tripId');
    let title = tripId;
    if (tripId) {
      try {
        const rr = await f2(FS + '/trips/' + tripId, { headers: { authorization: 'Bearer ' + tok } });
        if (rr.ok) { const td = await rr.json(); title = sv(td.fields, 'tEn') || sv(td.fields, 'title') || tripId; }
      } catch (_) {}
    }
    admin.push({ k: 'r:' + idOf(d), data: { type: 'review', id: idOf(d), name: sv(f, 'name'), rating: String(sv(f, 'rating')), trip: title } });
  }

  // A departure that just took its last seat. One read per new booking, and one push per departure.
  seen = {}; seenDirty = false; aCache = {};
  if (env.STATE) {
    try { seen = JSON.parse((await env.STATE.get('sent')) || '{}') || {}; } catch (_) { seen = {}; }
    const nowMs = Date.now();
    for (const k of Object.keys(seen)) { if (!seen[k] || seen[k] < nowMs) delete seen[k]; }
  }
  for (const s1 of sold) {
    if (!s1.tripId || !s1.date) continue;
    if (sreq >= SREQ_SOFT) { capped = true; break; }
    const key = 'full:' + s1.tripId + ':' + s1.date;
    if (seenAt(key)) continue;
    const rr = await f2(FS + '/trips/' + s1.tripId + '/dates/' + encodeURIComponent(s1.date), { headers: { authorization: 'Bearer ' + tok } });
    if (!rr.ok) continue;
    const doc = await rr.json();
    const left = doc.fields && doc.fields.seatsLeft ? Number(doc.fields.seatsLeft.integerValue) : -1;
    if (left === 0) {
      admin.push({ k: 'f:' + s1.tripId + ':' + s1.date, data: { type: 'full', id: s1.tripId, trip: s1.title, date: s1.date, when: s1.date + ':full' } });
      if (!dry) markSeen(key, 5184000);
    }
  }

  let sent = 0, dedup = 0;
  const gone = [];   // token documents deleted this run, reported in KV `err`
  if (!dry) {
    if (admin.length) {
      for (const d of await allTokens(tok)) {
        if (capped) break;
        const uid = String(d.id).split('_')[0];
        if (uid && aCache[uid] === undefined) aCache[uid] = await isAdmin(tok, uid);
        if (!uid || !aCache[uid]) {
          const why = uid ? 'no admins/' + uid : 'bad doc id';
          if (await dropToken(tok, d.name)) gone.push('adminTokens/' + d.id + ' deleted: ' + why);
          continue;
        }
        for (const e of admin) {
          if (sreq >= SREQ_MAX) { capped = true; break; }
          // One push per event per device, remembered in KV so a restart, an overlapping
          // run or a lost watermark can never send the same booking twice.
          const mk = 'n:' + e.k + '|' + deviceOf(d.id);
          if (seenAt(mk)) { dedup++; continue; }
          const res = await send(tok, d.token, e.data);
          if (res.status === 200) { sent++; markSeen(mk); continue; }
          if (res.unregistered) {
            // A dead token belongs to one phone: the rest of the admins still get the event.
            if (await dropToken(tok, d.name)) gone.push('adminTokens/' + d.id + ' deleted: fcm UNREGISTERED');
            continue;
          }
        }
      }
    }
    for (const pe of personal) {
      if (capped) break;
      for (const d of await tokensFor(tok, pe.uid)) {
        if (sreq >= SREQ_MAX) { capped = true; break; }
        const mk = 'n:' + pe.k + '|' + deviceOf(d.id);
        if (seenAt(mk)) { dedup++; continue; }
        const res = await send(tok, d.token, pe.data);
        if (res.status === 200) { sent++; markSeen(mk); continue; }
        if (res.unregistered) {
          if (await dropToken(tok, d.name)) gone.push('userTokens/' + d.id + ' deleted: fcm UNREGISTERED uid=' + pe.uid);
          break;
        }
      }
    }
  }
  // If the budget ran out, leave the watermarks untouched: the next run re-reads the same
  // window, the `sent` map skips what already went out, and the rest goes in the next batch.
  if (capped) { b = st.b; r = st.r; c = st.c; p = st.p; t = st.t; m = st.m; q = st.q; v = st.v; w = st.w == null ? now : st.w;
    s2 = st.s2 == null ? now : st.s2; d2 = st.d2 == null ? now : st.d2; }
  if (env.STATE && seenDirty) {
    try { await env.STATE.put('sent', JSON.stringify(seen)); } catch (_) {}
  }
  if (env.STATE && (b !== st.b || r !== st.r || c !== st.c || p !== st.p || t !== st.t
      || m !== st.m || q !== st.q || v !== st.v || w !== st.w || s2 !== st.s2 || d2 !== st.d2)) {
    await env.STATE.put('last', JSON.stringify({ b, r, c, p, t, m, q, v, w, s2, d2 }));
  }
  if (!dry && env.STATE) {
    const notes = [];
    if (fcmErr) notes.push(fcmErr);
    if (gone.length) notes.push('cleanup ' + gone.join('; '));
    if (notes.length) {
      try { await env.STATE.put('err', new Date().toISOString() + ' ' + notes.join(' | ').slice(0, 400)); } catch (_) {}
    }
  }
  // A tiny run log, written only when something was sent or skipped as a duplicate,
  // so "two runs in a row" can be checked from the KV without reading logs.
  if (!dry && env.STATE && (sent || dedup || capped)) {
    try { await env.STATE.put('log:' + now, JSON.stringify({ sent, dedup, admin: admin.length, personal: personal.length, capped, sreq }), { expirationTtl: 604800 }); } catch (_) {}
  }
  return { admin: admin.length, personal: personal.length, sent, dedup };
}

export default {
  async scheduled(event, env, ctx) {
    ctx.waitUntil(run(env, false, event.scheduledTime).catch(async (e) => {
      try { if (env.STATE) await env.STATE.put('err', new Date().toISOString() + ' ' + String((e && e.stack) || e).slice(0, 400)); } catch (_) {}
    }));
  },
  async fetch() { return new Response('ok', { status: 404 }); },
};
