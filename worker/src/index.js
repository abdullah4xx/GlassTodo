// GlassTodo API: Cloudflare Worker + D1.
//
// حسابات: كل مستخدم ليه يوزر وباسورد، وكل صف في كل جدول تابع لحساب.
// المصادقة بثلاث طرق:
//   - كوكي جلسة (صفحة الويب): gt_session=<عشوائي>، متخزن متجزّأ SHA-256 في جدول sessions.
//   - Personal Access Token: Authorization: Bearer gt_... — تابع لحساب واحد بس.
//   - كلمة سر المزامنة القديمة (env.API_TOKEN): بتفتح حساب صاحب النسخة القديمة بس.
//
// المسارات العامة:
//   POST   /auth/signup           حساب جديد (يوزر + باسورد)
//   POST   /auth/login            دخول (بيرجع توكن لو الطلب طلبه)
//   POST   /auth/logout           خروج
//   GET    /auth/me               الحساب الحالي
//   POST   /auth/password         تغيير الباسورد
//
// مسارات المهام (كلها محدودة بالحساب اللي داخل):
//   GET    /todos                كل المهام (بما فيها المحذوفة) — نفس سلوك المزامنة القديم
//   POST   /todos                upsert بمعرّف من العميل، أو إنشاء بمفتاح external_id (منع تكرار)
//   GET    /todos/:id            مهمة واحدة
//   PATCH  /todos/:id            تعديل جزئي
//   DELETE /todos/:id            حذف (tombstone)
//   POST   /todos/bulk           تعديل جماعي
//   GET    /todos/:id/subtasks   المهام الفرعية
//   POST   /todos/:id/subtasks   إضافة خطوة
//   PATCH  /subtasks/:id         تعديل خطوة
//   DELETE /subtasks/:id         حذف خطوة
//   GET    /categories           التصنيفات
//   POST   /categories           إضافة تصنيف
//   PATCH  /categories/:id       تعديل تصنيف
//   DELETE /categories/:id       حذف تصنيف (soft delete)
//   POST   /categories/reorder   ترتيب التصنيفات
//   GET    /tokens               توكنات الحساب (بدون القيم)
//   POST   /tokens               إنشاء توكن شخصي (بيرجع القيمة مرة واحدة)
//   DELETE /tokens/:id           إلغاء توكن
//   GET    /stats                إحصائيات وسلسلة إنجاز
//   GET    /activity             سجل النشاط
//   GET    /export               تصدير JSON/CSV
//   POST   /import               استيراد
//   GET    /webhooks             الويبهوكس
//   POST   /webhooks             إضافة ويبهوك
//   DELETE /webhooks/:id         حذف ويبهوك
//   GET    /openapi.json         وصف الـ API (بدون توكن)
//   GET    /health               فحص سريع

const MAX_TEXT = 500;
const MAX_DESC = 5000;
const MAX_ATTACH = 512 * 1024;
const TOMBSTONE_TTL_MS = 30 * 24 * 3600 * 1000;

const SESSION_COOKIE = "gt_session";
const SESSION_TTL_MS = 30 * 24 * 3600 * 1000;
const OWNER_USER_ID = "u_owner";
const PBKDF2_DEFAULT = 100000;
const DUMMY_SALT = "9f2c41d7a8b35e60c4d19f7a2b8e50316a7c9d4e2f8b10a3c5d7e9f1b3a5c7d9";
const THROTTLE_WINDOW_MS = 15 * 60 * 1000;
const THROTTLE_MAX_FAILS = 8;
const THROTTLE_MAX_FAILS_BEARER = 25;

const CORS = {
  "Access-Control-Allow-Methods": "GET,POST,PATCH,PUT,DELETE,OPTIONS",
  "Access-Control-Allow-Headers": "Authorization,Content-Type,Idempotency-Key,X-GT-Client",
  "Access-Control-Max-Age": "86400",
  "Access-Control-Expose-Headers": "X-Idempotent-Replay,X-GT-Body-Bytes",
};

// X-GT-Body-Bytes: طول الرد بعد فك الضغط، عشان الصفحة تعرف نسبة تقدّم حقيقية
const json = (data, status = 200, extra = {}) => {
  const body = JSON.stringify(data);
  return new Response(body, {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-GT-Body-Bytes": String(new TextEncoder().encode(body).length),
      ...CORS,
      ...extra,
    },
  });
};

const err = (code, status = 400, extra = {}) => json({ error: code }, status, extra);

const text = (v, max) => (typeof v === "string" ? v.trim().slice(0, max) : "");

const cleanDate = (v) => (typeof v === "string" && /^\d{4}-\d{2}-\d{2}$/.test(v) ? v : null);
const cleanTime = (v) => (typeof v === "string" && /^([01]\d|2[0-3]):[0-5]\d$/.test(v.trim()) ? v.trim() : null);
const cleanColor = (v) => (typeof v === "string" && /^#[0-9a-fA-F]{6}$/.test(v.trim()) ? v.trim().toLowerCase() : null);
const cleanEmoji = (v) => (typeof v === "string" ? Array.from(v).slice(0, 4).join("") : "");
const cleanId = (v) => (typeof v === "string" && /^[A-Za-z0-9_-]{1,64}$/.test(v) ? v : null);
const cleanPriority = (v) => {
  const n = Number(v);
  return Number.isFinite(n) && n >= 0 && n <= 3 ? Math.round(n) : 0;
};
const cleanStatus = (v) => (v === "done" || v === "archived" || v === "open" ? v : null);
const cleanReminder = (v) => {
  const n = Number(v);
  return Number.isFinite(n) && n >= 0 && n <= 60 * 24 * 7 ? Math.round(n) : null;
};
const cleanTz = (v) => {
  if (typeof v !== "string" || !v.trim()) return null;
  const s = v.trim().slice(0, 64);
  try { new Intl.DateTimeFormat("en", { timeZone: s }); return s; } catch { return null; }
};
const cleanUrl = (v) => {
  if (typeof v !== "string" || !v.trim()) return null;
  const s = v.trim().slice(0, 2000);
  return /^https?:\/\/[^\s]+$/i.test(s) ? s : null;
};

// قاعدة التكرار: null | all | count:N | dow:1,3,5 | daily | weekly:1,3 | monthly:15
const cleanRepeat = (v) => {
  if (typeof v !== "string") return null;
  const s = v.trim();
  if (s === "all" || s === "daily") return s;
  const c = /^count:(\d{1,2})$/.exec(s);
  if (c) return Number(c[1]) >= 2 && Number(c[1]) <= 60 ? `count:${Number(c[1])}` : null;
  if (/^dow:[1-7](?:,[1-7]){0,6}$/.test(s)) return s;
  if (/^weekly:[1-7](?:,[1-7]){0,6}$/.test(s)) return s;
  const m = /^monthly:(\d{1,2})$/.exec(s);
  if (m) return Number(m[1]) >= 1 && Number(m[1]) <= 31 ? `monthly:${Number(m[1])}` : null;
  return null;
};
const cleanDuration = (v) => {
  const n = Number(v);
  return Number.isFinite(n) && n > 0 && n <= 24 * 60 ? Math.round(n) : null;
};
const cleanEnd = (due, end) => {
  const e = cleanDate(end);
  return e && due && e > due ? e : null;
};
// اسم المستخدم: حروف إنجليزي وأرقام ونقطة وشَرطة، ٣ لـ ٣٢ حرف
const cleanUsername = (v) => {
  if (typeof v !== "string") return null;
  const s = v.trim().toLowerCase();
  return /^[a-z0-9][a-z0-9._-]{2,31}$/.test(s) ? s : null;
};

const out = (r) => ({
  id: r.id,
  text: r.text,
  done: !!r.done,
  deleted: !!r.deleted,
  createdAt: r.created_at,
  updatedAt: r.updated_at,
  dueDate: r.due_date || null,
  tag: r.tag || "",
  category: r.tag || "",
  emoji: r.emoji || "",
  time: r.time || null,
  repeat: r.repeat_rule || null,
  repeatUntil: r.repeat_until || null,
  durationMin: r.duration_min == null ? null : Number(r.duration_min),
  allDay: !!r.all_day,
  endDate: r.end_date || null,
  description: r.description || "",
  priority: r.priority == null ? 0 : Number(r.priority),
  // الحالة: المؤرشف مستقل، والباقي بيتحسب من done علشان التطبيق بيبعت done بس
  status: r.status === "archived" ? "archived" : (r.done ? "done" : "open"),
  tz: r.tz || null,
  reminderMin: r.reminder_min == null ? null : Number(r.reminder_min),
  externalId: r.external_id || null,
  link: r.link || null,
  subtasks: r.subtasks || undefined,
});

const catOut = (r) => ({
  id: r.id,
  name: r.name,
  color: r.color,
  icon: r.icon || "",
  position: Number(r.position || 0),
  createdAt: r.created_at,
  updatedAt: r.updated_at,
});

const userOut = (r) => ({
  id: r.id,
  username: r.username,
  displayName: r.display_name || r.username,
  createdAt: r.created_at,
  avatarUpdatedAt: r.avatar_updated_at || 0,
});

/* ---------- تشفير ومقارنة ---------- */

async function sha256Hex(s) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

const toHex = (buf) => Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, "0")).join("");
const fromHex = (h) => {
  const a = new Uint8Array(Math.floor(h.length / 2));
  for (let i = 0; i < a.length; i++) a[i] = parseInt(h.slice(i * 2, i * 2 + 2), 16);
  return a;
};

