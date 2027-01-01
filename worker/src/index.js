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
//   POST   /auth/passkey/login/options|verify   دخول بالبصمة (passkey)
//   POST   /auth/passkey/register/options|verify إضافة بصمة (محتاج جلسة)
//   GET    /auth/passkey          بصمات الحساب
//   POST   /auth/passkey/remove   مسح بصمة أو كل البصمات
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
const THROTTLE_WINDOW_MS = 15 * 60 * 1000;
const THROTTLE_MAX_FAILS = 8;

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET,POST,PATCH,PUT,DELETE,OPTIONS",
  "Access-Control-Allow-Headers": "Authorization,Content-Type,Idempotency-Key,X-GT-Client",
  "Access-Control-Max-Age": "86400",
  "Access-Control-Expose-Headers": "X-Idempotent-Replay",
};

const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store", ...CORS, ...extra },
  });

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

async function throttleFail(env, key) {
  const now = Date.now();
  try {
    const row = await env.DB.prepare("SELECT * FROM auth_throttle WHERE key = ?").bind(key).first();
    if (!row || now - row.window_start > THROTTLE_WINDOW_MS) {
      await env.DB.prepare("INSERT INTO auth_throttle (key, fails, window_start, blocked_until) VALUES (?, 1, ?, NULL) ON CONFLICT(key) DO UPDATE SET fails = 1, window_start = excluded.window_start, blocked_until = NULL")
        .bind(key, now).run();
      return;
    }
    const fails = Number(row.fails || 0) + 1;
    const blocked = fails >= THROTTLE_MAX_FAILS ? now + THROTTLE_WINDOW_MS : null;
    await env.DB.prepare("UPDATE auth_throttle SET fails = ?, blocked_until = ? WHERE key = ?").bind(fails, blocked, key).run();
  } catch (_) {}
}

async function throttleClear(env, key) {
  try { await env.DB.prepare("DELETE FROM auth_throttle WHERE key = ?").bind(key).run(); } catch (_) {}
}

/* ---------- المصادقة ---------- */

const needsWrite = (method) => method !== "GET" && method !== "HEAD" && method !== "OPTIONS";
const isAdmin = (auth) => auth.scopes.includes("admin");

