// Joe Sharm Travel: closed-app push. Runs every minute on Cloudflare's free plan.
// Reads new bookings, reviews, cancellations, payments and trip edits from Firestore and sends
// an FCM data message. Admin events go to adminTokens; a tourist's own events go to their
// userTokens only. The service account key lives only in the SA secret.
const PROJECT = 'joe-sharm-travel-demo';
const FS = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents`;
let cached = { token: '', exp: 0 };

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
  const r = await fetch('https://oauth2.googleapis.com/token', {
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
    orderBy: [{ field: { fieldPath: field }, direction: 'ASCENDING' }], limit: 20 } };
  const r = await fetch(FS + ':runQuery', { method: 'POST', headers: { authorization: 'Bearer ' + tok, 'content-type': 'application/json' }, body: JSON.stringify(body) });
  if (!r.ok) throw new Error('query ' + collection + ' ' + r.status);
  return (await r.json()).filter((x) => x.document).map((x) => x.document);
}
async function queryEq(tok, collection, field, value) {
  const body = { structuredQuery: { from: [{ collectionId: collection }],
    where: { fieldFilter: { field: { fieldPath: field }, op: 'EQUAL', value: { stringValue: value } } }, limit: 20 } };
  const r = await fetch(FS + ':runQuery', { method: 'POST', headers: { authorization: 'Bearer ' + tok, 'content-type': 'application/json' }, body: JSON.stringify(body) });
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
  const r = await fetch(FS + '/adminTokens?pageSize=50', { headers: { authorization: 'Bearer ' + tok } });
  if (!r.ok) throw new Error('tokens ' + r.status);
  const j = await r.json();
  return (j.documents || []).filter((d) => tokenOf(d)).map((d) => ({ id: docId(d.name), name: d.name, token: tokenOf(d) }));
}

// A token document that can never receive a push again is deleted, not just skipped.
async function dropToken(tok, docName) {
  const p = docPath(docName);
  if (!p) return false;
  const r = await fetch(FS + '/' + p, { method: 'DELETE', headers: { authorization: 'Bearer ' + tok } });
  return r.ok;
}

// adminTokens document ids are "<uid>_<hash>"; that uid must still exist in admins/.
let adminCache = {};
async function isAdmin(tok, uid) {
  if (uid in adminCache) return adminCache[uid];
  const r = await fetch(FS + '/admins/' + uid, { headers: { authorization: 'Bearer ' + tok } });
  adminCache[uid] = r.ok;
  return r.ok;
}
const sv = (f, k) => (f[k] && (f[k].stringValue ?? f[k].integerValue)) ?? '';
const idOf = (doc) => doc.name.split('/').pop();
const lastPay = (f) => { try {
  const v = f.payments.arrayValue.values || []; let best = 0, amt = 0;
  for (const p of v) { const m = p.mapValue.fields; const ts = Number(m.ts.integerValue); if (ts >= best) { best = ts; amt = Number(m.amount.integerValue); } }
  return { ts: best, amount: amt };
} catch (e) { return { ts: 0, amount: 0 }; } };
const paidOf = (f) => { try { return (f.payments.arrayValue.values || []).reduce((a, v) => a + Number(v.mapValue.fields.amount.integerValue), 0); } catch (e) { return 0; } };

// The last FCM rejection, so a refused push is visible in the KV `err` key instead of vanishing.
let fcmErr = '';

async function send(tok, token, data) {
  const r = await fetch(`https://fcm.googleapis.com/v1/projects/${PROJECT}/messages:send`, {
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
  let st = null;
  if (env.STATE) {
    st = JSON.parse((await env.STATE.get('last')) || 'null');
    if (!st) { await env.STATE.put('last', JSON.stringify({ b: now, r: now, c: now, p: now, t: now })); return { init: true }; }
  } else {
    // No KV bound yet: cover the last minute before this run, so a normal cron run never misses a write.
    const base = Number(scheduledTime) || now;
    st = { b: base - 60000, r: base - 60000, c: base - 60000, p: base - 60000, t: base - 60000 };
  }
  let { b, r, c, p, t } = st;
  if (b == null) b = now; if (r == null) r = now; if (c == null) c = now;
  if (p == null) p = now; if (t == null) t = now;

  const admin = [];     // events for every admin device
  const personal = [];  // {uid, data} for one tourist
  const sold = [];      // departures a booking may have filled

  for (const d of await query(tok, 'bookings', 'ts', b)) {
    const f = d.fields; b = Math.max(b, Number(sv(f, 'ts')));
    if (sv(f, 'status') !== 'confirmed') continue;
    admin.push({ type: 'booking', id: idOf(d), name: sv(f, 'name'), trip: sv(f, 'title'), seats: String(sv(f, 'seats')) });
    sold.push({ tripId: sv(f, 'tripId'), date: sv(f, 'date'), title: sv(f, 'title') });
  }
  for (const d of await query(tok, 'bookings', 'cancelledAt', c)) {
    const f = d.fields; c = Math.max(c, Number(sv(f, 'cancelledAt')));
    const uid = sv(f, 'uid'), by = sv(f, 'cancelledBy');
    if (by && by === uid) {
      // The tourist cancelled: the admin needs to know, the tourist already knows.
      admin.push({ type: 'cancel', id: idOf(d), name: sv(f, 'name'), trip: sv(f, 'title'), paid: String(paidOf(f)) });
    } else if (uid) {
      // The admin cancelled it: tell the tourist whose booking it was.
      personal.push({ uid, data: { type: 'cancel_you', id: idOf(d), trip: sv(f, 'title'), date: sv(f, 'date'), paid: String(paidOf(f)) } });
    }
  }
  for (const d of await query(tok, 'bookings', 'lastPaymentTs', p)) {
    const f = d.fields; p = Math.max(p, Number(sv(f, 'lastPaymentTs')));
    const uid = sv(f, 'uid'); if (!uid) continue;
    const lp = lastPay(f);
    personal.push({ uid, data: { type: 'pay', id: idOf(d), trip: sv(f, 'title'), paid: String(paidOf(f)), amount: String(lp.amount), cur: 'EUR' } });
  }
  for (const d of await query(tok, 'trips', 'updatedAt', t)) {
    const f = d.fields; t = Math.max(t, Number(sv(f, 'updatedAt')));
    const changed = sv(f, 'changed'); if (!changed) continue;
    const tripId = idOf(d), title = sv(f, 'tEn') || sv(f, 'title'), when = String(sv(f, 'updatedAt'));
    for (const bk of await queryEq(tok, 'bookings', 'tripId', tripId)) {
      const bf = bk.fields;
      if (sv(bf, 'status') !== 'confirmed') continue;
      const uid = sv(bf, 'uid'); if (!uid) continue;
      personal.push({ uid, data: { type: 'trip_change', id: tripId, trip: title, fields: changed, when } });
    }
  }
  // Reviews. The first run after this shipped starts the review watermark at "now" so the
  // reviews already in the database are not pushed as a burst of old notifications.
  if (env.STATE && !(await env.STATE.get('rinit'))) { r = now; await env.STATE.put('rinit', '1'); }
  for (const d of await query(tok, 'reviews', 'ts', r)) {
    const f = d.fields; r = Math.max(r, Number(sv(f, 'ts')));
    const tripId = sv(f, 'tripId');
    let title = tripId;
    if (tripId) {
      try {
        const rr = await fetch(FS + '/trips/' + tripId, { headers: { authorization: 'Bearer ' + tok } });
        if (rr.ok) { const td = await rr.json(); title = sv(td.fields, 'tEn') || sv(td.fields, 'title') || tripId; }
      } catch (_) {}
    }
    admin.push({ type: 'review', id: idOf(d), name: sv(f, 'name'), rating: String(sv(f, 'rating')), trip: title });
  }

  // A departure that just took its last seat. One read per new booking, and one push per departure.
  for (const s1 of sold) {
    if (!s1.tripId || !s1.date) continue;
    const key = 'full:' + s1.tripId + ':' + s1.date;
    if (env.STATE && (await env.STATE.get(key))) continue;
    const rr = await fetch(FS + '/trips/' + s1.tripId + '/dates/' + encodeURIComponent(s1.date), { headers: { authorization: 'Bearer ' + tok } });
    if (!rr.ok) continue;
    const doc = await rr.json();
    const left = doc.fields && doc.fields.seatsLeft ? Number(doc.fields.seatsLeft.integerValue) : -1;
    if (left === 0) {
      admin.push({ type: 'full', id: s1.tripId, trip: s1.title, date: s1.date, when: s1.date + ':full' });
      if (env.STATE && !dry) await env.STATE.put(key, '1', { expirationTtl: 5184000 });
    }
  }

  let sent = 0;
  const gone = [];   // token documents deleted this run, reported in KV `err`
  if (!dry) {
    if (admin.length) {
      for (const d of await allTokens(tok)) {
        const uid = String(d.id).split('_')[0];
        if (!uid || !(await isAdmin(tok, uid))) {
          const why = uid ? 'no admins/' + uid : 'bad doc id';
          if (await dropToken(tok, d.name)) gone.push('adminTokens/' + d.id + ' deleted: ' + why);
          continue;
        }
        for (const e of admin) {
          const res = await send(tok, d.token, e);
          if (res.status === 200) { sent++; continue; }
          if (res.unregistered) {
            if (await dropToken(tok, d.name)) gone.push('adminTokens/' + d.id + ' deleted: fcm UNREGISTERED');
            break;
          }
        }
      }
    }
    for (const pe of personal) {
      for (const d of await tokensFor(tok, pe.uid)) {
        const res = await send(tok, d.token, pe.data);
        if (res.status === 200) { sent++; continue; }
        if (res.unregistered) {
          if (await dropToken(tok, d.name)) gone.push('userTokens/' + d.id + ' deleted: fcm UNREGISTERED uid=' + pe.uid);
          break;
        }
      }
    }
  }
  if (env.STATE && (b !== st.b || r !== st.r || c !== st.c || p !== st.p || t !== st.t)) {
    await env.STATE.put('last', JSON.stringify({ b, r, c, p, t }));
  }
  if (!dry && env.STATE) {
    const notes = [];
    if (fcmErr) notes.push(fcmErr);
    if (gone.length) notes.push('cleanup ' + gone.join('; '));
    if (notes.length) {
      try { await env.STATE.put('err', new Date().toISOString() + ' ' + notes.join(' | ').slice(0, 400)); } catch (_) {}
    }
  }
  return { admin: admin.length, personal: personal.length, sent };
}

export default {
  async scheduled(event, env, ctx) {
    ctx.waitUntil(run(env, false, event.scheduledTime).catch(async (e) => {
      try { if (env.STATE) await env.STATE.put('err', new Date().toISOString() + ' ' + String((e && e.stack) || e).slice(0, 400)); } catch (_) {}
    }));
  },
  async fetch() { return new Response('ok', { status: 404 }); },
};