function timingSafeEqualStr(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

// الباسورد: PBKDF2-SHA256، ملح عشوائي لكل حساب، وpepper سري في الـWorker (env.PASS_PEPPER).
// الـpepper معناه إن تسريب قاعدة البيانات لوحده مش كفاية لتكسير الباسوردات.
async function pepperKey(env) {
  if (!env.PASS_PEPPER) return null;
  return crypto.subtle.importKey("raw", new TextEncoder().encode(env.PASS_PEPPER), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
}

async function deriveHash(env, password, saltHex, iterations, usePepper) {
  let material = new TextEncoder().encode(password);
  if (usePepper) {
    const k = await pepperKey(env);
    if (k) material = new Uint8Array(await crypto.subtle.sign("HMAC", k, material));
  }
  const key = await crypto.subtle.importKey("raw", material, "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt: fromHex(saltHex), iterations, hash: "SHA-256" },
    key,
    256
  );
  return toHex(bits);
}

function iterationsOf(env) {
  const n = Number(env.PBKDF2_ITER);
  return Number.isFinite(n) && n >= 10000 && n <= 500000 ? Math.round(n) : PBKDF2_DEFAULT;
}

// pass_algo: "pbkdf2:100000:1" — الإصدار والأرقام والـpepper
async function makePassword(env, password) {
  const salt = toHex(crypto.getRandomValues(new Uint8Array(16)));
  const iterations = iterationsOf(env);
  const usePepper = !!env.PASS_PEPPER;
  const hash = await deriveHash(env, password, salt, iterations, usePepper);
  return { salt, hash, algo: `pbkdf2:${iterations}:${usePepper ? 1 : 0}` };
}

async function checkPassword(env, password, row) {
  const algo = String(row.pass_algo || "").split(":");
  if (algo[0] !== "pbkdf2" || !row.pass_salt || !row.pass_hash) return false;
  const iterations = Number(algo[1]) || PBKDF2_DEFAULT;
  const usePepper = algo[2] === "1";
  const hash = await deriveHash(env, password, row.pass_salt, iterations, usePepper);
  return timingSafeEqualStr(hash, row.pass_hash);
}

/* ---------- الجلسات ---------- */

function cookieValue(request, name) {
  const raw = request.headers.get("Cookie") || "";
  for (const part of raw.split(";")) {
    const i = part.indexOf("=");
    if (i < 0) continue;
    if (part.slice(0, i).trim() === name) return part.slice(i + 1).trim();
  }
  return "";
}

const sessionCookie = (raw) =>
  `${SESSION_COOKIE}=${raw}; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=${Math.floor(SESSION_TTL_MS / 1000)}`;
const clearCookie = () => `${SESSION_COOKIE}=; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=0`;

async function createSession(env, userId, ua) {
  const raw = toHex(crypto.getRandomValues(new Uint8Array(32)));
  const id = await sha256Hex(raw);
  const now = Date.now();
  await env.DB.prepare("INSERT INTO sessions (id, user_id, created_at, expires_at, last_seen_at, ua) VALUES (?, ?, ?, ?, ?, ?)")
    .bind(id, userId, now, now + SESSION_TTL_MS, now, String(ua || "").slice(0, 200)).run();
  try {
    await env.DB.prepare("DELETE FROM sessions WHERE expires_at < ?").bind(now).run();
  } catch (_) {}
  return raw;
}

/* ---------- حد محاولات الدخول ---------- */

function throttleKey(username, ip) {
  return String(username || "").slice(0, 40) + "|" + String(ip || "").slice(0, 60);
}

async function throttleBlocked(env, key) {
  try {
    const row = await env.DB.prepare("SELECT blocked_until FROM auth_throttle WHERE key = ?").bind(key).first();
    return !!(row && row.blocked_until && row.blocked_until > Date.now());
  } catch (_) { return false; }
}

async function throttleFail(env, key, maxFails) {
  const limit = Number(maxFails) > 0 ? Number(maxFails) : THROTTLE_MAX_FAILS;
  const now = Date.now();
  try {
    const row = await env.DB.prepare("SELECT * FROM auth_throttle WHERE key = ?").bind(key).first();
    if (!row || now - row.window_start > THROTTLE_WINDOW_MS) {
      await env.DB.prepare("INSERT INTO auth_throttle (key, fails, window_start, blocked_until) VALUES (?, 1, ?, NULL) ON CONFLICT(key) DO UPDATE SET fails = 1, window_start = excluded.window_start, blocked_until = NULL")
        .bind(key, now).run();
      return;
    }
    const fails = Number(row.fails || 0) + 1;
    const blocked = fails >= limit ? now + THROTTLE_WINDOW_MS : null;
    await env.DB.prepare("UPDATE auth_throttle SET fails = ?, blocked_until = ? WHERE key = ?").bind(fails, blocked, key).run();
  } catch (_) {}
}

async function throttleClear(env, key) {
  try { await env.DB.prepare("DELETE FROM auth_throttle WHERE key = ?").bind(key).run(); } catch (_) {}
}

/* ---------- كود الدعوة ---------- */

// الكود نفسه مش متخزن: بنخزن sha256 بس. الأولوية للكود المتغير من الصفحة، وإلا السر بتاع الوركر.
async function inviteWant(env) {
  try {
    const row = await env.DB.prepare("SELECT value FROM app_settings WHERE key = 'invite_hash'").bind().first();
    if (row && row.value) return { hash: row.value, source: "page" };
  } catch (_) {}
  const sec = String(env.SIGNUP_CODE || "").trim();
  if (sec) return { hash: await sha256Hex(sec), source: "secret" };
  return null;
}

// ok / missing / bad / unset
// الكود بيتحجز باسم بصمته: أول حساب بيدخله بيفوز، وأي حد بعده بيترفض.
// شغال على كود الصفحة وعلى الكود اللي في الأسرار، والاتنين استخدام واحد.
const usedKey = (h) => "invite_used:" + h;

async function inviteReserve(env, given) {
  const g = String(given == null ? "" : given).trim();
  if (!g) return null;
  try {
    const h = await sha256Hex(g);
    const r = await env.DB.prepare(
      "INSERT INTO app_settings (key, value, updated_at) VALUES (?, 'reserved', ?) ON CONFLICT(key) DO NOTHING"
    ).bind(usedKey(h), Date.now()).run();
    return r && r.meta && r.meta.changes > 0 ? h : null;
  } catch (_) {
    return null;
  }
}

async function inviteRelease(env, h) {
  if (!h) return;
  try {
    await env.DB.prepare("DELETE FROM app_settings WHERE key = ? AND value = 'reserved'").bind(usedKey(h)).run();
  } catch (_) {}
}

async function inviteClaim(env, h, userId) {
  if (!h) return;
  try {
    await env.DB.prepare("UPDATE app_settings SET value = ?, updated_at = ? WHERE key = ?").bind(userId, Date.now(), usedKey(h)).run();
  } catch (_) {}
}

async function inviteCheck(env, given) {
  const want = await inviteWant(env);
  if (!want) return "unset";
  const g = String(given == null ? "" : given).trim();
  if (!g) return "missing";
  const h = await sha256Hex(g);
  if (!timingSafeEqualStr(h, want.hash)) return "bad";
  try {
    const used = await env.DB.prepare("SELECT value FROM app_settings WHERE key = ?").bind(usedKey(h)).first();
    if (used && used.value) return "used";
  } catch (_) {}
  return "ok";
}

/* ---------- المصادقة ---------- */

const needsWrite = (method) => method !== "GET" && method !== "HEAD" && method !== "OPTIONS";
const isAdmin = (auth) => auth.scopes.includes("admin");
// صاحب الحساب وحده. الـadmin scope بيتبعت للجلسات، فمينفعش يبقى هو الحارس
// على حاجة زي كود الدعوة: أي حساب تاني بيدخل من الويب بياخد نفس الـscope.
const isOwner = (auth) => auth.userId === OWNER_USER_ID;

// نفس قاعدة Futurity: الاسم بيبدأ بـ abdullah، أو X-Admin-Token اللي في الأسرار
async function ownerByName(env, auth) {
  if (!auth || !auth.ok || !auth.userId) return false;
  try {
    const row = await env.DB.prepare("SELECT username_lower FROM users WHERE id = ?").bind(auth.userId).first();
    return !!(row && String(row.username_lower || "").toLowerCase().startsWith("abdullah"));
  } catch (_) {
    return false;
  }
}

// بيرجع { ok, userId, scopes, actor, tokenId, via }
async function authorize(request, env) {
  const url = new URL(request.url);
  const m = /^Bearer\s+(.+)$/i.exec(request.headers.get("Authorization") || "");
  const given = m ? m[1].trim() : "";

  if (given) {
    // توكن غلط بيتحسب على الـIP: من غير كده كلمة السر القديمة تتجرب بلا حد
    const bkey = "bearer|" + (request.headers.get("CF-Connecting-IP") || "?");
    if (await throttleBlocked(env, bkey)) return { ok: false, blocked: true };
    const bad = async () => { await throttleFail(env, bkey, THROTTLE_MAX_FAILS_BEARER); return { ok: false }; };

    // كلمة سر المزامنة القديمة: بتفتح حساب صاحب النسخة القديمة بس
    if (env.API_TOKEN) {
      const [a, b] = await Promise.all([sha256Hex(given), sha256Hex(env.API_TOKEN)]);
      if (timingSafeEqualStr(a, b)) {
        // لو صاحب النسخة القديمة غيّر باسورده، كلمة السر القديمة بتتقفل خالص
        const owner = await env.DB.prepare("SELECT legacy_ok FROM users WHERE id = ?").bind(OWNER_USER_ID).first();
        if (owner && owner.legacy_ok === 0) return await bad();
        await throttleClear(env, bkey);
        return { ok: true, userId: OWNER_USER_ID, scopes: ["read", "write", "admin"], actor: "owner", tokenId: null, via: "legacy" };
      }
    }
    const hash = await sha256Hex(given);
    const row = await env.DB.prepare(
      "SELECT t.id, t.name, t.scopes, t.user_id, t.expires_at, u.username, u.disabled FROM api_tokens t LEFT JOIN users u ON u.id = t.user_id WHERE t.token_hash = ? AND t.revoked_at IS NULL"
    ).bind(hash).first();
    if (!row || !row.user_id || row.disabled) return await bad();
    if (row.expires_at && row.expires_at < Date.now()) return await bad();
    await throttleClear(env, bkey);
    const scopes = String(row.scopes || "read").split(",").map((s) => s.trim()).filter(Boolean);
    try {
      await env.DB.prepare("UPDATE api_tokens SET last_used_at = ? WHERE id = ?").bind(Date.now(), row.id).run();
    } catch (_) {}
    return { ok: true, userId: row.user_id, scopes, actor: row.name || "token", tokenId: row.id, via: "token" };
  }

  // جلسة الويب
  const raw = cookieValue(request, SESSION_COOKIE);
  if (raw) {
    // الحماية من CSRF: أي طلب بيكتب لازم ييجي من نفس الموقع
    if (needsWrite(request.method)) {
      const origin = request.headers.get("Origin");
      if (!origin || origin !== url.origin) return { ok: false, csrf: true };
    }
    const id = await sha256Hex(raw);
    const row = await env.DB.prepare(
      "SELECT s.user_id, s.expires_at, u.username, u.disabled FROM sessions s JOIN users u ON u.id = s.user_id WHERE s.id = ?"
    ).bind(id).first();
    if (row && row.expires_at > Date.now() && !row.disabled) {
      try {
        await env.DB.prepare("UPDATE sessions SET last_seen_at = ? WHERE id = ?").bind(Date.now(), id).run();
      } catch (_) {}
      return { ok: true, userId: row.user_id, scopes: ["read", "write", "admin"], actor: row.username || "web", tokenId: null, via: "session" };
    }
  }

  return { ok: false };
}

// أول مرة بعد الترقية: باسورد صاحب النسخة القديمة = كلمة سر المزامنة اللي هو عارفها
async function ensureOwner(env) {
  if (!env.API_TOKEN) return;
  try {
    const row = await env.DB.prepare("SELECT id, pass_hash FROM users WHERE id = ?").bind(OWNER_USER_ID).first();
    if (!row || row.pass_hash) return;
    const p = await makePassword(env, env.API_TOKEN);
    await env.DB.prepare("UPDATE users SET pass_hash = ?, pass_salt = ?, pass_algo = ?, updated_at = ? WHERE id = ? AND pass_hash = ''")
      .bind(p.hash, p.salt, p.algo, Date.now(), OWNER_USER_ID).run();
  } catch (_) {}
}

/* ---------- سجل النشاط + الويبهوكس ---------- */

async function logActivity(env, userId, actor, action, entity, entityId, detail) {
  try {
    await env.DB.prepare("INSERT INTO activity (ts, user_id, actor, action, entity, entity_id, detail) VALUES (?, ?, ?, ?, ?, ?, ?)")
      .bind(Date.now(), userId, actor || "api", action, entity, entityId || null, detail ? JSON.stringify(detail).slice(0, 2000) : null)
      .run();
  } catch (_) {}
}

async function fireWebhooks(env, ctx, userId, event, payload) {
  try {
    const { results } = await env.DB.prepare("SELECT id, url, secret, events FROM webhooks WHERE active = 1 AND user_id = ?").bind(userId).all();
    const body = JSON.stringify({ event, at: Date.now(), data: payload });
    for (const h of results || []) {
      const events = String(h.events || "*");
      if (events !== "*" && !events.split(",").map((s) => s.trim()).includes(event)) continue;
      const job = (async () => {
        const sig = h.secret ? await hmacHex(h.secret, body) : "";
        let status = 0;
        try {
          const res = await fetch(h.url, {
            method: "POST",
            headers: { "Content-Type": "application/json", "X-GT-Event": event, ...(sig ? { "X-GT-Signature": "sha256=" + sig } : {}) },
            body,
          });
          status = res.status;
        } catch (_) {}
        try {
          await env.DB.prepare("UPDATE webhooks SET last_status = ?, last_fired_at = ? WHERE id = ? AND user_id = ?").bind(status, Date.now(), h.id, userId).run();
        } catch (_) {}
      })();
      if (ctx && ctx.waitUntil) ctx.waitUntil(job); else await job;
    }
  } catch (_) {}
}

async function hmacHex(secret, body) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(body));
  return Array.from(new Uint8Array(sig)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function clampTime(v, now) {
  const n = Number(v);
  if (!Number.isFinite(n) || n <= 0) return now;
  return Math.min(Math.floor(n), now + 24 * 3600 * 1000);
}

async function readBody(request) {
  try { return await request.json(); } catch { return null; }
}

const has = (o, k) => Object.prototype.hasOwnProperty.call(o, k);

/* ================= صورة البروفايل ================= */
// صورة واحدة لكل حساب، التطبيق والويب بيقروا ويكتبوا نفس المكان.
//   PUT    /profile/avatar   { data: base64, mime }  → { ok, updatedAt }
//   GET    /profile/avatar   → الصورة نفسها (404 لو مفيش)
//   DELETE /profile/avatar   → 204
const AVATAR_MAX = 400 * 1024;
const AVATAR_MIMES = ["image/jpeg", "image/png", "image/webp"];

const avatarMeta = async (env, userId) => {
  try {
    return await env.DB.prepare("SELECT updated_at FROM avatars WHERE user_id = ?").bind(userId).first();
  } catch (_) { return null; }
};

async function saveAvatar(env, userId, body) {
  let data = typeof (body && body.data) === "string" ? body.data : "";
  const m = /^data:([a-z/+.-]+);base64,/i.exec(data);
  if (m) data = data.slice(m[0].length);
  const mime = (m ? m[1] : String((body && body.mime) || "")).toLowerCase().split(";")[0].trim();
  if (!AVATAR_MIMES.includes(mime)) return err("bad_image", 400);
  data = data.replace(/\s+/g, "");
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(data)) return err("bad_image", 400);
  const size = Math.floor((data.length * 3) / 4) - (data.endsWith("==") ? 2 : data.endsWith("=") ? 1 : 0);
  if (size <= 0) return err("bad_image", 400);
  if (size > AVATAR_MAX) return err("image_too_large", 413);
  const now = Date.now();
  await env.DB.prepare(
    "INSERT INTO avatars (user_id, mime, data, size, updated_at) VALUES (?, ?, ?, ?, ?) " +
    "ON CONFLICT(user_id) DO UPDATE SET mime = excluded.mime, data = excluded.data, size = excluded.size, updated_at = excluded.updated_at"
  ).bind(userId, mime, data, size, now).run();
  await env.DB.prepare("UPDATE users SET avatar_updated_at = ?, updated_at = ? WHERE id = ?").bind(now, now, userId).run();
  return json({ ok: true, updatedAt: now, size });
}

/* ================= التصنيفات ================= */

const CAT_COLORS = ["#7C9CF5", "#E0A458", "#A98BF0", "#7FC8A9", "#E07A7A", "#C4A87F", "#6FC3E0", "#D9A6C8"];

async function categoriesList(env, userId) {
  const { results } = await env.DB.prepare("SELECT * FROM categories WHERE user_id = ? AND deleted = 0 ORDER BY position, created_at").bind(userId).all();
  return (results || []).map(catOut);
}

function slugify(name) {
  const base = String(name || "")
    .toLowerCase()
    .normalize("NFKD")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 40);
  // الـ id لازم يبقى ASCII علشان يعدّي cleanId في كل المسارات؛ الاسم العربي بيفضل في name
  return base || "cat-" + Math.random().toString(36).slice(2, 8);
}

async function categoriesCreate(env, userId, b, auth) {
  if (!b || typeof b.name !== "string" || !b.name.trim()) return err("empty_name");
  const name = b.name.trim().slice(0, 60);
  let id = cleanId(b.id);
  if (!id) {
    const slug = slugify(name);
    id = slug;
    let n = 2;
    while (await env.DB.prepare("SELECT id FROM categories WHERE id = ? AND user_id = ?").bind(id, userId).first()) {
      id = slug + "-" + n++;
      if (n > 99) { id = slug + "-" + Date.now().toString(36); break; }
    }
  }
  const now = Date.now();
  const pos = Number.isFinite(Number(b.position))
    ? Math.round(Number(b.position))
    : ((await env.DB.prepare("SELECT COALESCE(MAX(position), -1) AS m FROM categories WHERE user_id = ? AND deleted = 0").bind(userId).first())?.m ?? -1) + 1;
  const color = cleanColor(b.color) || CAT_COLORS[pos % CAT_COLORS.length];
  const icon = cleanEmoji(b.icon);
  await env.DB.prepare(
    "INSERT INTO categories (id, user_id, name, color, icon, position, deleted, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)"
  ).bind(id, userId, name, color, icon, pos, now, now).run();
  await logActivity(env, userId, auth.actor, "category.created", "category", id, { name });
  const row = await env.DB.prepare("SELECT * FROM categories WHERE id = ? AND user_id = ?").bind(id, userId).first();
  return json(catOut(row), 201);
}

