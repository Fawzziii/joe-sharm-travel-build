// Joe Sharm Travel: closed-app push. Runs every minute on Cloudflare's free plan.
// Reads new bookings, reviews, cancellations, payments and trip edits from Firestore and sends
// an FCM data message. Admin events go to adminTokens; a tourist's own events go to their
// userTokens only. The service account key lives only in the SA secret.
const PROJECT = 'joe-sharm-travel-demo';
const FS = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents`;
// Money display lives here, once. USD_PER_EUR is the app's own fixed rate (Store.rateOf(): the
// ledger is euro, the screens are dollars), a fixed rate by Fawzi's decision, not a live feed, so
// the two sides must agree. The push prints the amount as "<number> USD" (never "$55"), and the
// currency code is written in the app's pay line; nothing here converts for any other purpose.
const USD_PER_EUR = 1.1;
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
    orderBy: [{ field: { fieldPath: field }, direction: 'ASCENDING' }], limit: 8 } };
  const r = await f2(FS + ':runQuery', { method: 'POST', headers: { authorization: 'Bearer ' + tok, 'content-type': 'application/json' }, body: JSON.stringify(body) });
  if (!r.ok) throw new Error('query ' + collection + ' ' + r.status);
  return (await r.json()).filter((x) => x.document).map((x) => x.document);
}
async function queryEq(tok, collection, field, value) {
  const body = { structuredQuery: { from: [{ collectionId: collection }],
    where: { fieldFilter: { field: { fieldPath: field }, op: 'EQUAL', value: { stringValue: value } } }, limit: 20 } };
  const r = await f2(FS + ':runQuery', { method: 'POST', headers: { authorization: 'Bearer ' + tok, 'content-type': 'application/json' }, body: JSON.stringify(body) });
  if (!r.ok) throw new Error('query ' + collection + ' ' + r.status);
  return (await r.json()).filter((x) => x.document).map((x) => x.document);
}
// Token documents keep their id, so a dead token can be deleted by name later.
const docPath = (name) => String(name).split('/documents/')[1] || '';
const docId = (name) => docPath(name).split('/').pop();
const tokenOf = (d) => (d.fields && d.fields.token && d.fields.token.stringValue) || '';

async function tokensFor(tok, uid) {
  const docs = await queryEq(tok, 'userTokens', 'uid', uid);
  return docs.filter((d) => tokenOf(d)).map((d) => ({ id: docId(d.name), name: d.name, token: tokenOf(d) }));
}
async function allTokens(tok) {
  const r = await f2(FS + '/adminTokens?pageSize=50', { headers: { authorization: 'Bearer ' + tok } });
  if (!r.ok) throw new Error('tokens ' + r.status);
  const j = await r.json();
  return (j.documents || []).filter((d) => tokenOf(d)).map((d) => ({ id: docId(d.name), name: d.name, token: tokenOf(d) }));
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
// The newest payment, with the dollars the app recorded beside the euro the ledger has always
// carried. `amountUsd` is written only when the guest paid in dollars (CloudStore.collect), so an
// older payment has euro alone and `usd` comes back 0. `opId` is the payment's own operation id.
const lastPay = (f) => { try {
  const v = f.payments.arrayValue.values || []; let best = -1, ts = 0, amt = 0, usd = 0, opId = '';
  for (const p of v) { const m = p.mapValue.fields; const t = Number(m.ts.integerValue); if (t >= best) { best = t; ts = t; amt = Number(m.amount.integerValue); usd = Number((m.amountUsd && m.amountUsd.integerValue) || 0); opId = (m.opId && m.opId.stringValue) || ''; } }
  return { ts, amount: amt, usd, opId };
} catch (e) { return { ts: 0, amount: 0, usd: 0, opId: '' }; } };
const paidOf = (f) => { try { return (f.payments.arrayValue.values || []).reduce((a, v) => a + Number(v.mapValue.fields.amount.integerValue), 0); } catch (e) { return 0; } };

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
    if (!st) { await env.STATE.put('last', JSON.stringify({ b: now, r: now, c: now, p: now, t: now, m: now, q: now, v: now })); return { init: true }; }
  } else {
    // No KV bound yet: cover the last minute before this run, so a normal cron run never misses a write.
    const base = Number(scheduledTime) || now;
    st = { b: base - 60000, r: base - 60000, c: base - 60000, p: base - 60000, t: base - 60000, m: base - 60000, q: base - 60000, v: base - 60000 };
  }
  let { b, r, c, p, t, m, q, v } = st;
  if (b == null) b = now; if (r == null) r = now; if (c == null) c = now;
  if (p == null) p = now; if (t == null) t = now;
  if (m == null) m = now; if (q == null) q = now; if (v == null) v = now;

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
      admin.push({ k: 'c:' + idOf(d), data: { type: 'cancel', id: idOf(d), name: sv(f, 'name'), trip: sv(f, 'title'), paid: String(paidOf(f)) } });
    } else if (uid) {
      // The admin cancelled it: tell the tourist whose booking it was.
      personal.push({ uid, k: 'cy:' + idOf(d), data: { type: 'cancel_you', id: idOf(d), trip: sv(f, 'title'), date: sv(f, 'date'), paid: String(paidOf(f)) } });
    }
  }
  for (const d of await query(tok, 'bookings', 'lastPaymentTs', p)) {
    const f = d.fields; p = Math.max(p, Number(sv(f, 'lastPaymentTs')));
    const uid = sv(f, 'uid'); if (!uid) continue;
    const lp = lastPay(f);
    // The guest's real dollars when the app recorded them, unrounded. A payment that predates that
    // field keeps the old fixed-rate estimate, so older bookings read exactly as they did before.
    const lastUsd = lp.usd > 0 ? lp.usd : Math.round(lp.amount * USD_PER_EUR);
    // `code` is the guest-facing booking code the desk reads on the ticket (the document id is
    // only the address), and `id` stays the document id the app opens the booking with.
    // `paid` and `amount` stay in euro: an older install builds the notification id from `paid`, and
    // converting it there makes one instalment arrive as two notices. The dollars ride in display
    // fields only. `opId`/`ts` are the payment's own identity, which the app's notification id uses
    // so the closed-app push and the in-app notice for one payment are one notification.
    personal.push({ uid, k: 'p:' + idOf(d) + ':' + lp.ts, data: {
      type: 'pay', id: idOf(d), code: sv(f, 'code') || idOf(d), name: sv(f, 'name'), trip: sv(f, 'title'),
      paid: String(paidOf(f)), amount: String(lp.amount), cur: 'EUR',
      lastUsd: String(lastUsd), opId: lp.opId, ts: String(lp.ts) } });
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
  // The pickup point on a booking changed after the tourist booked it.
  for (const d of await query(tok, 'bookings', 'pickupTs', q)) {
    const f = d.fields; q = Math.max(q, Number(sv(f, 'pickupTs')));
    const uid = sv(f, 'uid'); if (!uid) continue;
    if (sv(f, 'status') !== 'confirmed') continue;
    personal.push({ uid, k: 'pk:' + idOf(d) + ':' + sv(f, 'pickupTs'),
      data: { type: 'pickup', id: idOf(d), trip: sv(f, 'title'), pickup: sv(f, 'pickup'), when: String(sv(f, 'pickupTs')) } });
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
          const mk = 'n:' + e.k + '|' + d.id;
          if (seenAt(mk)) { dedup++; continue; }
          const res = await send(tok, d.token, e.data);
          if (res.status === 200) { sent++; markSeen(mk); continue; }
          if (res.unregistered) {
            if (await dropToken(tok, d.name)) gone.push('adminTokens/' + d.id + ' deleted: fcm UNREGISTERED');
            break;
          }
        }
      }
    }
    for (const pe of personal) {
      if (capped) break;
      for (const d of await tokensFor(tok, pe.uid)) {
        if (sreq >= SREQ_MAX) { capped = true; break; }
        const mk = 'n:' + pe.k + '|' + d.id;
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
  if (capped) { b = st.b; r = st.r; c = st.c; p = st.p; t = st.t; m = st.m; q = st.q; v = st.v; }
  if (env.STATE && seenDirty) {
    try { await env.STATE.put('sent', JSON.stringify(seen)); } catch (_) {}
  }
  if (env.STATE && (b !== st.b || r !== st.r || c !== st.c || p !== st.p || t !== st.t
      || m !== st.m || q !== st.q || v !== st.v)) {
    await env.STATE.put('last', JSON.stringify({ b, r, c, p, t, m, q, v }));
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