// بيرجع { ok, userId, scopes, actor, tokenId, via }
async function authorize(request, env) {
  const url = new URL(request.url);
  const m = /^Bearer\s+(.+)$/i.exec(request.headers.get("Authorization") || "");
  let given = m ? m[1].trim() : "";
  // المرفقات بتتفتح في <img> اللي مش بيبعت هيدرز، فبنقبل ?token= على مسار المرفقات بس
  if (!given && /^\/attachments\//.test(url.pathname)) {
    given = (url.searchParams.get("token") || "").trim();
  }

  if (given) {
    // كلمة سر المزامنة القديمة: بتفتح حساب صاحب النسخة القديمة بس
    if (env.API_TOKEN) {
      const [a, b] = await Promise.all([sha256Hex(given), sha256Hex(env.API_TOKEN)]);
      if (timingSafeEqualStr(a, b)) {
        // لو صاحب النسخة القديمة غيّر باسورده، كلمة السر القديمة بتتقفل خالص
        const owner = await env.DB.prepare("SELECT legacy_ok FROM users WHERE id = ?").bind(OWNER_USER_ID).first();
        if (owner && owner.legacy_ok === 0) return { ok: false };
        return { ok: true, userId: OWNER_USER_ID, scopes: ["read", "write", "admin"], actor: "owner", tokenId: null, via: "legacy" };
      }
    }
    const hash = await sha256Hex(given);
    const row = await env.DB.prepare(
      "SELECT t.id, t.name, t.scopes, t.user_id, t.expires_at, u.username, u.disabled FROM api_tokens t LEFT JOIN users u ON u.id = t.user_id WHERE t.token_hash = ? AND t.revoked_at IS NULL"
    ).bind(hash).first();
    if (!row || !row.user_id || row.disabled) return { ok: false };
    if (row.expires_at && row.expires_at < Date.now()) return { ok: false, expired: true };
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

/* ================= التصنيفات ================= */

const CAT_COLORS = ["#7C9CF5", "#E0A458", "#A98BF0", "#7FC8A9", "#E07A7A", "#C4A87F", "#6FC3E0", "#D9A6C8"];

const DEFAULT_CATEGORIES = [
  { id: "work", name: "Work", color: "#7C9CF5", icon: "💼", position: 0 },
  { id: "shopping", name: "Shopping", color: "#E0A458", icon: "🛒", position: 1 },
  { id: "personal", name: "Personal", color: "#A98BF0", icon: "🙂", position: 2 },
  { id: "groceries", name: "Groceries", color: "#7FC8A9", icon: "🥛", position: 3 },
];

async function seedCategories(env, userId) {
  const now = Date.now();
  for (const c of DEFAULT_CATEGORIES) {
    await env.DB.prepare(
      "INSERT OR IGNORE INTO categories (id, user_id, name, color, icon, position, deleted, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)"
    ).bind(c.id, userId, c.name, c.color, c.icon, c.position, now, now).run();
  }
}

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
  await seedCategories(env, id);
  const user = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(id).first();
  return { user };
}

async function findUserByLogin(env, username) {
  const key = String(username || "").trim().toLowerCase();
  if (!key) return null;
  return env.DB.prepare("SELECT * FROM users WHERE username_lower = ?").bind(key).first();
}


/* ---------- البصمة (WebAuthn / passkeys) ---------- */

// كلمة السر فضلت زي ما هي. البصمة زيادة عليها: مفتاح خاص على جهاز صاحبه،
// واحنا عندنا المفتاح العام بس. كل تحدي بيتستخدم مرة واحدة.
const PASSKEY_RP_NAME = "Tend";

function b64url(bytes) {
  const view = new Uint8Array(bytes);
  let s = "";
  for (let i = 0; i < view.length; i++) s += String.fromCharCode(view[i]);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function b64urlDecode(value) {
  const s = String(value || "").replace(/-/g, "+").replace(/_/g, "/");
  const padded = s.length % 4 ? s + "=".repeat(4 - (s.length % 4)) : s;
  const bin = atob(padded);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

async function sha256Bytes(bytes) {
  return new Uint8Array(await crypto.subtle.digest("SHA-256", bytes));
}

function concatBytes(a, b) {
  const out = new Uint8Array(a.length + b.length);
  out.set(a, 0);
  out.set(b, a.length);
  return out;
}

function equalBytes(a, b) {
  if (!a || !b || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}

// الموقع نفسه هو الـrelying party، ولو فيه RP_ID في الإعدادات بياخد الأولوية.
function rpIdFor(request, env) {
  if (env && env.RP_ID) return String(env.RP_ID).toLowerCase();
  return new URL(request.url).hostname.toLowerCase();
}

async function newChallenge(env, kind, userId) {
  const challenge = b64url(crypto.getRandomValues(new Uint8Array(32)));
  const id = b64url(crypto.getRandomValues(new Uint8Array(16)));
  await env.DB.prepare("INSERT INTO webauthn_challenges (id, user_id, kind, challenge, created_at) VALUES (?, ?, ?, ?, ?)")
    .bind(id, userId || "", kind, challenge, Date.now()).run();
  try {
    await env.DB.prepare("DELETE FROM webauthn_challenges WHERE created_at < ?").bind(Date.now() - 10 * 60 * 1000).run();
  } catch (_) {}
  return { id, challenge };
}

async function takeChallenge(env, id, kind) {
  if (!id) return null;
  const row = await env.DB.prepare("SELECT * FROM webauthn_challenges WHERE id = ?").bind(String(id)).first();
  if (!row || row.kind !== kind) return null;
  await env.DB.prepare("DELETE FROM webauthn_challenges WHERE id = ?").bind(String(id)).run();
  if (Date.now() - Number(row.created_at || 0) > 5 * 60 * 1000) return null;
  return row.challenge;
}

function clientDataOf(encoded) {
  const parsed = JSON.parse(new TextDecoder().decode(b64urlDecode(encoded)));
  return { type: parsed.type, challenge: parsed.challenge, origin: parsed.origin };
}

async function checkAuthData(auth, rpId, needAttested) {
  if (!auth || auth.length < 37) throw new Error("authenticator data too short");
  const want = await sha256Bytes(new TextEncoder().encode(rpId));
  if (!equalBytes(auth.slice(0, 32), want)) throw new Error("this passkey was made for another site");
  const flags = auth[32];
  if (!(flags & 0x01)) throw new Error("the device did not confirm someone was there");
  if (needAttested && !(flags & 0x40)) throw new Error("no credential data in that answer");
}

function importParams(alg) {
  switch (Number(alg)) {
    case -257: return { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" };
    case -8: return { name: "Ed25519" };
    default: return { name: "ECDSA", namedCurve: "P-256" };
  }
}

function verifyParams(alg) {
  switch (Number(alg)) {
    case -257: return { name: "RSASSA-PKCS1-v1_5" };
    case -8: return { name: "Ed25519" };
    default: return { name: "ECDSA", hash: "SHA-256" };
  }
}

function importVerifyKey(spki, alg) {
  return crypto.subtle.importKey("spki", b64urlDecode(spki), importParams(alg), false, ["verify"]);
}

// توقيع WebAuthn بييجي ASN.1 DER؛ WebCrypto بيقارن الشكل الخام r||s.
function derToRaw(sig, size = 32) {
  if (!sig || sig.length < 8 || sig[0] !== 0x30) return sig;
  let offset = 2;
  if (sig[1] & 0x80) offset = 2 + (sig[1] & 0x7f);
  const out = new Uint8Array(size * 2);
  for (let i = 0; i < 2; i++) {
    if (sig[offset] !== 0x02) return sig;
    const len = sig[offset + 1];
    const start = offset + 2;
    let part = sig.slice(start, start + len);
    while (part.length > size && part[0] === 0) part = part.slice(1);
    out.set(part, i === 0 ? size - part.length : size * 2 - part.length);
    offset = start + len;
  }
  return out;
}

const passkeyOut = (r) => ({
  id: r.id,
  label: r.label || "",
  createdAt: r.created_at,
  lastUsedAt: r.last_used_at || null,
});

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

    if (method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });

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

    /* ---------- الحسابات ---------- */
    if (p === "/auth/signup" && method === "POST") {
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      await ensureOwner(env);
      const r = await signupUser(env, body);
      if (r.error) return r.error;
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
      const ok = !!row && !row.disabled && (await checkPassword(env, password, row));
      if (!ok) {
        await throttleFail(env, key);
        return err("invalid_credentials", 401);
      }
      await throttleClear(env, key);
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

    if (p === "/auth/me" && method === "GET") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err("unauthorized", 401);
      const row = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(auth.userId).first();
      if (!row) return err("unauthorized", 401);
      return json({ user: userOut(row), auth: { via: auth.via, scopes: auth.scopes } });
    }

    if (p === "/auth/password" && method === "POST") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err(auth.csrf ? "csrf" : "unauthorized", auth.csrf ? 403 : 401);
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

    /* ---------- البصمة (WebAuthn) ---------- */

    if (p === "/auth/passkey/login/options" && method === "POST") {
      const { body } = await readJson(request);
      const username = String((body && body.username) || "").trim().toLowerCase();
      let creds = [];
      if (username) {
        const row = await findUserByLogin(env, username);
        if (row) {
          const found = await env.DB.prepare("SELECT id FROM passkeys WHERE user_id = ?").bind(row.id).all();
          creds = found.results || [];
        }
      }
      const { id, challenge } = await newChallenge(env, "login", "");
      return json({
        challengeId: id,
        publicKey: {
          challenge,
          rpId: rpIdFor(request, env),
          timeout: 120000,
          userVerification: "preferred",
          allowCredentials: creds.map((c) => ({ type: "public-key", id: c.id })),
        },
      });
    }

    if (p === "/auth/passkey/login/verify" && method === "POST") {
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      const challenge = await takeChallenge(env, body && body.challengeId, "login");
      if (!challenge) return err("challenge_expired", 400);
      const credId = String((body && body.credentialId) || "");
      const row = credId ? await env.DB.prepare("SELECT * FROM passkeys WHERE id = ?").bind(credId).first() : null;
      if (!row) return err("passkey_unknown", 401);
      try {
        const cd = clientDataOf(body.clientDataJSON);
        if (cd.type !== "webauthn.get") throw new Error("wrong client data");
        if (cd.challenge !== challenge) throw new Error("challenge mismatch");
        if (cd.origin !== new URL(request.url).origin) throw new Error("origin mismatch");
        const authData = b64urlDecode(body.authenticatorData);
        await checkAuthData(authData, rpIdFor(request, env), false);
        const signed = concatBytes(authData, await sha256Bytes(b64urlDecode(body.clientDataJSON)));
        const key = await importVerifyKey(row.public_key, row.alg);
        const sig = Number(row.alg) === -257 || Number(row.alg) === -8
          ? b64urlDecode(body.signature)
          : derToRaw(b64urlDecode(body.signature));
        const ok = await crypto.subtle.verify(verifyParams(row.alg), key, sig, signed);
        if (!ok) throw new Error("signature did not verify");
      } catch (e) {
        return err("passkey_failed", 401);
      }
      const user = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(row.user_id).first();
      if (!user || user.disabled) return err("unauthorized", 401);
      await env.DB.prepare("UPDATE passkeys SET last_used_at = ? WHERE id = ?").bind(Date.now(), row.id).run();
      const raw = await createSession(env, user.id, request.headers.get("User-Agent"));
      const outBody = { user: userOut(user) };
      if (body && body.token) outBody.token = (await mintToken(env, user.id, "App sign-in", ["read", "write"])).token;
      return json(outBody, 200, { "Set-Cookie": sessionCookie(raw) });
    }

    if (p === "/auth/passkey/register/options" && method === "POST") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err("unauthorized", 401);
      if (auth.via !== "session") return err("session_required", 403);
      const user = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(auth.userId).first();
      if (!user) return err("unauthorized", 401);
      const existing = await env.DB.prepare("SELECT id FROM passkeys WHERE user_id = ?").bind(user.id).all();
      const { id, challenge } = await newChallenge(env, "register", user.id);
      return json({
        challengeId: id,
        publicKey: {
          challenge,
          rp: { name: PASSKEY_RP_NAME, id: rpIdFor(request, env) },
          user: {
            id: b64url(new TextEncoder().encode(user.id)),
            name: user.username,
            displayName: user.display_name || user.username,
          },
          pubKeyCredParams: [{ type: "public-key", alg: -7 }, { type: "public-key", alg: -257 }],
          timeout: 120000,
          attestation: "none",
          authenticatorSelection: { residentKey: "preferred", requireResidentKey: false, userVerification: "preferred" },
          excludeCredentials: (existing.results || []).map((r) => ({ type: "public-key", id: r.id })),
        },
      });
    }

    if (p === "/auth/passkey/register/verify" && method === "POST") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err("unauthorized", 401);
      if (auth.via !== "session") return err("session_required", 403);
      const { body, tooLarge } = await readJson(request);
      if (tooLarge) return err("too_large", 413);
      const challenge = await takeChallenge(env, body && body.challengeId, "register");
      if (!challenge) return err("challenge_expired", 400);
      try {
        const cd = clientDataOf(body.clientDataJSON);
        if (cd.type !== "webauthn.create") throw new Error("wrong client data");
        if (cd.challenge !== challenge) throw new Error("challenge mismatch");
        if (cd.origin !== new URL(request.url).origin) throw new Error("origin mismatch");
        await checkAuthData(b64urlDecode(body.authenticatorData), rpIdFor(request, env), true);
        const id = String((body && body.credentialId) || "");
        const spki = String((body && body.publicKey) || "");
        if (!id || !spki) throw new Error("missing credential");
        const alg = Number((body && body.alg) || -7);
        await importVerifyKey(spki, alg);
        await env.DB.prepare("INSERT OR REPLACE INTO passkeys (id, user_id, public_key, alg, label, created_at) VALUES (?, ?, ?, ?, ?, ?)")
          .bind(id, auth.userId, spki, alg, text(body && body.label, 40), Date.now()).run();
      } catch (e) {
        return err("passkey_failed", 400);
      }
      await logActivity(env, auth.userId, auth.actor, "user.passkey_added", "user", auth.userId, null);
      return json({ ok: true }, 201);
    }

    if (p === "/auth/passkey" && method === "GET") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err("unauthorized", 401);
      const rows = await env.DB.prepare("SELECT * FROM passkeys WHERE user_id = ? ORDER BY created_at").bind(auth.userId).all();
      return json({ passkeys: (rows.results || []).map(passkeyOut) });
    }

    if (p === "/auth/passkey/remove" && method === "POST") {
      const auth = await authorize(request, env);
      if (!auth.ok) return err("unauthorized", 401);
      if (auth.via !== "session") return err("session_required", 403);
      const { body } = await readJson(request);
      const id = text(body && body.id, 200);
      if (id) await env.DB.prepare("DELETE FROM passkeys WHERE id = ? AND user_id = ?").bind(id, auth.userId).run();
      else await env.DB.prepare("DELETE FROM passkeys WHERE user_id = ?").bind(auth.userId).run();
      return json({ ok: true });
    }

    /* ---------- باقي المسارات محتاجة حساب ---------- */
    const auth = await authorize(request, env);
    if (!auth.ok) return err(auth.csrf ? "csrf" : "unauthorized", auth.csrf ? 403 : 401);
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