async function categoriesPatch(env, userId, id, b, auth) {
  const row = await env.DB.prepare("SELECT * FROM categories WHERE id = ? AND user_id = ? AND deleted = 0").bind(id, userId).first();
  if (!row) return err("not_found", 404);
  if (!b) return err("bad_request");
  const name = has(b, "name") ? text(b.name, 60) : row.name;
  if (!name) return err("empty_name");
  const color = has(b, "color") ? cleanColor(b.color) : row.color;
  if (has(b, "color") && !color) return err("bad_color");
  const icon = has(b, "icon") ? cleanEmoji(b.icon) : row.icon;
  const position = has(b, "position") && Number.isFinite(Number(b.position)) ? Math.round(Number(b.position)) : row.position;
  await env.DB.prepare("UPDATE categories SET name = ?, color = ?, icon = ?, position = ?, updated_at = ? WHERE id = ? AND user_id = ?")
    .bind(name, color, icon, position, Date.now(), id, userId).run();
  await logActivity(env, userId, auth.actor, "category.updated", "category", id, { name, color, icon, position });
  return json(catOut(await env.DB.prepare("SELECT * FROM categories WHERE id = ? AND user_id = ?").bind(id, userId).first()));
}

async function categoriesDelete(env, userId, id, url, auth) {
  const row = await env.DB.prepare("SELECT * FROM categories WHERE id = ? AND user_id = ? AND deleted = 0").bind(id, userId).first();
  if (!row) return err("not_found", 404);
  const now = Date.now();
  await env.DB.prepare("UPDATE categories SET deleted = 1, updated_at = ? WHERE id = ? AND user_id = ?").bind(now, id, userId).run();
  // reassign=: نقل المهام لتصنيف تاني، أو فكّ التصنيف لو فاضي
  if (url.searchParams.has("reassign")) {
    const to = cleanId(url.searchParams.get("reassign")) || "";
    await env.DB.prepare("UPDATE todos SET tag = ?, updated_at = ? WHERE tag = ? AND user_id = ? AND updated_at < ?")
      .bind(to, now, id, userId, now).run();
  }
  await logActivity(env, userId, auth.actor, "category.deleted", "category", id, { name: row.name });
  return json({ ok: true });
}

async function categoriesReorder(env, userId, b, auth) {
  const order = b && Array.isArray(b.order) ? b.order.map(cleanId).filter(Boolean) : null;
  if (!order || !order.length) return err("bad_request");
  const now = Date.now();
  for (let i = 0; i < order.length; i++) {
    await env.DB.prepare("UPDATE categories SET position = ?, updated_at = ? WHERE id = ? AND user_id = ?").bind(i, now, order[i], userId).run();
  }
  await logActivity(env, userId, auth.actor, "category.reordered", "category", null, { order });
  return json(await categoriesList(env, userId));
}

/* ================= المهام ================= */

const TODO_COLS = [
  "id", "user_id", "text", "done", "deleted", "created_at", "updated_at", "due_date", "tag", "emoji", "time",
  "repeat_rule", "repeat_until", "duration_min", "all_day", "end_date", "description", "priority",
  "status", "tz", "reminder_min", "external_id", "link",
];

const subOut = (s) => ({
  id: s.id, todoId: s.todo_id, text: s.text, done: !!s.done,
  position: Number(s.position || 0), createdAt: s.created_at, updatedAt: s.updated_at,
});

async function attachSubtasks(env, userId, rows) {
  if (!rows.length) return rows;
  const ids = rows.map((r) => r.id);
  const marks = ids.map(() => "?").join(",");
  const { results } = await env.DB.prepare(
    "SELECT * FROM subtasks WHERE user_id = ? AND todo_id IN (" + marks + ") ORDER BY position, created_at"
  ).bind(userId, ...ids).all();
  const byTodo = {};
  for (const s of results || []) (byTodo[s.todo_id] = byTodo[s.todo_id] || []).push(subOut(s));
  return rows.map((r) => ({ ...r, subtasks: byTodo[r.id] || [] }));
}

async function todosList(env, userId, url, includeDeletedDefault = false) {
  const p = url.searchParams;
  const where = ["user_id = ?"];
  const binds = [userId];

  // المزامنة القديمة (من غير أي فلتر) لازم تشوف المحذوف كمان علشان الحذف يوصل للموبايل
  const includeDeleted = p.has("include_deleted") || p.has("includeDeleted")
    ? p.get("include_deleted") === "1" || p.get("includeDeleted") === "1"
    : includeDeletedDefault;
  const onlyDeleted = p.get("deleted") === "1";
  if (onlyDeleted) where.push("deleted = 1");
  else if (!includeDeleted) where.push("deleted = 0");

  const category = p.get("category") ?? p.get("tag");
  if (category !== null && category !== "") { where.push("tag = ?"); binds.push(category); }
  const status = p.get("status");
  if (status && cleanStatus(status)) { where.push("status = ?"); binds.push(status); }
  if (p.get("done") === "1") where.push("done = 1");
  if (p.get("done") === "0") where.push("done = 0");
  const q = p.get("q");
  if (q && q.trim()) {
    where.push("(text LIKE ? OR description LIKE ?)");
    const like = "%" + q.trim().slice(0, 80) + "%";
    binds.push(like, like);
  }
  const dueFrom = cleanDate(p.get("due_from"));
  const dueTo = cleanDate(p.get("due_to"));
  if (dueFrom) { where.push("due_date >= ?"); binds.push(dueFrom); }
  if (dueTo) { where.push("due_date <= ?"); binds.push(dueTo); }
  if (p.get("external_id")) { where.push("external_id = ?"); binds.push(p.get("external_id").slice(0, 200)); }

  const limit = Math.min(Math.max(Number(p.get("limit")) || 1000, 1), 5000);
  const offset = Math.max(Number(p.get("offset")) || 0, 0);
  const sql = "SELECT * FROM todos WHERE " + where.join(" AND ") +
    " ORDER BY created_at DESC LIMIT ? OFFSET ?";
  const { results } = await env.DB.prepare(sql).bind(...binds, limit, offset).all();
  const rows = results || [];
  const withSubs = p.get("with") === "subtasks" || p.get("include") === "subtasks";
  return json((withSubs ? await attachSubtasks(env, userId, rows) : rows).map(out));
}

function todoValues(b, now, fallback) {
  const f = fallback || null;
  const due = has(b, "dueDate") || has(b, "due_date") ? cleanDate(b.dueDate ?? b.due_date) : (f ? f.due_date : null);
  const endDate = has(b, "endDate") || has(b, "end_date") ? cleanEnd(due, b.endDate ?? b.end_date) : cleanEnd(due, f ? f.end_date : null);
  const allDayRaw = has(b, "allDay") ? !!b.allDay : has(b, "all_day") ? !!b.all_day : f ? !!f.all_day : false;
  const statusRaw = has(b, "status") ? cleanStatus(b.status) : f ? f.status : null;
  const doneRaw = has(b, "done") ? !!b.done : f ? !!f.done : false;
  let status = statusRaw || (doneRaw ? "done" : "open");
  const done = status === "done" ? 1 : status === "archived" ? (f ? f.done : 0) : 0;
  return {
    due_date: due,
    end_date: endDate,
    tag: has(b, "tag") ? cleanId(b.tag) || "" : has(b, "category") ? cleanId(b.category) || "" : f ? f.tag : "",
    emoji: has(b, "emoji") ? cleanEmoji(b.emoji) : f ? f.emoji : "",
    time: has(b, "time") ? cleanTime(b.time) : f ? f.time : null,
    repeat_rule: has(b, "repeat") ? cleanRepeat(b.repeat) : f ? f.repeat_rule : null,
    repeat_until: has(b, "repeatUntil") ? cleanDate(b.repeatUntil) : f ? f.repeat_until : null,
    duration_min: allDayRaw ? null : has(b, "durationMin") ? cleanDuration(b.durationMin) : f ? f.duration_min : null,
    all_day: allDayRaw ? 1 : 0,
    description: has(b, "description") ? text(b.description, MAX_DESC) : f ? f.description : "",
    priority: has(b, "priority") ? cleanPriority(b.priority) : f ? f.priority : 0,
    status,
    done,
    tz: has(b, "tz") ? cleanTz(b.tz) : f ? f.tz : null,
    reminder_min: has(b, "reminderMin") ? cleanReminder(b.reminderMin) : f ? f.reminder_min : null,
    link: has(b, "link") ? cleanUrl(b.link) : f ? f.link : null,
  };
}

async function todoCreate(env, ctx, request, b, auth) {
  if (!b || typeof b.text !== "string") return err("bad_request");
  const userId = auth.userId;
  const txt = b.text.trim().slice(0, MAX_TEXT);
  if (!txt && !b.deleted) return err("empty_text");

  const externalId = text(b.externalId || b.external_id || request.headers.get("Idempotency-Key") || "", 200) || null;
  if (externalId) {
    const existing = await env.DB.prepare("SELECT * FROM todos WHERE external_id = ? AND user_id = ?").bind(externalId, userId).first();
    if (existing) return json(out(existing), 200, { "X-Idempotent-Replay": "true" });
  }

  const now = Date.now();
  const tid = b.id === undefined ? crypto.randomUUID() : b.id;
  if (!cleanId(tid)) return err("bad_id");
  const updated = clampTime(b.updatedAt, now);
  const created = clampTime(b.createdAt, updated);
  const v = todoValues(b, now, null);

  // الصف بنفس الـ id لحساب تاني ممنوع يتلمس
  const clash = await env.DB.prepare("SELECT user_id FROM todos WHERE id = ? AND user_id <> ?").bind(tid, userId).first();
  if (clash) return err("id_taken", 409);

  const sql = "INSERT INTO todos (" + TODO_COLS.join(",") + ") VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17,?18,?19,?20,?21,?22,?23) " +
    "ON CONFLICT(user_id, id) DO UPDATE SET " +
    "text=excluded.text, done=excluded.done, deleted=excluded.deleted, updated_at=excluded.updated_at, " +
    "due_date=excluded.due_date, tag=excluded.tag, emoji=excluded.emoji, " +
    "time=CASE WHEN ?24 THEN excluded.time ELSE todos.time END, " +
    "repeat_rule=CASE WHEN ?25 THEN excluded.repeat_rule ELSE todos.repeat_rule END, " +
    "repeat_until=CASE WHEN ?26 THEN excluded.repeat_until ELSE todos.repeat_until END, " +
    "duration_min=CASE WHEN ?27 THEN excluded.duration_min ELSE todos.duration_min END, " +
    "all_day=CASE WHEN ?28 THEN excluded.all_day ELSE todos.all_day END, " +
    "end_date=CASE WHEN ?29 THEN excluded.end_date ELSE todos.end_date END, " +
    "description=CASE WHEN ?30 THEN excluded.description ELSE todos.description END, " +
    "priority=CASE WHEN ?31 THEN excluded.priority ELSE todos.priority END, " +
    "status=CASE WHEN ?32 THEN excluded.status ELSE todos.status END, " +
    "tz=CASE WHEN ?33 THEN excluded.tz ELSE todos.tz END, " +
    "reminder_min=CASE WHEN ?34 THEN excluded.reminder_min ELSE todos.reminder_min END, " +
    "external_id=COALESCE(todos.external_id, excluded.external_id), " +
    "link=CASE WHEN ?35 THEN excluded.link ELSE todos.link END " +
    "WHERE excluded.updated_at >= todos.updated_at";

  const flags = [
    has(b, "time"), has(b, "repeat"), has(b, "repeatUntil"), has(b, "durationMin"),
    has(b, "allDay") || has(b, "all_day"), has(b, "endDate") || has(b, "end_date"),
    has(b, "description"), has(b, "priority"), has(b, "status"), has(b, "tz"),
    has(b, "reminderMin"), has(b, "link"),
  ].map((x) => (x ? 1 : 0));

  try {
    await env.DB.prepare(sql).bind(
      tid, userId, txt, v.done, b.deleted ? 1 : 0, created, updated,
      v.due_date, v.tag, v.emoji, v.time, v.repeat_rule, v.repeat_until, v.duration_min, v.all_day, v.end_date,
      v.description, v.priority, v.status, v.tz, v.reminder_min, externalId, v.link,
      ...flags
    ).run();
  } catch (e) {
    if (externalId) {
      const existing = await env.DB.prepare("SELECT * FROM todos WHERE external_id = ? AND user_id = ?").bind(externalId, userId).first();
      if (existing) return json(out(existing), 200, { "X-Idempotent-Replay": "true" });
    }
    throw e;
  }

  const row = await env.DB.prepare("SELECT * FROM todos WHERE id = ? AND user_id = ?").bind(tid, userId).first();
  await logActivity(env, userId, auth.actor, row.done ? "task.completed" : "task.created", "task", tid, { text: txt });
  await fireWebhooks(env, ctx, userId, "task.created", out(row));
  return json(out(row), 201);
}

async function todoGet(env, userId, id) {
  const row = await env.DB.prepare("SELECT * FROM todos WHERE id = ? AND user_id = ?").bind(id, userId).first();
  if (!row) return err("not_found", 404);
  const [withSubs] = await attachSubtasks(env, userId, [row]);
  return json(out(withSubs));
}

async function todoPatch(env, ctx, userId, id, b, auth) {
  if (!b) return err("bad_request");
  const row = await env.DB.prepare("SELECT * FROM todos WHERE id = ? AND user_id = ?").bind(id, userId).first();
  if (!row || row.deleted) return err("not_found", 404);

  const txt = typeof b.text === "string" ? b.text.trim().slice(0, MAX_TEXT) : row.text;
  if (!txt) return err("empty_text");
  const v = todoValues(b, Date.now(), row);
  const updated = Math.max(clampTime(b.updatedAt, Date.now()), row.updated_at);

  await env.DB.prepare(
    "UPDATE todos SET text = ?, done = ?, updated_at = ?, due_date = ?, tag = ?, emoji = ?, time = ?, " +
    "repeat_rule = ?, repeat_until = ?, duration_min = ?, all_day = ?, end_date = ?, description = ?, " +
    "priority = ?, status = ?, tz = ?, reminder_min = ?, link = ? WHERE id = ? AND user_id = ?"
  ).bind(txt, v.done, updated, v.due_date, v.tag, v.emoji, v.time, v.repeat_rule, v.repeat_until,
         v.duration_min, v.all_day, v.end_date, v.description, v.priority, v.status, v.tz, v.reminder_min, v.link, id, userId).run();

  const after = await env.DB.prepare("SELECT * FROM todos WHERE id = ? AND user_id = ?").bind(id, userId).first();
  const action = !row.done && after.done ? "task.completed" : "task.updated";
  await logActivity(env, userId, auth.actor, action, "task", id, { text: after.text });
  await fireWebhooks(env, ctx, userId, action, out(after));
  return json(out(after));
}

async function todoDelete(env, ctx, userId, id, auth) {
  const res = await env.DB.prepare("UPDATE todos SET deleted = 1, updated_at = ? WHERE id = ? AND user_id = ? AND deleted = 0")
    .bind(Date.now(), id, userId).run();
  if (!res.meta.changes) return err("not_found", 404);
  await logActivity(env, userId, auth.actor, "task.deleted", "task", id, null);
  await fireWebhooks(env, ctx, userId, "task.deleted", { id });
  return json({ ok: true });
}

async function todoBulk(env, ctx, userId, b, auth) {
  if (!b) return err("bad_request");
  const ids = Array.isArray(b.ids) ? b.ids.map(cleanId).filter(Boolean) : [];
  const action = b.action || "update";
  const now = Date.now();
  let changed = 0;

  if (action === "create" || Array.isArray(b.create)) {
    const list = Array.isArray(b.create) ? b.create : [];
    for (const item of list.slice(0, 200)) {
      const res = await todoCreate(env, ctx, new Request("https://x/", { method: "POST" }), item, auth);
      if (res.status < 300) changed++;
    }
  }

  if (ids.length) {
    if (action === "delete") {
      for (const id of ids) {
        const r = await env.DB.prepare("UPDATE todos SET deleted = 1, updated_at = ? WHERE id = ? AND user_id = ? AND deleted = 0").bind(now, id, userId).run();
        changed += r.meta.changes || 0;
      }
      await fireWebhooks(env, ctx, userId, "task.deleted", { ids });
    } else if (action === "complete" || action === "done" || action === "uncomplete" || action === "reopen") {
      const done = action === "complete" || action === "done" ? 1 : 0;
      const status = done ? "done" : "open";
      for (const id of ids) {
        const r = await env.DB.prepare("UPDATE todos SET done = ?, status = ?, updated_at = ? WHERE id = ? AND user_id = ? AND deleted = 0")
          .bind(done, status, now, id, userId).run();
        changed += r.meta.changes || 0;
      }
      await fireWebhooks(env, ctx, userId, done ? "task.completed" : "task.reopened", { ids });
    } else if (action === "archive") {
      for (const id of ids) {
        const r = await env.DB.prepare("UPDATE todos SET status = 'archived', updated_at = ? WHERE id = ? AND user_id = ? AND deleted = 0").bind(now, id, userId).run();
        changed += r.meta.changes || 0;
      }
      await fireWebhooks(env, ctx, userId, "task.archived", { ids });
    } else if (action === "move" || action === "set") {
      const tag = cleanId(b.category ?? b.tag) || "";
      const fields = b.fields && typeof b.fields === "object" ? b.fields : null;
      for (const id of ids) {
        if (fields) {
          const row = await env.DB.prepare("SELECT * FROM todos WHERE id = ? AND user_id = ?").bind(id, userId).first();
          if (!row || row.deleted) continue;
          const v = todoValues({ ...fields, tag: has(fields, "category") ? fields.category : tag || row.tag }, now, row);
          const r = await env.DB.prepare(
            "UPDATE todos SET tag = ?, priority = ?, due_date = ?, status = ?, done = ?, updated_at = ? WHERE id = ? AND user_id = ?"
          ).bind(v.tag, v.priority, v.due_date, v.status, v.done, now, id, userId).run();
          changed += r.meta.changes || 0;
        } else {
          const r = await env.DB.prepare("UPDATE todos SET tag = ?, updated_at = ? WHERE id = ? AND user_id = ? AND deleted = 0").bind(tag, now, id, userId).run();
          changed += r.meta.changes || 0;
        }
      }
      await fireWebhooks(env, ctx, userId, "task.updated", { ids, category: tag });
    } else if (Array.isArray(b.update)) {
      for (const patch of b.update.slice(0, 200)) {
        const id = cleanId(patch && patch.id);
        if (!id) continue;
        const res = await todoPatch(env, ctx, userId, id, patch, auth);
        if (res.status < 300) changed++;
      }
    }
  } else if (Array.isArray(b.update)) {
    for (const patch of b.update.slice(0, 200)) {
      const id = cleanId(patch && patch.id);
      if (!id) continue;
      const res = await todoPatch(env, ctx, userId, id, patch, auth);
      if (res.status < 300) changed++;
    }
  }

  await logActivity(env, userId, auth.actor, "task.bulk", "task", null, { action, count: changed });
  return json({ ok: true, action, changed });
}

/* ---------- المهام الفرعية ---------- */

async function subtasksList(env, userId, todoId) {
  const todo = await env.DB.prepare("SELECT id FROM todos WHERE id = ? AND user_id = ?").bind(todoId, userId).first();
  if (!todo) return err("not_found", 404);
  const { results } = await env.DB.prepare("SELECT * FROM subtasks WHERE user_id = ? AND todo_id = ? ORDER BY position, created_at").bind(userId, todoId).all();
  return json((results || []).map(subOut));
}

async function subtaskCreate(env, userId, todoId, b, auth) {
  const todo = await env.DB.prepare("SELECT id FROM todos WHERE id = ? AND user_id = ? AND deleted = 0").bind(todoId, userId).first();
  if (!todo) return err("not_found", 404);
  const txt = text(b && b.text, 200);
  if (!txt) return err("empty_text");
  const now = Date.now();
  const id = crypto.randomUUID();
  const pos = Number.isFinite(Number(b.position))
    ? Math.round(Number(b.position))
    : ((await env.DB.prepare("SELECT COALESCE(MAX(position), -1) AS m FROM subtasks WHERE user_id = ? AND todo_id = ?").bind(userId, todoId).first())?.m ?? -1) + 1;
  await env.DB.prepare("INSERT INTO subtasks (id, user_id, todo_id, text, done, position, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
    .bind(id, userId, todoId, txt, b.done ? 1 : 0, pos, now, now).run();
  await logActivity(env, userId, auth.actor, "subtask.created", "subtask", id, { todoId });
  return json(subOut(await env.DB.prepare("SELECT * FROM subtasks WHERE id = ? AND user_id = ?").bind(id, userId).first()), 201);
}

async function subtaskPatch(env, userId, id, b, auth) {
  const row = await env.DB.prepare("SELECT * FROM subtasks WHERE id = ? AND user_id = ?").bind(id, userId).first();
  if (!row) return err("not_found", 404);
  const txt = has(b, "text") ? text(b.text, 200) : row.text;
  if (!txt) return err("empty_text");
  const done = has(b, "done") ? (b.done ? 1 : 0) : row.done;
  const pos = has(b, "position") && Number.isFinite(Number(b.position)) ? Math.round(Number(b.position)) : row.position;
  await env.DB.prepare("UPDATE subtasks SET text = ?, done = ?, position = ?, updated_at = ? WHERE id = ? AND user_id = ?")
    .bind(txt, done, pos, Date.now(), id, userId).run();
  return json(subOut(await env.DB.prepare("SELECT * FROM subtasks WHERE id = ? AND user_id = ?").bind(id, userId).first()));
}

async function subtaskDelete(env, userId, id) {
  const r = await env.DB.prepare("DELETE FROM subtasks WHERE id = ? AND user_id = ?").bind(id, userId).run();
  if (!r.meta.changes) return err("not_found", 404);
  return json({ ok: true });
}

/* ================= التوكنات الشخصية ================= */

/* ---------- صفحة الدعوة /join/<code> ---------- */
// الرابط مش باب تاني للدخول: شايل نفس الكود اللي كان هيتكتب، والتسجيل هو اللي
// بيقرر. الصفحة بتقرا الحالة وبس، ومش بتعمل حساب ولا بتستهلك دعوة.
function joinPage(code, state) {
  const T = {
    open: { t: "أنت مدعو", b: "الرابط ده شايل دعوتك. الكود بيتحط لوحده وقت إنشاء الحساب.", ok: true },
    used: { t: "الدعوة دي اتستخدمت", b: "كل كود بيفتح حساب واحد بس، والكود ده خلص.", ok: false },
    expired: { t: "الدعوة دي انتهت", b: "أكواد الدعوة بتبطل بعد ميعادها. اطلب رابط جديد.", ok: false },
    revoked: { t: "الدعوة دي اتلغت", b: "اللي عمل الكود لغاه. اطلب رابط جديد.", ok: false },
    unknown: { t: "الدعوة مش معروفة", b: "الكود اللي في الرابط مش على السيرفر. راجع الرابط أو اطلب واحد جديد.", ok: false },
    bad: { t: "الرابط مش دعوة", b: "رابط الدعوة شكله /join/TD-XXXX-XXXX، والرابط ده مش كده.", ok: false },
  }[state] || null;
  const c = T || { t: "", b: "", ok: false };
  const esc = (v) => String(v).replace(/[&<>"']/g, (ch) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[ch]));
  const codeRow = code && c.ok
    ? `<div class="code">${esc(code)}</div>
       <a class="go" href="/?invite=${encodeURIComponent(code)}">أكمل من المتصفح</a>`
    : "";
  return `<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Tend</title>
<style>
:root{color-scheme:dark}
body{margin:0;min-height:100vh;display:grid;place-items:center;background:#0b0b0c;color:#f2f2f3;
     font-family:system-ui,-apple-system,"Segoe UI",Tahoma,sans-serif}
main{width:min(92vw,420px);padding:28px;border-radius:22px;background:#151517;border:1px solid #26262a;text-align:center}
h1{font-size:20px;margin:0 0 10px;font-weight:600}
p{font-size:14px;line-height:1.7;color:#a9a9b0;margin:0}
.code{margin:18px 0;padding:14px;border-radius:14px;background:#0f0f11;border:1px dashed #3a3a40;
      font:600 18px/1.2 ui-monospace,Menlo,monospace;letter-spacing:.06em;color:#f2f2f3;direction:ltr}
.go{display:inline-block;margin-top:6px;padding:12px 20px;border-radius:999px;background:#f2f2f3;color:#111;
    text-decoration:none;font-weight:600;font-size:14px}
</style></head><body><main><h1>${esc(c.t)}</h1><p>${esc(c.b)}</p>${codeRow}</main></body></html>`;
}

/* ---------- كود الدعوة: نفس موديل Futurity ---------- */
// نفس الأبجدية (Crockford: مفيش I ولا L ولا O ولا U)، ونفس الطول، وبادئة Tend.
const INVITE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
const INVITE_PREFIX = "TD";

function newInviteCode() {
  const bytes = crypto.getRandomValues(new Uint8Array(8));
  const chars = [...bytes].map((b) => INVITE_ALPHABET[b % 32]);
  return INVITE_PREFIX + "-" + chars.slice(0, 4).join("") + "-" + chars.slice(4).join("");
}

// "TD-7K3Q-9WXD" و "td 7k3q 9wxd" و "7K3Q9WXD" كلهم نفس الكود
function normalizeInvite(raw) {
  let code = String(raw == null ? "" : raw).toUpperCase().replace(/[\s-]/g, "");
  if (code.length === 10 && code.startsWith(INVITE_PREFIX)) code = code.slice(2);
  return code;
}

const inviteShapeOk = (c) => /^[0-9ABCDEFGHJKMNPQRSTVWXYZ]{8}$/.test(c);
const inviteHint = (code) => INVITE_PREFIX + "-" + code.slice(3, 7) + "-****";
const displayInvite = (code) => INVITE_PREFIX + "-" + String(code).slice(0, 4) + "-" + String(code).slice(4);

async function inviteRow(env, raw) {
  const code = normalizeInvite(raw);
  if (!inviteShapeOk(code)) return null;
  try {
    return await env.DB.prepare("SELECT * FROM invite_codes WHERE code_hash = ?").bind(await sha256Hex(code)).first();
  } catch (_) {
    return null;
  }
}

// بيرجع سبب الرفض أو null لو الكود سليم
function inviteProblem(row) {
  if (!row) return "invite_unknown";
  const now = Date.now();
  if (row.expires_at != null && row.expires_at <= now) return "invite_expired";
  if (row.revoked_at != null || row.uses >= row.max_uses) return "invite_exhausted";
  return null;
}

const INVITE_ERRORS = {
  invite_unknown: "كود الدعوة مش معروف",
  invite_expired: "كود الدعوة انتهت مدته",
  invite_exhausted: "كود الدعوة اتستخدم خلاص",
};

const TOKEN_PREFIX = "gt_";
const TOKEN_TTL_DAYS = 180;
const tokenOut = (r) => ({
  id: r.id, name: r.name, scopes: String(r.scopes || "").split(",").filter(Boolean),
  createdAt: r.created_at, lastUsedAt: r.last_used_at || null, revoked: !!r.revoked_at, revokedAt: r.revoked_at || null,
  expiresAt: r.expires_at || null,
});

async function tokensList(env, userId) {
  const { results } = await env.DB.prepare("SELECT * FROM api_tokens WHERE user_id = ? ORDER BY created_at DESC").bind(userId).all();
  return json((results || []).map(tokenOut));
}

async function mintToken(env, userId, name, scopes, days) {
  const value = TOKEN_PREFIX + Array.from(crypto.getRandomValues(new Uint8Array(24))).map((x) => x.toString(16).padStart(2, "0")).join("");
  const id = crypto.randomUUID();
  const now = Date.now();
  const ttl = Number.isFinite(Number(days)) && Number(days) > 0 ? Math.min(Math.round(Number(days)), 730) : TOKEN_TTL_DAYS;
  const expires = now + ttl * 24 * 3600 * 1000;
  await env.DB.prepare("INSERT INTO api_tokens (id, user_id, name, token_hash, scopes, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?)")
    .bind(id, userId, name, await sha256Hex(value), scopes.join(","), now, expires).run();
  return { id, name, scopes, token: value, createdAt: now, expiresAt: expires };
}

async function tokensCreate(env, userId, b, auth) {
  const name = text(b && b.name, 60) || "Token";
  const rawScopes = Array.isArray(b && b.scopes) ? b.scopes : String((b && b.scopes) || "read,write").split(",");
  const scopes = rawScopes.map((s) => String(s).trim().toLowerCase()).filter((s) => s === "read" || s === "write");
  if (!scopes.length) return err("bad_scopes");
  const t = await mintToken(env, userId, name, scopes, b && b.expiresInDays);
  await logActivity(env, userId, auth.actor, "token.created", "token", t.id, { name, scopes });
  return json(t, 201);
}

async function tokensRevoke(env, userId, id, auth) {
  const row = await env.DB.prepare("SELECT * FROM api_tokens WHERE id = ? AND user_id = ?").bind(id, userId).first();
  if (!row) return err("not_found", 404);
  if (!row.revoked_at) {
    await env.DB.prepare("UPDATE api_tokens SET revoked_at = ? WHERE id = ? AND user_id = ?").bind(Date.now(), id, userId).run();
    await logActivity(env, userId, auth.actor, "token.revoked", "token", id, { name: row.name });
  }
  return json({ ok: true, id });
}

async function tokensRevokeAll(env, userId, auth) {
  const now = Date.now();
  const r = await env.DB.prepare("UPDATE api_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL").bind(now, userId).run();
  await logActivity(env, userId, auth.actor, "token.revoked_all", "token", null, { count: r.meta.changes || 0 });
  return json({ ok: true, revoked: r.meta.changes || 0 });
}

/* ================= إحصائيات، نشاط، تصدير واستيراد ================= */

const dayKey = (ms) => new Date(ms).toISOString().slice(0, 10);

async function stats(env, userId, url) {
  const days = Math.min(Math.max(Number(url.searchParams.get("days")) || 30, 1), 365);
  const { results: rows } = await env.DB.prepare("SELECT * FROM todos WHERE user_id = ? AND deleted = 0").bind(userId).all();
  const cats = await categoriesList(env, userId);
  const now = Date.now();
  const since = now - days * 24 * 3600 * 1000;

  const total = rows.length;
  const done = rows.filter((r) => r.done).length;
  const archived = rows.filter((r) => r.status === "archived").length;
  const open = total - done - archived;

  const byCategory = {};
  for (const c of cats) byCategory[c.id] = { id: c.id, name: c.name, color: c.color, open: 0, done: 0, total: 0 };
  byCategory[""] = { id: "", name: "بدون تصنيف", color: "#5F5F5F", open: 0, done: 0, total: 0 };
  for (const r of rows) {
    const key = byCategory[r.tag] ? r.tag : "";
    byCategory[key].total++;
    if (r.done) byCategory[key].done++; else byCategory[key].open++;
  }

  const perDay = {};
  for (let i = days - 1; i >= 0; i--) perDay[dayKey(now - i * 24 * 3600 * 1000)] = 0;
  for (const r of rows) {
    if (!r.done || r.updated_at < since) continue;
    const k = dayKey(r.updated_at);
    if (k in perDay) perDay[k]++;
  }

  const allDoneDays = new Set();
  for (const r of rows) if (r.done) allDoneDays.add(dayKey(r.updated_at));
  let streak = 0;
  let cursor = now;
  if (!allDoneDays.has(dayKey(now))) cursor = now - 24 * 3600 * 1000;
  while (allDoneDays.has(dayKey(cursor))) { streak++; cursor -= 24 * 3600 * 1000; }

  const week = Object.entries(perDay).slice(-7).map(([day, count]) => ({ day, count }));
  return json({
    total, open, done, archived,
    completionRate: total ? Math.round((done / total) * 100) : 0,
    streak,
    days,
    perDay: Object.entries(perDay).map(([day, count]) => ({ day, count })),
    week,
    byCategory: Object.values(byCategory).filter((c) => c.total > 0 || c.id),
    updatedAt: now,
  });
}

async function activityList(env, userId, url) {
  const limit = Math.min(Math.max(Number(url.searchParams.get("limit")) || 100, 1), 500);
  const offset = Math.max(Number(url.searchParams.get("offset")) || 0, 0);
  const { results } = await env.DB.prepare("SELECT * FROM activity WHERE user_id = ? ORDER BY ts DESC LIMIT ? OFFSET ?").bind(userId, limit, offset).all();
  return json((results || []).map((r) => ({
    id: r.id, ts: r.ts, actor: r.actor, action: r.action, entity: r.entity, entityId: r.entity_id,
    detail: r.detail ? safeParse(r.detail) : null,
  })));
}

const safeParse = (s) => { try { return JSON.parse(s); } catch { return s; } };

async function exportData(env, userId, url) {
  const format = (url.searchParams.get("format") || "json").toLowerCase();
  const { results: rows } = await env.DB.prepare("SELECT * FROM todos WHERE user_id = ? ORDER BY created_at").bind(userId).all();
  const cats = await categoriesList(env, userId);
  const tasks = (rows || []).map(out);
  if (format === "csv") {
    const head = ["id", "text", "description", "category", "status", "priority", "dueDate", "time", "tz", "durationMin", "allDay", "endDate", "repeat", "repeatUntil", "link", "createdAt", "updatedAt", "deleted"];
    const esc = (v) => {
      const s = v == null ? "" : String(v);
      return /[",\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
    };
    const lines = [head.join(",")];
    for (const t of tasks) lines.push(head.map((k) => esc(t[k])).join(","));
    return new Response("\uFEFF" + lines.join("\n"), {
      headers: { "Content-Type": "text/csv; charset=utf-8", "Content-Disposition": 'attachment; filename="glasstodo.csv"', ...CORS },
    });
  }
  return new Response(JSON.stringify({ version: 2, exportedAt: Date.now(), categories: cats, tasks }, null, 2), {
    headers: { "Content-Type": "application/json; charset=utf-8", "Content-Disposition": 'attachment; filename="glasstodo.json"', ...CORS },
  });
}

async function importData(env, userId, b, auth) {
  if (!b) return err("bad_request");
  const cats = Array.isArray(b.categories) ? b.categories : [];
  const tasks = Array.isArray(b.tasks) ? b.tasks : Array.isArray(b.items) ? b.items : [];
  let createdCats = 0, createdTasks = 0, updatedTasks = 0, skipped = 0;

  for (const c of cats.slice(0, 200)) {
    const id = cleanId(c && c.id) || slugify(c && c.name);
    const name = text(c && c.name, 60);
    if (!name) { skipped++; continue; }
    const existing = await env.DB.prepare("SELECT * FROM categories WHERE id = ? AND user_id = ?").bind(id, userId).first();
    if (existing) {
      await env.DB.prepare("UPDATE categories SET name = ?, color = ?, icon = ?, position = ?, deleted = 0, updated_at = ? WHERE id = ? AND user_id = ?")
        .bind(name, cleanColor(c.color) || existing.color, cleanEmoji(c.icon), Number.isFinite(Number(c.position)) ? Math.round(Number(c.position)) : existing.position, Date.now(), id, userId).run();
    } else {
      const now = Date.now();
      await env.DB.prepare("INSERT INTO categories (id, user_id, name, color, icon, position, deleted, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)")
        .bind(id, userId, name, cleanColor(c.color) || CAT_COLORS[createdCats % CAT_COLORS.length], cleanEmoji(c.icon), Number.isFinite(Number(c.position)) ? Math.round(Number(c.position)) : createdCats, now, now).run();
      createdCats++;
    }
  }

  for (const t of tasks.slice(0, 2000)) {
    if (!t || typeof t.text !== "string") { skipped++; continue; }
    const id = cleanId(t.id) || crypto.randomUUID();
    const existing = await env.DB.prepare("SELECT * FROM todos WHERE id = ? AND user_id = ?").bind(id, userId).first();
    if (existing && Number(t.updatedAt || 0) <= existing.updated_at) { skipped++; continue; }
    const res = await todoCreate(env, null, new Request("https://x/", { method: "POST" }), { ...t, id }, auth);
    if (res.status >= 300) { skipped++; continue; }
    if (existing) updatedTasks++; else createdTasks++;
  }
  await logActivity(env, userId, auth.actor, "data.imported", "data", null, { createdCats, createdTasks, updatedTasks, skipped });
  return json({ ok: true, createdCategories: createdCats, createdTasks, updatedTasks, skipped });
}

/* ================= الويبهوكس ================= */

const hookOut = (r) => ({
  id: r.id, url: r.url, events: String(r.events || "*").split(",").filter(Boolean),
  active: !!r.active, createdAt: r.created_at, lastStatus: r.last_status ?? null, lastFiredAt: r.last_fired_at ?? null,
  secretSet: !!r.secret,
});

async function webhooksList(env, userId) {
  const { results } = await env.DB.prepare("SELECT * FROM webhooks WHERE user_id = ? ORDER BY created_at DESC").bind(userId).all();
  return json((results || []).map(hookOut));
}

async function webhooksCreate(env, userId, b, auth) {
  const url = cleanUrl(b && b.url);
  if (!url) return err("bad_url");
  const events = Array.isArray(b.events) && b.events.length ? b.events.join(",") : "*";
  const secret = text(b.secret, 100) || "whsec_" + Array.from(crypto.getRandomValues(new Uint8Array(16))).map((x) => x.toString(16).padStart(2, "0")).join("");
  const id = crypto.randomUUID();
  await env.DB.prepare("INSERT INTO webhooks (id, user_id, url, secret, events, active, created_at) VALUES (?, ?, ?, ?, ?, 1, ?)")
    .bind(id, userId, url, secret, events, Date.now()).run();
  await logActivity(env, userId, auth.actor, "webhook.created", "webhook", id, { url, events });
  return json({ ...hookOut(await env.DB.prepare("SELECT * FROM webhooks WHERE id = ? AND user_id = ?").bind(id, userId).first()), secret }, 201);
}

async function webhooksDelete(env, userId, id, auth) {
  const r = await env.DB.prepare("DELETE FROM webhooks WHERE id = ? AND user_id = ?").bind(id, userId).run();
  if (!r.meta.changes) return err("not_found", 404);
  await logActivity(env, userId, auth.actor, "webhook.deleted", "webhook", id, null);
  return json({ ok: true });
}

/* ================= المرفقات الصغيرة ================= */

const attOut = (r) => ({ id: r.id, todoId: r.todo_id, filename: r.filename, mime: r.mime, size: Number(r.size || 0), createdAt: r.created_at, url: "/attachments/" + r.id });

// الأنواع اللي بنخزّنها ونعرضها زي ما هي. أي حاجة تانية بتتحوّل application/octet-stream
// وبتتحمّل مش بتتعرض — HTML/SVG مرفوع ممكن ينفّذ سكريبت على نفس الأصل.
const SAFE_MIME = new Set(["image/png", "image/jpeg", "image/gif", "image/webp", "application/pdf", "text/plain", "text/csv", "application/json"]);
const safeMime = (m) => (SAFE_MIME.has(String(m || "").toLowerCase()) ? String(m).toLowerCase() : "application/octet-stream");

async function attachmentsList(env, userId, todoId) {
  const todo = await env.DB.prepare("SELECT id FROM todos WHERE id = ? AND user_id = ?").bind(todoId, userId).first();
  if (!todo) return err("not_found", 404);
  const { results } = await env.DB.prepare("SELECT id, todo_id, filename, mime, size, created_at FROM attachments WHERE user_id = ? AND todo_id = ? ORDER BY created_at").bind(userId, todoId).all();
  return json((results || []).map(attOut));
}

async function attachmentCreate(env, userId, todoId, b, auth) {
  const todo = await env.DB.prepare("SELECT id FROM todos WHERE id = ? AND user_id = ? AND deleted = 0").bind(todoId, userId).first();
  if (!todo) return err("not_found", 404);
  const filename = text(b && b.filename, 120);
  const data = typeof (b && b.data) === "string" ? b.data : "";
  if (!filename || !data) return err("bad_request");
  const size = Math.floor((data.length * 3) / 4);
  if (size > MAX_ATTACH) return err("too_large", 413);
  const id = crypto.randomUUID();
  await env.DB.prepare("INSERT INTO attachments (id, user_id, todo_id, filename, mime, size, data, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")
    .bind(id, userId, todoId, filename, safeMime(b.mime), size, data, Date.now()).run();
  await logActivity(env, userId, auth.actor, "attachment.added", "attachment", id, { todoId, filename, size });
  return json(attOut(await env.DB.prepare("SELECT id, todo_id, filename, mime, size, created_at FROM attachments WHERE id = ? AND user_id = ?").bind(id, userId).first()), 201);
}

async function attachmentGet(env, userId, id) {
  const r = await env.DB.prepare("SELECT * FROM attachments WHERE id = ? AND user_id = ?").bind(id, userId).first();
  if (!r) return err("not_found", 404);
  const bin = Uint8Array.from(atob(r.data), (c) => c.charCodeAt(0));
  const name = String(r.filename).replace(/["\\\r\n]/g, "");
  return new Response(bin, {
    headers: {
      "Content-Type": safeMime(r.mime),
      "Content-Disposition": 'attachment; filename="' + name + '"',
      "X-Content-Type-Options": "nosniff",
      "Content-Security-Policy": "default-src 'none'; sandbox",
      "Cache-Control": "private, max-age=300",
      ...CORS,
    },
  });
}

async function attachmentDelete(env, userId, id) {
  const r = await env.DB.prepare("DELETE FROM attachments WHERE id = ? AND user_id = ?").bind(id, userId).run();
  if (!r.meta.changes) return err("not_found", 404);
  return json({ ok: true });
}

/* ================= الحسابات ================= */

const MIN_PASSWORD = 8;
const MAX_PASSWORD = 200;

async function signupUser(env, b) {
  const username = cleanUsername(b && b.username);
  if (!username) return { error: err("bad_username", 400) };
  const password = typeof (b && b.password) === "string" ? b.password : "";
  if (password.length < MIN_PASSWORD || password.length > MAX_PASSWORD) return { error: err("weak_password", 400) };
  const taken = await env.DB.prepare("SELECT id FROM users WHERE username_lower = ?").bind(username).first();
  if (taken) return { error: err("username_taken", 409) };
  const id = "u_" + toHex(crypto.getRandomValues(new Uint8Array(10)));
  const p = await makePassword(env, password);
  const now = Date.now();
  const display = text(b && (b.displayName || b.name), 40) || username;
  await env.DB.prepare(
    "INSERT INTO users (id, username, username_lower, display_name, pass_hash, pass_salt, pass_algo, created_at, updated_at, disabled) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)"
  ).bind(id, username, username, display, p.hash, p.salt, p.algo, now, now).run();
  const user = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(id).first();
  return { user };
}

async function findUserByLogin(env, username) {
  const key = String(username || "").trim().toLowerCase();
  if (!key) return null;
  return env.DB.prepare("SELECT * FROM users WHERE username_lower = ?").bind(key).first();
}

/* ================= وصف الـ API ================= */

function openapi(url) {
  const origin = url.origin;
  const task = {
    type: "object",
    properties: {
      id: { type: "string" }, text: { type: "string" }, description: { type: "string" },
      done: { type: "boolean" }, deleted: { type: "boolean" },
      category: { type: "string", description: "id التصنيف" },
      emoji: { type: "string" }, dueDate: { type: "string", nullable: true, example: "2026-12-24" },
      time: { type: "string", nullable: true, example: "09:30" },
      tz: { type: "string", nullable: true, example: "Africa/Cairo" },
      endDate: { type: "string", nullable: true }, durationMin: { type: "integer", nullable: true },
      allDay: { type: "boolean" }, priority: { type: "integer", minimum: 0, maximum: 3 },
      status: { type: "string", enum: ["open", "done", "archived"] },
      repeat: { type: "string", nullable: true, description: "all | daily | count:N | dow:1,3,5 | weekly:1,3 | monthly:15" },
      repeatUntil: { type: "string", nullable: true }, reminderMin: { type: "integer", nullable: true },
      link: { type: "string", nullable: true }, externalId: { type: "string", nullable: true },
      createdAt: { type: "integer" }, updatedAt: { type: "integer" },
    },
  };
  const category = {
    type: "object",
    properties: {
      id: { type: "string" }, name: { type: "string" }, color: { type: "string", example: "#7C9CF5" },
      icon: { type: "string", example: "📚" }, position: { type: "integer" },
      createdAt: { type: "integer" }, updatedAt: { type: "integer" },
    },
  };
  const errResp = { description: "خطأ", content: { "application/json": { schema: { type: "object", properties: { error: { type: "string" } } } } } };
  const jsonBody = (schema) => ({ required: true, content: { "application/json": { schema } } });
  const okJson = (schema) => ({ description: "تمام", content: { "application/json": { schema } } });
  const creds = {
    type: "object",
    required: ["username", "password"],
    properties: {
      username: { type: "string", example: "abdullah" },
      password: { type: "string", description: "٨ حروف على الأقل" },
      displayName: { type: "string" },
      token: { type: "boolean", description: "لو true بيرجع توكن جاهز للتطبيق مع الرد" },
    },
  };

  return {
    openapi: "3.1.0",
    info: {
      title: "GlassTodo API",
      version: "3.0.0",
      description:
        "API المهام والتصنيفات على Cloudflare Worker + D1، بحسابات منفصلة. " +
        "المصادقة: كوكي جلسة من صفحة الويب، أو Authorization: Bearer <Personal Access Token>، " +
        "أو كلمة سر المزامنة القديمة (بتفتح حساب صاحب النسخة القديمة بس). " +
        "كل حساب بيشوف بياناته هو بس — التوكن بتاع حساب عمره ما يوصل لبيانات حساب تاني.",
    },
    servers: [{ url: origin }],
    components: {
      securitySchemes: { bearerAuth: { type: "http", scheme: "bearer" } },
      schemas: { Task: task, Category: category, Error: { type: "object", properties: { error: { type: "string" } } } },
    },
    paths: {
      "/auth/signup": {
        post: { summary: "حساب جديد", security: [], requestBody: jsonBody(creds), responses: { 201: okJson({ type: "object" }), 409: errResp } },
      },
      "/auth/login": {
        post: { summary: "دخول — بيرجع توكن لو الطلب فيه token: true", security: [], requestBody: jsonBody(creds), responses: { 200: okJson({ type: "object" }), 401: errResp, 429: errResp } },
      },
      "/auth/logout": { post: { summary: "خروج", responses: { 200: okJson({ type: "object" }) } } },
      "/auth/me": { get: { summary: "الحساب الحالي", security: [{ bearerAuth: [] }], responses: { 200: okJson({ type: "object" }), 401: errResp } } },
      "/auth/password": {
        post: {
          summary: "تغيير الباسورد (بيلغي كل الجلسات والتوكنات التانية)",
          requestBody: jsonBody({ type: "object", required: ["current", "new"], properties: { current: { type: "string" }, new: { type: "string" } } }),
          responses: { 200: okJson({ type: "object" }), 401: errResp },
        },
      },
      "/todos": {
        get: {
          summary: "كل المهام",
          security: [{ bearerAuth: [] }],
          parameters: [
            { name: "category", in: "query", schema: { type: "string" }, description: "id التصنيف" },
            { name: "status", in: "query", schema: { type: "string", enum: ["open", "done", "archived"] } },
            { name: "q", in: "query", schema: { type: "string" }, description: "بحث في العنوان والوصف" },
            { name: "due_from", in: "query", schema: { type: "string" } },
            { name: "due_to", in: "query", schema: { type: "string" } },
            { name: "done", in: "query", schema: { type: "string", enum: ["0", "1"] } },
            { name: "include_deleted", in: "query", schema: { type: "string", enum: ["0", "1"] } },
            { name: "with", in: "query", schema: { type: "string", enum: ["subtasks"] } },
            { name: "limit", in: "query", schema: { type: "integer" } },
            { name: "offset", in: "query", schema: { type: "integer" } },
          ],
          responses: { 200: okJson({ type: "array", items: { $ref: "#/components/schemas/Task" } }), 401: errResp },
        },
        post: {
          summary: "إنشاء مهمة (أو تحديثها لو نفس الـ id) — external_id بيمنع التكرار",
          security: [{ bearerAuth: [] }],
          requestBody: jsonBody({
            type: "object",
            required: ["text"],
            properties: {
              ...task.properties,
              externalId: { type: "string", description: "مفتاح منع التكرار؛ نفس القيمة مرتين = مهمة واحدة" },
            },
          }),
          responses: {
            201: okJson({ $ref: "#/components/schemas/Task" }),
            200: { description: "نفس المهمة موجودة بالفعل (X-Idempotent-Replay: true)", content: { "application/json": { schema: { $ref: "#/components/schemas/Task" } } } },
          },
        },
      },
      "/todos/{id}": {
        get: { summary: "مهمة واحدة", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ $ref: "#/components/schemas/Task" }), 404: errResp } },
        patch: {
          summary: "تعديل جزئي",
          security: [{ bearerAuth: [] }],
          parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }],
          requestBody: jsonBody({ type: "object", properties: task.properties }),
          responses: { 200: okJson({ $ref: "#/components/schemas/Task" }), 404: errResp },
        },
        delete: { summary: "حذف", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }), 404: errResp } },
      },
      "/todos/bulk": {
        post: {
          summary: "تعديل جماعي",
          security: [{ bearerAuth: [] }],
          requestBody: jsonBody({
            type: "object",
            properties: {
              action: { type: "string", enum: ["complete", "uncomplete", "delete", "archive", "move", "update"] },
              ids: { type: "array", items: { type: "string" } },
              category: { type: "string" },
              fields: { type: "object" },
              create: { type: "array", items: { $ref: "#/components/schemas/Task" } },
              update: { type: "array", items: { $ref: "#/components/schemas/Task" } },
            },
          }),
          responses: { 200: okJson({ type: "object", properties: { ok: { type: "boolean" }, changed: { type: "integer" } } }) },
        },
      },
      "/todos/{id}/subtasks": {
        get: { summary: "خطوات المهمة", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "array", items: { type: "object" } }) } },
        post: {
          summary: "إضافة خطوة",
          security: [{ bearerAuth: [] }],
          parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }],
          requestBody: jsonBody({ type: "object", required: ["text"], properties: { text: { type: "string" }, done: { type: "boolean" }, position: { type: "integer" } } }),
          responses: { 201: okJson({ type: "object" }) },
        },
      },
      "/subtasks/{id}": {
        patch: { summary: "تعديل خطوة", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], requestBody: jsonBody({ type: "object", properties: { text: { type: "string" }, done: { type: "boolean" }, position: { type: "integer" } } }), responses: { 200: okJson({ type: "object" }) } },
        delete: { summary: "حذف خطوة", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }) } },
      },
      "/categories": {
        get: { summary: "التصنيفات", security: [{ bearerAuth: [] }], responses: { 200: okJson({ type: "array", items: { $ref: "#/components/schemas/Category" } }) } },
        post: {
          summary: "إضافة تصنيف",
          security: [{ bearerAuth: [] }],
          requestBody: jsonBody({ type: "object", required: ["name"], properties: { name: { type: "string" }, color: { type: "string" }, icon: { type: "string" }, position: { type: "integer" }, id: { type: "string" } } }),
          responses: { 201: okJson({ $ref: "#/components/schemas/Category" }) },
        },
      },
      "/categories/{id}": {
        patch: { summary: "تعديل تصنيف", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], requestBody: jsonBody({ type: "object", properties: { name: { type: "string" }, color: { type: "string" }, icon: { type: "string" }, position: { type: "integer" } } }), responses: { 200: okJson({ $ref: "#/components/schemas/Category" }) } },
        delete: { summary: "حذف تصنيف", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }, { name: "reassign", in: "query", schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }) } },
      },
      "/categories/reorder": {
        post: { summary: "ترتيب التصنيفات", security: [{ bearerAuth: [] }], requestBody: jsonBody({ type: "object", required: ["order"], properties: { order: { type: "array", items: { type: "string" } } } }), responses: { 200: okJson({ type: "array", items: { $ref: "#/components/schemas/Category" } }) } },
      },
      "/tokens": {
        get: { summary: "التوكنات (بدون القيم)", security: [{ bearerAuth: [] }], responses: { 200: okJson({ type: "array", items: { type: "object" } }), 403: errResp } },
        post: {
          summary: "إنشاء توكن شخصي — القيمة بترجع مرة واحدة بس",
          security: [{ bearerAuth: [] }],
          requestBody: jsonBody({ type: "object", properties: { name: { type: "string" }, scopes: { type: "array", items: { type: "string", enum: ["read", "write"] } }, expiresInDays: { type: "integer" } } }),
          responses: { 201: okJson({ type: "object", properties: { id: { type: "string" }, token: { type: "string" }, scopes: { type: "array", items: { type: "string" } } } }) },
        },
      },
      "/tokens/revoke-all": { post: { summary: "إلغاء كل التوكنات", security: [{ bearerAuth: [] }], responses: { 200: okJson({ type: "object" }) } } },
      "/tokens/{id}": {
        delete: { summary: "إلغاء توكن", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }) } },
      },
      "/stats": { get: { summary: "إحصائيات وسلسلة إنجاز", security: [{ bearerAuth: [] }], parameters: [{ name: "days", in: "query", schema: { type: "integer" } }], responses: { 200: okJson({ type: "object" }) } } },
      "/activity": { get: { summary: "سجل النشاط", security: [{ bearerAuth: [] }], parameters: [{ name: "limit", in: "query", schema: { type: "integer" } }], responses: { 200: okJson({ type: "array", items: { type: "object" } }) } } },
      "/export": { get: { summary: "تصدير", security: [{ bearerAuth: [] }], parameters: [{ name: "format", in: "query", schema: { type: "string", enum: ["json", "csv"] } }], responses: { 200: { description: "ملف" } } } },
      "/import": { post: { summary: "استيراد", security: [{ bearerAuth: [] }], requestBody: jsonBody({ type: "object", properties: { tasks: { type: "array", items: { $ref: "#/components/schemas/Task" } }, categories: { type: "array", items: { $ref: "#/components/schemas/Category" } } } }), responses: { 200: okJson({ type: "object" }) } } },
      "/webhooks": {
        get: { summary: "الويبهوكس", security: [{ bearerAuth: [] }], responses: { 200: okJson({ type: "array", items: { type: "object" } }) } },
        post: { summary: "إضافة ويبهوك", security: [{ bearerAuth: [] }], requestBody: jsonBody({ type: "object", required: ["url"], properties: { url: { type: "string" }, events: { type: "array", items: { type: "string" } } } }), responses: { 201: okJson({ type: "object" }) } },
      },
      "/webhooks/{id}": { delete: { summary: "حذف ويبهوك", security: [{ bearerAuth: [] }], parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }) } } },
    },
  };
}

/* ================= الراوتر ================= */

const MAX_BODY = 1024 * 1024;

async function readJson(request) {
  const len = Number(request.headers.get("Content-Length") || 0);
  if (len > MAX_BODY) return { tooLarge: true };
  const raw = await request.text();
  if (raw.length > MAX_BODY) return { tooLarge: true };
  if (!raw) return { body: null };
  try { return { body: JSON.parse(raw) }; } catch { return { body: null, bad: true }; }
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const method = request.method;
    const p = url.pathname.replace(/\/+$/, "") || "/";

    if (method === "OPTIONS") {
      const h = { ...CORS };
      const origin = request.headers.get("Origin");
      if (origin && origin === url.origin) {
        h["Access-Control-Allow-Origin"] = origin;
        h["Vary"] = "Origin";
      }
      return new Response(null, { status: 204, headers: h });
    }

    const res = await route(request, env, ctx, url, p, method);

    // CORS: بس من نفس الموقع. أي أصل تاني مش بياخد هيدر، فالمتصفح بيمنع القراءة.
    const headers = new Headers(res.headers);
    headers.delete("Access-Control-Allow-Origin");
    const origin = request.headers.get("Origin");
    if (origin && origin === url.origin) {
      headers.set("Access-Control-Allow-Origin", origin);
      headers.set("Vary", "Origin");
    }
    return new Response(res.body, { status: res.status, headers });
  },

  // كرون: تذكيرات الويب بوش (Web Push) — كل دقيقة
  async scheduled(event, env, ctx) {
    ctx.waitUntil(pushTick(env));
  },
};

async function route(request, env, ctx, url, p, method) {
  try {
    if (p === "/openapi.json") return json(openapi(url));
    if (p === "/health") return json({ ok: true, time: Date.now() });

    // صفحة الدعوة: الرابط شايل الكود، والقرار كله عند التسجيل نفسه
    const jm = /^\/join\/([^/]*)\/?$/.exec(p);
    if (jm && method === "GET") {
      let raw = "";
      try { raw = decodeURIComponent(jm[1]); } catch (_) { raw = jm[1]; }
      const norm = normalizeInvite(raw);
      const shape = inviteShapeOk(norm);
      let state = "bad";
      if (shape) {
        const row = await inviteRow(env, norm);
        if (!row) state = "unknown";
        else {
          const problem = inviteProblem(row);
          // نفس ترتيب الفحص اللي في التسجيل، بس بأسماء الصفحة
          state = problem === "invite_expired" ? "expired"
            : problem === "invite_exhausted" ? (row.revoked_at != null ? "revoked" : "used")
            : "open";
        }
      }
      return new Response(joinPage(displayInvite(shape ? norm : ""), state), {
        headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" },
      });
    }

    /* ---------- الحسابات ---------- */
    if (p === "/auth/signup" && method === "POST") {
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      const sip = request.headers.get("CF-Connecting-IP") || "?";
      const skey = "signup|" + sip;
      if (await throttleBlocked(env, skey)) return err("too_many_attempts", 429);
      await throttleFail(env, skey, 8);
      const invCode = body && (body.invite != null ? body.invite : body.code);
      // كود من أكواد Futurity-style؟ لو موجود، هو اللي بيحكم
      const irow = await inviteRow(env, invCode);
      if (irow) {
        const problem = inviteProblem(irow);
        if (problem) return json({ error: problem, message: INVITE_ERRORS[problem] }, 403);
      }
      const inv = irow ? "ok" : await inviteCheck(env, invCode);
      if (inv === "unset") return json({ error: "signup_closed", message: "التسجيل مقفول دلوقتي" }, 403);
      if (inv === "missing") return json({ error: "invite_required", message: "محتاج كود الدعوة" }, 400);
      if (inv === "bad") return json({ error: "invite_invalid", message: "كود الدعوة غلط" }, 403);
      if (inv === "used") return json({ error: "invite_used", message: "كود الدعوة ده اتستخدم خلاص" }, 403);
      await ensureOwner(env);
      // بنحجز الكود قبل إنشاء الحساب: مفيش اتنين ياخدوا نفس الكود في نفس اللحظة
      const held = irow ? null : await inviteReserve(env, invCode);
      if (!irow && !held) return json({ error: "invite_used", message: "كود الدعوة ده اتستخدم خلاص" }, 403);
      const r = await signupUser(env, body);
      if (r.error) {
        if (held) await inviteRelease(env, held);
        return r.error;
      }
      if (irow) {
        // بنستهلك الدعوة بشرط إنها لسه مفتوحة، عشان اتنين ما ياخدوهاش في نفس اللحظة
        const spent = await env.DB.prepare(
          "UPDATE invite_codes SET uses = uses + 1, used_by = ?, used_at = ? WHERE id = ? AND revoked_at IS NULL AND uses < max_uses AND (expires_at IS NULL OR expires_at > ?)"
        ).bind(r.user.id, Date.now(), irow.id, Date.now()).run();
        if (!spent.meta || spent.meta.changes !== 1) {
          try { await env.DB.prepare("DELETE FROM users WHERE id = ?").bind(r.user.id).run(); } catch (_) {}
          return json({ error: "invite_exhausted", message: INVITE_ERRORS.invite_exhausted }, 403);
        }
      } else {
        await inviteClaim(env, held, r.user.id);
      }
      // كود الصفحة بيتشال بعد الاستخدام، فاللي عايز يدخل تاني محتاج كود جديد
      const stored = await inviteWant(env);
      if (stored && stored.source === "page") {
        try { await env.DB.prepare("DELETE FROM app_settings WHERE key = 'invite_hash'").bind().run(); } catch (_) {}
      }
      const raw = await createSession(env, r.user.id, request.headers.get("User-Agent"));
      const outBody = { user: userOut(r.user) };
      if (body && body.token) outBody.token = (await mintToken(env, r.user.id, "App sign-in", ["read", "write"])).token;
      return json(outBody, 201, { "Set-Cookie": sessionCookie(raw) });
    }

    if (p === "/auth/login" && method === "POST") {
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      await ensureOwner(env);
      const ip = request.headers.get("CF-Connecting-IP") || "";
      const username = String((body && body.username) || "").trim().toLowerCase();
      const password = typeof (body && body.password) === "string" ? body.password : "";
      if (!username || !password) return err("bad_request");
      const key = throttleKey(username, ip);
      if (await throttleBlocked(env, key)) return err("too_many_attempts", 429);
      const row = await findUserByLogin(env, username);
      if (!row) {
        // نفس تكلفة PBKDF2 بالظبط، علشان التوقيت ما يقولش مين عنده حساب
        await deriveHash(env, password, DUMMY_SALT, iterationsOf(env), !!env.PASS_PEPPER);
      }
      const ok = !!row && !row.disabled && (await checkPassword(env, password, row));
      if (!ok) {
        await throttleFail(env, key);
        return err("invalid_credentials", 401);
      }
      await throttleClear(env, key);
      // صاحب النسخة القديمة بقى له توكن حقيقي على التليفون: كلمة السر القديمة تتقفل
      if (row.id === OWNER_USER_ID && body && body.token) {
        try {
          await env.DB.prepare("UPDATE users SET legacy_ok = 0 WHERE id = ?").bind(OWNER_USER_ID).run();
        } catch (_) {}
      }
      const raw = await createSession(env, row.id, request.headers.get("User-Agent"));
      const outBody = { user: userOut(row) };
      if (body && body.token) outBody.token = (await mintToken(env, row.id, "App sign-in", ["read", "write"])).token;
      return json(outBody, 200, { "Set-Cookie": sessionCookie(raw) });
    }

    if (p === "/auth/logout" && method === "POST") {
      const raw = cookieValue(request, SESSION_COOKIE);
      if (raw) {
        try { await env.DB.prepare("DELETE FROM sessions WHERE id = ?").bind(await sha256Hex(raw)).run(); } catch (_) {}
      }
      return json({ ok: true }, 200, { "Set-Cookie": clearCookie() });
    }

    if (p === "/profile/avatar") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err(auth.blocked ? "too_many_attempts" : "unauthorized", auth.blocked ? 429 : 401);
      if (method === "GET") {
        const row = await env.DB.prepare("SELECT mime, data, size, updated_at FROM avatars WHERE user_id = ?").bind(auth.userId).first();
        if (!row) return err("not_found", 404);
        const bin = Uint8Array.from(atob(row.data), (c) => c.charCodeAt(0));
        return new Response(bin, {
          status: 200,
          headers: {
            "Content-Type": row.mime,
            "Content-Length": String(bin.byteLength),
            "Cache-Control": "private, no-cache",
            ETag: '"' + row.updated_at + "-" + row.size + '"',
            "X-GT-Avatar-Updated": String(row.updated_at),
            ...CORS,
          },
        });
      }
      if (method === "PUT" || method === "POST") {
        if (auth.csrf) return err("csrf", 403);
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("image_too_large", 413);
        return await saveAvatar(env, auth.userId, body);
      }
      if (method === "DELETE") {
        if (auth.csrf) return err("csrf", 403);
        await env.DB.prepare("DELETE FROM avatars WHERE user_id = ?").bind(auth.userId).run();
        await env.DB.prepare("UPDATE users SET avatar_updated_at = 0 WHERE id = ?").bind(auth.userId).run();
        return new Response(null, { status: 204, headers: { ...CORS } });
      }
      return err("method_not_allowed", 405);
    }

    if (p === "/auth/me" && method === "GET") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err(auth.blocked ? "too_many_attempts" : "unauthorized", auth.blocked ? 429 : 401);
      const row = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(auth.userId).first();
      if (!row) return err("unauthorized", 401);
      return json({ user: userOut(row), auth: { via: auth.via, scopes: auth.scopes } });
    }

    if (p === "/auth/password" && method === "POST") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err(auth.blocked ? "too_many_attempts" : auth.csrf ? "csrf" : "unauthorized", auth.blocked ? 429 : auth.csrf ? 403 : 401);
      if (auth.via !== "session") return err("session_required", 403);
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      const current = typeof (body && body.current) === "string" ? body.current : "";
      const next = typeof (body && (body.new || body.next)) === "string" ? (body.new || body.next) : "";
      if (next.length < MIN_PASSWORD || next.length > MAX_PASSWORD) return err("weak_password", 400);
      const row = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(auth.userId).first();
      if (!row || !(await checkPassword(env, current, row))) return err("invalid_credentials", 401);
      const p2 = await makePassword(env, next);
      await env.DB.prepare("UPDATE users SET pass_hash = ?, pass_salt = ?, pass_algo = ?, updated_at = ?, legacy_ok = 0 WHERE id = ?")
        .bind(p2.hash, p2.salt, p2.algo, Date.now(), auth.userId).run();
      // الباسورد اتغير: كل التوكنات وكل الجلسات التانية بتتقفل
      await env.DB.prepare("UPDATE api_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL").bind(Date.now(), auth.userId).run();
      const keep = cookieValue(request, SESSION_COOKIE);
      const keepId = keep ? await sha256Hex(keep) : "";
      await env.DB.prepare("DELETE FROM sessions WHERE user_id = ? AND id <> ?").bind(auth.userId, keepId).run();
      await logActivity(env, auth.userId, auth.actor, "user.password_changed", "user", auth.userId, null);
      return json({ ok: true });
    }

    /* ---------- باقي المسارات محتاجة حساب ---------- */
    const auth = await authorize(request, env);
    if (!auth.ok) return err(auth.blocked ? "too_many_attempts" : auth.csrf ? "csrf" : "unauthorized", auth.blocked ? 429 : auth.csrf ? 403 : 401);
    if (needsWrite(method) && !auth.scopes.includes("write")) return err("read_only_token", 403);
    const uid = auth.userId;

    if (p === "/todos") {
      if (method === "GET") {
        const hasFilter = ["q", "category", "tag", "status", "due_from", "due_to", "done", "external_id", "limit", "offset"]
          .some((k) => url.searchParams.has(k));
        if (!hasFilter) {
          await env.DB.prepare("DELETE FROM todos WHERE user_id = ? AND deleted = 1 AND updated_at < ?").bind(uid, Date.now() - TOMBSTONE_TTL_MS).run();
        }
        return await todosList(env, uid, url, !hasFilter);
      }
      if (method === "POST") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await todoCreate(env, ctx, request, body, auth);
      }
      return err("method_not_allowed", 405);
    }

    if (p === "/todos/bulk" && method === "POST") {
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      return await todoBulk(env, ctx, uid, body, auth);
    }

    let m = /^\/todos\/([^/]+)\/subtasks$/.exec(p);
    if (m) {
      const id = decodeURIComponent(m[1]);
      if (method === "GET") return await subtasksList(env, uid, id);
      if (method === "POST") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await subtaskCreate(env, uid, id, body, auth);
      }
      return err("method_not_allowed", 405);
    }

    m = /^\/todos\/([^/]+)\/attachments$/.exec(p);
    if (m) {
      const id = decodeURIComponent(m[1]);
      if (method === "GET") return await attachmentsList(env, uid, id);
      if (method === "POST") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await attachmentCreate(env, uid, id, body, auth);
      }
      return err("method_not_allowed", 405);
    }

    m = /^\/todos\/([^/]+)$/.exec(p);
    if (m) {
      const id = decodeURIComponent(m[1]);
      if (method === "GET") return await todoGet(env, uid, id);
      if (method === "PATCH" || method === "PUT") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await todoPatch(env, ctx, uid, id, body, auth);
      }
      if (method === "DELETE") return await todoDelete(env, ctx, uid, id, auth);
      return err("method_not_allowed", 405);
    }

    m = /^\/subtasks\/([^/]+)$/.exec(p);
    if (m) {
      const id = decodeURIComponent(m[1]);
      if (method === "PATCH" || method === "PUT") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await subtaskPatch(env, uid, id, body, auth);
      }
      if (method === "DELETE") return await subtaskDelete(env, uid, id);
      return err("method_not_allowed", 405);
    }

    if (p === "/categories") {
      if (method === "GET") return json(await categoriesList(env, uid));
      if (method === "POST") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await categoriesCreate(env, uid, body, auth);
      }
      return err("method_not_allowed", 405);
    }
    if (p === "/categories/reorder" && method === "POST") {
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      return await categoriesReorder(env, uid, body, auth);
    }
    m = /^\/categories\/([^/]+)$/.exec(p);
    if (m) {
      const id = decodeURIComponent(m[1]);
      if (method === "PATCH" || method === "PUT") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await categoriesPatch(env, uid, id, body, auth);
      }
      if (method === "DELETE") return await categoriesDelete(env, uid, id, url, auth);
      return err("method_not_allowed", 405);
    }

    if (p === "/tokens") {
      if (!isAdmin(auth)) return err("admin_only", 403);
      if (method === "GET") return await tokensList(env, uid);
      if (method === "POST") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await tokensCreate(env, uid, body, auth);
      }
      return err("method_not_allowed", 405);
    }
    if (p === "/tokens/revoke-all" && method === "POST") {
      if (!isAdmin(auth)) return err("admin_only", 403);
      return await tokensRevokeAll(env, uid, auth);
    }
    m = /^\/tokens\/([^/]+)$/.exec(p);
    if (m) {
      if (!isAdmin(auth)) return err("admin_only", 403);
      if (method === "DELETE") return await tokensRevoke(env, uid, decodeURIComponent(m[1]), auth);
      return err("method_not_allowed", 405);
    }

    if (p === "/admin/invite") {
      // كود الدعوة بتاعه هو: أي حساب تاني بياخد 403 على القراءة والكتابة والإلغاء
      if (!isOwner(auth)) return err("owner_only", 403);
      if (method === "GET") {
        const want = await inviteWant(env);
        let rotatedAt = null;
        try {
          const r = await env.DB.prepare("SELECT updated_at FROM app_settings WHERE key = 'invite_hash'").bind().first();
          rotatedAt = r ? r.updated_at : null;
        } catch (_) {}
        let usedBy = null;
        if (want) {
          try {
            const u = await env.DB.prepare("SELECT value FROM app_settings WHERE key = ?").bind(usedKey(want.hash)).first();
            usedBy = u && u.value && u.value !== "reserved" ? u.value : null;
          } catch (_) {}
        }
        return json({ has_code: !!want, source: want ? want.source : null, rotated_at: rotatedAt, used_by: usedBy });
      }
      if (method === "POST") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        const code = String((body && body.invite) || "").trim();
        if (code.length < 6 || code.length > 64) return err("weak_invite", 400);
        const h = await sha256Hex(code);
        await env.DB.prepare(
          "INSERT INTO app_settings (key, value, updated_at) VALUES ('invite_hash', ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at"
        ).bind(h, Date.now()).run();
        return json({ ok: true, rotated_at: Date.now() });
      }
      return err("method_not_allowed", 405);
    }

    // ---------- أكواد الدعوة: نفس موديل Futurity ----------
    if (p === "/admin/invites" || /^\/admin\/invites\/[^/]+$/.test(p)) {
      const byHeader = !!env.API_TOKEN && timingSafeEqualStr(
        String(request.headers.get("X-Admin-Token") || ""), String(env.API_TOKEN)
      );
      const mine = byHeader || isOwner(auth) || (await ownerByName(env, auth));
      if (!mine) return err("owner_only", 403);

      if (p === "/admin/invites" && method === "GET") {
        const u2 = new URL(request.url);
        const state = u2.searchParams.get("state") || "all";
        if (!["unused", "used", "all"].includes(state)) return err("bad_request", 400);
        const limit = Math.min(Math.max(Number(u2.searchParams.get("limit") || 50) || 50, 1), 100);
        const offset = Math.max(Number(u2.searchParams.get("offset") || 0) || 0, 0);
        const now = Date.now();
        let where = "";
        const args = [];
        if (state === "unused") {
          where = "WHERE revoked_at IS NULL AND uses < max_uses AND (expires_at IS NULL OR expires_at > ?)";
          args.push(now);
        } else if (state === "used") {
          where = "WHERE uses >= max_uses OR revoked_at IS NOT NULL OR (expires_at IS NOT NULL AND expires_at <= ?)";
          args.push(now);
        }
        const rows = (await env.DB.prepare(
          `SELECT id, code_hint, note, max_uses, uses, used_by, used_at, created_at, expires_at, revoked_at
             FROM invite_codes ${where} ORDER BY created_at DESC LIMIT ? OFFSET ?`
        ).bind(...args, limit, offset).all()).results || [];
        return json({
          invites: rows.map((r) => ({
            id: r.id, hint: r.code_hint, note: r.note, maxUses: r.max_uses, uses: r.uses,
            usedBy: r.used_by, usedAt: r.used_at, createdAt: r.created_at,
            expiresAt: r.expires_at, revokedAt: r.revoked_at,
          })),
          count: rows.length,
        });
      }

      if (p === "/admin/invites" && method === "POST") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        const count = body && body.count !== undefined ? Number(body.count) : 1;
        if (!Number.isInteger(count) || count < 1 || count > 20) return err("bad_request", 400);
        let expiresInDays = 30;
        if (body && body.expiresInDays === null) expiresInDays = null;
        else if (body && body.expiresInDays !== undefined) {
          const n = Number(body.expiresInDays);
          if (!Number.isInteger(n) || n < 1 || n > 365) return err("bad_request", 400);
          expiresInDays = n;
        }
        const note = String((body && body.note) || "").slice(0, 200);
        const now = Date.now();
        const expiresAt = expiresInDays === null ? null : now + expiresInDays * 86400000;
        const out = [];
        for (let i = 0; i < count; i++) {
          const code = newInviteCode();
          const norm = normalizeInvite(code);
          const id = "inv_" + toHex(crypto.getRandomValues(new Uint8Array(8)));
          await env.DB.prepare(
            "INSERT INTO invite_codes (id, code_hash, code_hint, note, created_at, expires_at, max_uses, uses) VALUES (?, ?, ?, ?, ?, ?, 1, 0)"
          ).bind(id, await sha256Hex(norm), inviteHint(norm), note, now, expiresAt).run();
          try { await logActivity(env, auth.userId, auth.actor, "invite.created", "invite", id, JSON.stringify({ note })); } catch (_) {}
          out.push({ id, code: displayInvite(norm), note, expiresAt });
        }
        return json({ invites: out }, 201);
      }

      const im = /^\/admin\/invites\/([^/]+)$/.exec(p);
      if (im && method === "DELETE") {
        const id = decodeURIComponent(im[1]);
        const row = await env.DB.prepare("SELECT id FROM invite_codes WHERE id = ?").bind(id).first();
        if (!row) return err("not_found", 404);
        await env.DB.prepare("UPDATE invite_codes SET revoked_at = COALESCE(revoked_at, ?) WHERE id = ?").bind(Date.now(), id).run();
        try { await logActivity(env, auth.userId, auth.actor, "invite.revoked", "invite", id, null); } catch (_) {}
        return json({ ok: true });
      }
      return err("method_not_allowed", 405);
    }

    if (p === "/push/key" && method === "GET") {
      return json({ key: env.VAPID_PUBLIC_KEY || "", enabled: !!env.VAPID_PRIVATE_JWK });
    }
    if (p === "/push/subscribe" && method === "POST") {
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      const sub = body && body.subscription;
      const endpoint = sub && typeof sub.endpoint === "string" ? sub.endpoint.slice(0, 500) : "";
      const keys = (sub && sub.keys) || {};
      if (!/^https:\/\//.test(endpoint) || !keys.p256dh || !keys.auth) return err("bad_subscription");
      await env.DB.prepare(
        "INSERT INTO push_subscriptions (id, user_id, endpoint, p256dh, auth, created_at) VALUES (?, ?, ?, ?, ?, ?) " +
        "ON CONFLICT(endpoint) DO UPDATE SET user_id = excluded.user_id, p256dh = excluded.p256dh, auth = excluded.auth"
      ).bind(crypto.randomUUID(), uid, endpoint, String(keys.p256dh).slice(0, 200), String(keys.auth).slice(0, 100), Date.now()).run();
      return json({ ok: true }, 201);
    }
    if (p === "/push/unsubscribe" && method === "POST") {
      const { body } = await readJson(request);
      const endpoint = body && typeof body.endpoint === "string" ? body.endpoint.slice(0, 500) : "";
      if (endpoint) {
        await env.DB.prepare("DELETE FROM push_subscriptions WHERE user_id = ? AND endpoint = ?").bind(uid, endpoint).run();
      } else {
        await env.DB.prepare("DELETE FROM push_subscriptions WHERE user_id = ?").bind(uid).run();
      }
      return json({ ok: true });
    }
    if (p === "/reminders/recent" && method === "GET") {
      return json(await dueReminders(env, uid, Date.now(), 3));
    }

    if (p === "/stats" && method === "GET") return await stats(env, uid, url);
    if (p === "/activity" && method === "GET") return await activityList(env, uid, url);
    if (p === "/export" && method === "GET") return await exportData(env, uid, url);
    if (p === "/import" && method === "POST") {
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      return await importData(env, uid, body, auth);
    }

    if (p === "/webhooks") {
      if (method === "GET") return await webhooksList(env, uid);
      if (method === "POST") {
        const { body, tooLarge } = await readJson(request);
        if (tooLarge) return err("too_large", 413);
        return await webhooksCreate(env, uid, body, auth);
      }
      return err("method_not_allowed", 405);
    }
    m = /^\/webhooks\/([^/]+)$/.exec(p);
    if (m && method === "DELETE") return await webhooksDelete(env, uid, decodeURIComponent(m[1]), auth);

    m = /^\/attachments\/([^/]+)$/.exec(p);
    if (m) {
      const id = decodeURIComponent(m[1]);
      if (method === "GET") return await attachmentGet(env, uid, id);
      if (method === "DELETE") return await attachmentDelete(env, uid, id);
      return err("method_not_allowed", 405);
    }

    return err("not_found", 404);
  } catch (e) {
    console.error("glasstodo error", e && e.stack ? e.stack : String(e));
    return json({ error: "server_error" }, 500);
  }
}

/* ================= تذكيرات الويب بوش ================= */
// الويب بوش مجاني ومن غير Firebase: اشتراك المتصفح + توقيع VAPID بمفتاح في الـWorker.
// الإشعار نفسه بيتبعت من غير محتوى (payload-less)، والـservice worker بيجيب
// قايمة التذكيرات المستحقة من /reminders/recent ويعرضها. كده مفيش تشفير payload.

const b64urlBytes = (buf) =>
  btoa(String.fromCharCode(...new Uint8Array(buf))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const b64urlStr = (s) => btoa(unescape(encodeURIComponent(s))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

const isoDow = (day) => {
  const d = new Date(day + "T00:00:00Z").getUTCDay();
  return d === 0 ? 7 : d;
};
const addDays = (day, n) => {
  const d = new Date(day + "T00:00:00Z");
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
};

/** المهمة بتحصل في اليوم ده ولا لأ — نفس منطق التطبيق (occursOn). */
function occursOn(t, day) {
  const start = t.due_date;
  if (!start) return false;
  const end = t.end_date && t.end_date > start ? t.end_date : null;
  if (end) return day >= start && day <= end;
  const rule = t.repeat_rule || "";
  if (!rule) return day === start;
  if (rule === "all" || rule === "daily") return day >= start;
  const c = /^count:(\d{1,2})$/.exec(rule);
  if (c) return day >= start && day < addDays(start, Number(c[1]));
  const w = /^(?:dow|weekly):([\d,]+)$/.exec(rule);
  if (w) {
    const dows = w[1].split(",").map(Number);
    return day >= start && dows.includes(isoDow(day));
  }
  const mo = /^monthly:(\d{1,2})$/.exec(rule);
  if (mo) return day >= start && Number(day.slice(8, 10)) === Number(mo[1]);
  return day === start;
}

/** اليوم والدقيقة في توقيت المستخدم. */
function localParts(tz, nowMs) {
  try {
    const fmt = new Intl.DateTimeFormat("en-CA", {
      timeZone: tz || "Africa/Cairo", year: "numeric", month: "2-digit", day: "2-digit",
      hour: "2-digit", minute: "2-digit", hour12: false,
    });
    const parts = fmt.formatToParts(new Date(nowMs));
    const get = (t) => (parts.find((p) => p.type === t) || {}).value || "00";
    const day = get("year") + "-" + get("month") + "-" + get("day");
    const hh = get("hour") === "24" ? "00" : get("hour");
    return { day, minutes: Number(hh) * 60 + Number(get("minute")) };
  } catch (_) {
    return { day: new Date(nowMs).toISOString().slice(0, 10), minutes: 0 };
  }
}

/** التذكيرات اللي معادها جه خلال آخر [windowMin] دقيقة. */
async function dueReminders(env, userId, nowMs, windowMin) {
  const { results: rows } = await env.DB.prepare(
    "SELECT id, text, due_date, end_date, repeat_rule, time, reminder_min, tz, done, deleted, status FROM todos WHERE user_id = ? AND deleted = 0 AND done = 0"
  ).bind(userId).all();
  const out = [];
  for (const t of rows || []) {
    if (!t.time || t.reminder_min == null) continue;
    if (t.status === "archived") continue;
    const { day, minutes } = localParts(t.tz, nowMs);
    if (!occursOn(t, day)) continue;
    const [h, m] = String(t.time).split(":").map(Number);
    const due = h * 60 + m - Number(t.reminder_min);
    if (minutes >= due && minutes < due + windowMin) {
      out.push({ id: t.id, text: t.text, time: t.time, dueDate: t.due_date, key: t.id + ":" + day + ":" + t.time });
    }
  }
  return out;
}

async function vapidHeader(env, audience) {
  const header = b64urlStr(JSON.stringify({ typ: "JWT", alg: "ES256" }));
  const payload = b64urlStr(JSON.stringify({
    aud: audience,
    exp: Math.floor(Date.now() / 1000) + 3600,
    sub: env.VAPID_SUBJECT || "mailto:abdullah684u@gmail.com",
  }));
  const data = header + "." + payload;
  const jwk = JSON.parse(env.VAPID_PRIVATE_JWK);
  const key = await crypto.subtle.importKey("jwk", jwk, { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, new TextEncoder().encode(data));
  return "vapid t=" + data + "." + b64urlBytes(sig) + ", k=" + (env.VAPID_PUBLIC_KEY || jwk.x);
}

/** بيبعت إشعار فاضي لاشتراك واحد. بيرجع false لو الاشتراك مات. */
async function sendPush(env, sub) {
  if (!env.VAPID_PRIVATE_JWK) return true;
  let audience;
  try { audience = new URL(sub.endpoint).origin; } catch (_) { return false; }
  try {
    const auth = await vapidHeader(env, audience);
    const res = await fetch(sub.endpoint, {
      method: "POST",
      headers: { TTL: "600", Urgency: "high", Authorization: auth },
    });
    if (res.status === 404 || res.status === 410) {
      await env.DB.prepare("DELETE FROM push_subscriptions WHERE id = ?").bind(sub.id).run();
      return false;
    }
    const ok = res.status >= 200 && res.status < 300;
    await env.DB.prepare("UPDATE push_subscriptions SET last_ok_at = ?, last_err = ? WHERE id = ?")
      .bind(ok ? Date.now() : null, ok ? null : "HTTP " + res.status, sub.id).run();
    return true;
  } catch (e) {
    try { await env.DB.prepare("UPDATE push_subscriptions SET last_err = ? WHERE id = ?").bind(String(e).slice(0, 120), sub.id).run(); } catch (_) {}
    return true;
  }
}

/** الكرون: كل دقيقة، لكل حساب عنده اشتراك، لو فيه تذكير مستحق بنبعت إشعار فاضي. */
async function pushTick(env) {
  try {
    if (!env.VAPID_PRIVATE_JWK) return;
    const { results: subs } = await env.DB.prepare("SELECT * FROM push_subscriptions").all();
    if (!subs || !subs.length) return;
    const byUser = {};
    for (const s of subs) (byUser[s.user_id] = byUser[s.user_id] || []).push(s);
    const now = Date.now();
    for (const userId of Object.keys(byUser)) {
      const due = await dueReminders(env, userId, now, 1);
      if (!due.length) continue;
      for (const sub of byUser[userId]) await sendPush(env, sub);
    }
  } catch (e) {
    console.error("pushTick", e && e.message ? e.message : String(e));
  }
}
