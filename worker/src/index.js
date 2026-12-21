// GlassTodo API: Cloudflare Worker + D1.
//
// المهام: id, text, done, deleted, createdAt, updatedAt, dueDate (yyyy-MM-dd أو null), tag (id التصنيف),
//        emoji, time (HH:mm), repeat, durationMin, allDay, endDate, description, priority (0-3),
//        status (open | done | archived), tz (IANA)، reminderMin، externalId، link، subtasks.
//
// المسارات:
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
//   GET    /tokens               توكنات الـ API (بدون القيم)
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
//
// كل الطلبات محتاجة Authorization: Bearer <API_TOKEN أو Personal Access Token>

const MAX_TEXT = 500;
const MAX_DESC = 5000;
const MAX_ATTACH = 512 * 1024;
const TOMBSTONE_TTL_MS = 30 * 24 * 3600 * 1000;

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

/* ---------- تشفير ومقارنة ---------- */

async function sha256Hex(s) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function timingSafeEqualStr(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

/* ---------- المصادقة: كلمة سر المزامنة أو توكن شخصي ---------- */

// بيرجع { ok, scopes, actor, tokenId } — scopes: ["read","write"]
async function authorize(request, env) {
  const m = /^Bearer\s+(.+)$/i.exec(request.headers.get("Authorization") || "");
  let given = m ? m[1].trim() : "";
  // المرفقات بتتفتح في <img> اللي مش بيبعت هيدرز، فبنقبل ?token= على مسار المرفقات بس
  if (!given) {
    try {
      const q = new URL(request.url);
      if (/^\/attachments\//.test(q.pathname)) given = (q.searchParams.get("token") || "").trim();
    } catch (_) {}
  }
  if (!given) return { ok: false };

  const sync = env.API_TOKEN;
  if (sync) {
    const [a, b] = await Promise.all([sha256Hex(given), sha256Hex(sync)]);
    if (timingSafeEqualStr(a, b)) return { ok: true, scopes: ["read", "write", "admin"], actor: "sync", tokenId: null };
  }

  const hash = await sha256Hex(given);
  const row = await env.DB.prepare("SELECT id, name, scopes FROM api_tokens WHERE token_hash = ? AND revoked_at IS NULL")
    .bind(hash)
    .first();
  if (!row) return { ok: false };
  const scopes = String(row.scopes || "read").split(",").map((s) => s.trim()).filter(Boolean);
  // تحديث آخر استخدام بدون ما نعطّل الطلب لو فشل
  try {
    await env.DB.prepare("UPDATE api_tokens SET last_used_at = ? WHERE id = ?").bind(Date.now(), row.id).run();
  } catch (_) {}
  return { ok: true, scopes, actor: row.name || "token", tokenId: row.id };
}

const needsWrite = (method) => method !== "GET" && method !== "HEAD" && method !== "OPTIONS";
const isAdmin = (auth) => auth.scopes.includes("admin");

/* ---------- سجل النشاط + الويبهوكس ---------- */

async function logActivity(env, actor, action, entity, entityId, detail) {
  try {
    await env.DB.prepare("INSERT INTO activity (ts, actor, action, entity, entity_id, detail) VALUES (?, ?, ?, ?, ?, ?)")
      .bind(Date.now(), actor || "api", action, entity, entityId || null, detail ? JSON.stringify(detail).slice(0, 2000) : null)
      .run();
  } catch (_) {}
}

async function fireWebhooks(env, ctx, event, payload) {
  try {
    const { results } = await env.DB.prepare("SELECT id, url, secret, events FROM webhooks WHERE active = 1").all();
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
          await env.DB.prepare("UPDATE webhooks SET last_status = ?, last_fired_at = ? WHERE id = ?").bind(status, Date.now(), h.id).run();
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

async function categoriesList(env) {
  const { results } = await env.DB.prepare("SELECT * FROM categories WHERE deleted = 0 ORDER BY position, created_at").all();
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

async function categoriesCreate(env, b, auth) {
  if (!b || typeof b.name !== "string" || !b.name.trim()) return err("empty_name");
  const name = b.name.trim().slice(0, 60);
  let id = cleanId(b.id);
  if (!id) {
    const slug = slugify(name);
    id = slug;
    let n = 2;
    while (await env.DB.prepare("SELECT id FROM categories WHERE id = ?").bind(id).first()) {
      id = slug + "-" + n++;
      if (n > 99) { id = slug + "-" + Date.now().toString(36); break; }
    }
  }
  const now = Date.now();
  const pos = Number.isFinite(Number(b.position))
    ? Math.round(Number(b.position))
    : ((await env.DB.prepare("SELECT COALESCE(MAX(position), -1) AS m FROM categories WHERE deleted = 0").first())?.m ?? -1) + 1;
  const color = cleanColor(b.color) || CAT_COLORS[pos % CAT_COLORS.length];
  const icon = cleanEmoji(b.icon);
  await env.DB.prepare(
    "INSERT INTO categories (id, name, color, icon, position, deleted, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 0, ?, ?)"
  ).bind(id, name, color, icon, pos, now, now).run();
  await logActivity(env, auth.actor, "category.created", "category", id, { name });
  const row = await env.DB.prepare("SELECT * FROM categories WHERE id = ?").bind(id).first();
  return json(catOut(row), 201);
}

async function categoriesPatch(env, id, b, auth) {
  const row = await env.DB.prepare("SELECT * FROM categories WHERE id = ? AND deleted = 0").bind(id).first();
  if (!row) return err("not_found", 404);
  if (!b) return err("bad_request");
  const name = has(b, "name") ? text(b.name, 60) : row.name;
  if (!name) return err("empty_name");
  const color = has(b, "color") ? cleanColor(b.color) : row.color;
  if (has(b, "color") && !color) return err("bad_color");
  const icon = has(b, "icon") ? cleanEmoji(b.icon) : row.icon;
  const position = has(b, "position") && Number.isFinite(Number(b.position)) ? Math.round(Number(b.position)) : row.position;
  await env.DB.prepare("UPDATE categories SET name = ?, color = ?, icon = ?, position = ?, updated_at = ? WHERE id = ?")
    .bind(name, color, icon, position, Date.now(), id).run();
  await logActivity(env, auth.actor, "category.updated", "category", id, { name, color, icon, position });
  return json(catOut(await env.DB.prepare("SELECT * FROM categories WHERE id = ?").bind(id).first()));
}

async function categoriesDelete(env, id, url, auth) {
  const row = await env.DB.prepare("SELECT * FROM categories WHERE id = ? AND deleted = 0").bind(id).first();
  if (!row) return err("not_found", 404);
  const now = Date.now();
  await env.DB.prepare("UPDATE categories SET deleted = 1, updated_at = ? WHERE id = ?").bind(now, id).run();
  // reassign=: نقل المهام لتصنيف تاني، أو فكّ التصنيف لو فاضي
  if (url.searchParams.has("reassign")) {
    const to = cleanId(url.searchParams.get("reassign")) || "";
    await env.DB.prepare("UPDATE todos SET tag = ?, updated_at = ? WHERE tag = ? AND updated_at < ?")
      .bind(to, now, id, now).run();
  }
  await logActivity(env, auth.actor, "category.deleted", "category", id, { name: row.name });
  return json({ ok: true });
}

async function categoriesReorder(env, b, auth) {
  const order = b && Array.isArray(b.order) ? b.order.map(cleanId).filter(Boolean) : null;
  if (!order || !order.length) return err("bad_request");
  const now = Date.now();
  for (let i = 0; i < order.length; i++) {
    await env.DB.prepare("UPDATE categories SET position = ?, updated_at = ? WHERE id = ?").bind(i, now, order[i]).run();
  }
  await logActivity(env, auth.actor, "category.reordered", "category", null, { order });
  return json(await categoriesList(env));
}

/* ================= المهام ================= */

const TODO_COLS = [
  "id", "text", "done", "deleted", "created_at", "updated_at", "due_date", "tag", "emoji", "time",
  "repeat_rule", "repeat_until", "duration_min", "all_day", "end_date", "description", "priority",
  "status", "tz", "reminder_min", "external_id", "link",
];

async function attachSubtasks(env, rows) {
  if (!rows.length) return rows;
  const ids = rows.map((r) => r.id);
  const marks = ids.map(() => "?").join(",");
  const { results } = await env.DB.prepare(
    "SELECT * FROM subtasks WHERE todo_id IN (" + marks + ") ORDER BY position, created_at"
  ).bind(...ids).all();
  const byTodo = {};
  for (const s of results || []) (byTodo[s.todo_id] = byTodo[s.todo_id] || []).push(subOut(s));
  return rows.map((r) => ({ ...r, subtasks: byTodo[r.id] || [] }));
}

const subOut = (s) => ({
  id: s.id, todoId: s.todo_id, text: s.text, done: !!s.done,
  position: Number(s.position || 0), createdAt: s.created_at, updatedAt: s.updated_at,
});

async function todosList(env, url, includeDeletedDefault = false) {
  const p = url.searchParams;
  const where = [];
  const binds = [];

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
  const sql = "SELECT * FROM todos" + (where.length ? " WHERE " + where.join(" AND ") : "") +
    " ORDER BY created_at DESC LIMIT ? OFFSET ?";
  const { results } = await env.DB.prepare(sql).bind(...binds, limit, offset).all();
  const rows = results || [];
  const withSubs = p.get("with") === "subtasks" || p.get("include") === "subtasks";
  return json((withSubs ? await attachSubtasks(env, rows) : rows).map(out));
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
  const txt = b.text.trim().slice(0, MAX_TEXT);
  if (!txt && !b.deleted) return err("empty_text");

  const externalId = text(b.externalId || b.external_id || request.headers.get("Idempotency-Key") || "", 200) || null;
  if (externalId) {
    const existing = await env.DB.prepare("SELECT * FROM todos WHERE external_id = ?").bind(externalId).first();
    if (existing) return json(out(existing), 200, { "X-Idempotent-Replay": "true" });
  }

  const now = Date.now();
  const tid = b.id === undefined ? crypto.randomUUID() : b.id;
  if (!cleanId(tid)) return err("bad_id");
  const updated = clampTime(b.updatedAt, now);
  const created = clampTime(b.createdAt, updated);
  const v = todoValues(b, now, null);

  const sql = "INSERT INTO todos (" + TODO_COLS.join(",") + ") VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17,?18,?19,?20,?21,?22) " +
    "ON CONFLICT(id) DO UPDATE SET " +
    "text=excluded.text, done=excluded.done, deleted=excluded.deleted, updated_at=excluded.updated_at, " +
    "due_date=excluded.due_date, tag=excluded.tag, emoji=excluded.emoji, " +
    "time=CASE WHEN ?23 THEN excluded.time ELSE todos.time END, " +
    "repeat_rule=CASE WHEN ?24 THEN excluded.repeat_rule ELSE todos.repeat_rule END, " +
    "repeat_until=CASE WHEN ?25 THEN excluded.repeat_until ELSE todos.repeat_until END, " +
    "duration_min=CASE WHEN ?26 THEN excluded.duration_min ELSE todos.duration_min END, " +
    "all_day=CASE WHEN ?27 THEN excluded.all_day ELSE todos.all_day END, " +
    "end_date=CASE WHEN ?28 THEN excluded.end_date ELSE todos.end_date END, " +
    "description=CASE WHEN ?29 THEN excluded.description ELSE todos.description END, " +
    "priority=CASE WHEN ?30 THEN excluded.priority ELSE todos.priority END, " +
    "status=CASE WHEN ?31 THEN excluded.status ELSE todos.status END, " +
    "tz=CASE WHEN ?32 THEN excluded.tz ELSE todos.tz END, " +
    "reminder_min=CASE WHEN ?33 THEN excluded.reminder_min ELSE todos.reminder_min END, " +
    "external_id=COALESCE(todos.external_id, excluded.external_id), " +
    "link=CASE WHEN ?34 THEN excluded.link ELSE todos.link END " +
    "WHERE excluded.updated_at >= todos.updated_at";

  const flags = [
    has(b, "time"), has(b, "repeat"), has(b, "repeatUntil"), has(b, "durationMin"),
    has(b, "allDay") || has(b, "all_day"), has(b, "endDate") || has(b, "end_date"),
    has(b, "description"), has(b, "priority"), has(b, "status"), has(b, "tz"),
    has(b, "reminderMin"), has(b, "link"),
  ].map((x) => (x ? 1 : 0));

  try {
    await env.DB.prepare(sql).bind(
      tid, txt, v.done, b.deleted ? 1 : 0, created, updated,
      v.due_date, v.tag, v.emoji, v.time, v.repeat_rule, v.repeat_until, v.duration_min, v.all_day, v.end_date,
      v.description, v.priority, v.status, v.tz, v.reminder_min, externalId, v.link,
      ...flags
    ).run();
  } catch (e) {
    if (externalId) {
      const existing = await env.DB.prepare("SELECT * FROM todos WHERE external_id = ?").bind(externalId).first();
      if (existing) return json(out(existing), 200, { "X-Idempotent-Replay": "true" });
    }
    throw e;
  }

  const row = await env.DB.prepare("SELECT * FROM todos WHERE id = ?").bind(tid).first();
  await logActivity(env, auth.actor, row.done ? "task.completed" : "task.created", "task", tid, { text: txt });
  await fireWebhooks(env, ctx, "task.created", out(row));
  return json(out(row), 201);
}

async function todoGet(env, id) {
  const row = await env.DB.prepare("SELECT * FROM todos WHERE id = ?").bind(id).first();
  if (!row) return err("not_found", 404);
  const [withSubs] = await attachSubtasks(env, [row]);
  return json(out(withSubs));
}

async function todoPatch(env, ctx, id, b, auth) {
  if (!b) return err("bad_request");
  const row = await env.DB.prepare("SELECT * FROM todos WHERE id = ?").bind(id).first();
  if (!row || row.deleted) return err("not_found", 404);

  const txt = typeof b.text === "string" ? b.text.trim().slice(0, MAX_TEXT) : row.text;
  if (!txt) return err("empty_text");
  const v = todoValues(b, Date.now(), row);
  const updated = Math.max(clampTime(b.updatedAt, Date.now()), row.updated_at);

  await env.DB.prepare(
    "UPDATE todos SET text = ?, done = ?, updated_at = ?, due_date = ?, tag = ?, emoji = ?, time = ?, " +
    "repeat_rule = ?, repeat_until = ?, duration_min = ?, all_day = ?, end_date = ?, description = ?, " +
    "priority = ?, status = ?, tz = ?, reminder_min = ?, link = ? WHERE id = ?"
  ).bind(txt, v.done, updated, v.due_date, v.tag, v.emoji, v.time, v.repeat_rule, v.repeat_until,
         v.duration_min, v.all_day, v.end_date, v.description, v.priority, v.status, v.tz, v.reminder_min, v.link, id).run();

  const after = await env.DB.prepare("SELECT * FROM todos WHERE id = ?").bind(id).first();
  const action = !row.done && after.done ? "task.completed" : "task.updated";
  await logActivity(env, auth.actor, action, "task", id, { text: after.text });
  await fireWebhooks(env, ctx, action, out(after));
  return json(out(after));
}

async function todoDelete(env, ctx, id, auth) {
  const res = await env.DB.prepare("UPDATE todos SET deleted = 1, updated_at = ? WHERE id = ? AND deleted = 0")
    .bind(Date.now(), id).run();
  if (!res.meta.changes) return err("not_found", 404);
  await logActivity(env, auth.actor, "task.deleted", "task", id, null);
  await fireWebhooks(env, ctx, "task.deleted", { id });
  return json({ ok: true });
}

async function todoBulk(env, ctx, b, auth) {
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
        const r = await env.DB.prepare("UPDATE todos SET deleted = 1, updated_at = ? WHERE id = ? AND deleted = 0").bind(now, id).run();
        changed += r.meta.changes || 0;
      }
      await fireWebhooks(env, ctx, "task.deleted", { ids });
    } else if (action === "complete" || action === "done" || action === "uncomplete" || action === "reopen") {
      const done = action === "complete" || action === "done" ? 1 : 0;
      const status = done ? "done" : "open";
      for (const id of ids) {
        const r = await env.DB.prepare("UPDATE todos SET done = ?, status = ?, updated_at = ? WHERE id = ? AND deleted = 0")
          .bind(done, status, now, id).run();
        changed += r.meta.changes || 0;
      }
      await fireWebhooks(env, ctx, done ? "task.completed" : "task.reopened", { ids });
    } else if (action === "archive") {
      for (const id of ids) {
        const r = await env.DB.prepare("UPDATE todos SET status = 'archived', updated_at = ? WHERE id = ? AND deleted = 0").bind(now, id).run();
        changed += r.meta.changes || 0;
      }
      await fireWebhooks(env, ctx, "task.archived", { ids });
    } else if (action === "move" || action === "set") {
      const tag = cleanId(b.category ?? b.tag) || "";
      const fields = b.fields && typeof b.fields === "object" ? b.fields : null;
      for (const id of ids) {
        if (fields) {
          const row = await env.DB.prepare("SELECT * FROM todos WHERE id = ?").bind(id).first();
          if (!row || row.deleted) continue;
          const v = todoValues({ ...fields, tag: has(fields, "category") ? fields.category : tag || row.tag }, now, row);
          const r = await env.DB.prepare(
            "UPDATE todos SET tag = ?, priority = ?, due_date = ?, status = ?, done = ?, updated_at = ? WHERE id = ?"
          ).bind(v.tag, v.priority, v.due_date, v.status, v.done, now, id).run();
          changed += r.meta.changes || 0;
        } else {
          const r = await env.DB.prepare("UPDATE todos SET tag = ?, updated_at = ? WHERE id = ? AND deleted = 0").bind(tag, now, id).run();
          changed += r.meta.changes || 0;
        }
      }
      await fireWebhooks(env, ctx, "task.updated", { ids, category: tag });
    } else if (Array.isArray(b.update)) {
      for (const patch of b.update.slice(0, 200)) {
        const id = cleanId(patch && patch.id);
        if (!id) continue;
        const res = await todoPatch(env, ctx, id, patch, auth);
        if (res.status < 300) changed++;
      }
    }
  } else if (Array.isArray(b.update)) {
    for (const patch of b.update.slice(0, 200)) {
      const id = cleanId(patch && patch.id);
      if (!id) continue;
      const res = await todoPatch(env, ctx, id, patch, auth);
      if (res.status < 300) changed++;
    }
  }

  await logActivity(env, auth.actor, "task.bulk", "task", null, { action, count: changed });
  return json({ ok: true, action, changed });
}

/* ---------- المهام الفرعية ---------- */

async function subtasksList(env, todoId) {
  const { results } = await env.DB.prepare("SELECT * FROM subtasks WHERE todo_id = ? ORDER BY position, created_at").bind(todoId).all();
  return json((results || []).map(subOut));
}

async function subtaskCreate(env, todoId, b, auth) {
  const todo = await env.DB.prepare("SELECT id FROM todos WHERE id = ? AND deleted = 0").bind(todoId).first();
  if (!todo) return err("not_found", 404);
  const txt = text(b && b.text, 200);
  if (!txt) return err("empty_text");
  const now = Date.now();
  const id = crypto.randomUUID();
  const pos = Number.isFinite(Number(b.position))
    ? Math.round(Number(b.position))
    : ((await env.DB.prepare("SELECT COALESCE(MAX(position), -1) AS m FROM subtasks WHERE todo_id = ?").bind(todoId).first())?.m ?? -1) + 1;
  await env.DB.prepare("INSERT INTO subtasks (id, todo_id, text, done, position, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)")
    .bind(id, todoId, txt, b.done ? 1 : 0, pos, now, now).run();
  await logActivity(env, auth.actor, "subtask.created", "subtask", id, { todoId });
  return json(subOut(await env.DB.prepare("SELECT * FROM subtasks WHERE id = ?").bind(id).first()), 201);
}

async function subtaskPatch(env, id, b, auth) {
  const row = await env.DB.prepare("SELECT * FROM subtasks WHERE id = ?").bind(id).first();
  if (!row) return err("not_found", 404);
  const txt = has(b, "text") ? text(b.text, 200) : row.text;
  if (!txt) return err("empty_text");
  const done = has(b, "done") ? (b.done ? 1 : 0) : row.done;
  const pos = has(b, "position") && Number.isFinite(Number(b.position)) ? Math.round(Number(b.position)) : row.position;
  await env.DB.prepare("UPDATE subtasks SET text = ?, done = ?, position = ?, updated_at = ? WHERE id = ?")
    .bind(txt, done, pos, Date.now(), id).run();
  return json(subOut(await env.DB.prepare("SELECT * FROM subtasks WHERE id = ?").bind(id).first()));
}

async function subtaskDelete(env, id) {
  const r = await env.DB.prepare("DELETE FROM subtasks WHERE id = ?").bind(id).run();
  if (!r.meta.changes) return err("not_found", 404);
  return json({ ok: true });
}

/* ================= التوكنات الشخصية ================= */

const TOKEN_PREFIX = "gt_";
const tokenOut = (r) => ({
  id: r.id, name: r.name, scopes: String(r.scopes || "").split(",").filter(Boolean),
  createdAt: r.created_at, lastUsedAt: r.last_used_at || null, revoked: !!r.revoked_at, revokedAt: r.revoked_at || null,
});

async function tokensList(env) {
  const { results } = await env.DB.prepare("SELECT * FROM api_tokens ORDER BY created_at DESC").all();
  return json((results || []).map(tokenOut));
}

async function tokensCreate(env, b, auth) {
  const name = text(b && b.name, 60) || "Token";
  const rawScopes = Array.isArray(b && b.scopes) ? b.scopes : String((b && b.scopes) || "read,write").split(",");
  const scopes = rawScopes.map((s) => String(s).trim().toLowerCase()).filter((s) => s === "read" || s === "write");
  if (!scopes.length) return err("bad_scopes");
  const value = TOKEN_PREFIX + Array.from(crypto.getRandomValues(new Uint8Array(24))).map((x) => x.toString(16).padStart(2, "0")).join("");
  const id = crypto.randomUUID();
  await env.DB.prepare("INSERT INTO api_tokens (id, name, token_hash, scopes, created_at) VALUES (?, ?, ?, ?, ?)")
    .bind(id, name, await sha256Hex(value), scopes.join(","), Date.now()).run();
  await logActivity(env, auth.actor, "token.created", "token", id, { name, scopes });
  return json({ id, name, scopes, token: value, createdAt: Date.now() }, 201);
}

async function tokensRevoke(env, id, auth) {
  const row = await env.DB.prepare("SELECT * FROM api_tokens WHERE id = ?").bind(id).first();
  if (!row) return err("not_found", 404);
  if (!row.revoked_at) {
    await env.DB.prepare("UPDATE api_tokens SET revoked_at = ? WHERE id = ?").bind(Date.now(), id).run();
    await logActivity(env, auth.actor, "token.revoked", "token", id, { name: row.name });
  }
  return json({ ok: true, id });
}

/* ================= إحصائيات، نشاط، تصدير واستيراد ================= */

const dayKey = (ms) => new Date(ms).toISOString().slice(0, 10);

async function stats(env, url) {
  const days = Math.min(Math.max(Number(url.searchParams.get("days")) || 30, 1), 365);
  const { results: rows } = await env.DB.prepare("SELECT * FROM todos WHERE deleted = 0").all();
  const cats = await categoriesList(env);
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

  // الإنجاز باليوم من updated_at للمهام المنجزة
  const perDay = {};
  for (let i = days - 1; i >= 0; i--) perDay[dayKey(now - i * 24 * 3600 * 1000)] = 0;
  for (const r of rows) {
    if (!r.done || r.updated_at < since) continue;
    const k = dayKey(r.updated_at);
    if (k in perDay) perDay[k]++;
  }

  // سلسلة الإنجاز: أيام متتالية فيها مهمة واحدة على الأقل خلصت (لحد النهارده أو امبارح)
  const allDoneDays = new Set();
  for (const r of rows) if (r.done) allDoneDays.add(dayKey(r.updated_at));
  let streak = 0;
  let cursor = now;
  if (!allDoneDays.has(dayKey(now))) cursor = now - 24 * 3600 * 1000; // لو النهارده لسه فاضي، السلسلة بتعد من امبارح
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

async function activityList(env, url) {
  const limit = Math.min(Math.max(Number(url.searchParams.get("limit")) || 100, 1), 500);
  const offset = Math.max(Number(url.searchParams.get("offset")) || 0, 0);
  const { results } = await env.DB.prepare("SELECT * FROM activity ORDER BY ts DESC LIMIT ? OFFSET ?").bind(limit, offset).all();
  return json((results || []).map((r) => ({
    id: r.id, ts: r.ts, actor: r.actor, action: r.action, entity: r.entity, entityId: r.entity_id,
    detail: r.detail ? safeParse(r.detail) : null,
  })));
}

const safeParse = (s) => { try { return JSON.parse(s); } catch { return s; } };

async function exportData(env, url) {
  const format = (url.searchParams.get("format") || "json").toLowerCase();
  const { results: rows } = await env.DB.prepare("SELECT * FROM todos ORDER BY created_at").all();
  const cats = await categoriesList(env);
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

async function importData(env, b, auth) {
  if (!b) return err("bad_request");
  const cats = Array.isArray(b.categories) ? b.categories : [];
  const tasks = Array.isArray(b.tasks) ? b.tasks : Array.isArray(b.items) ? b.items : [];
  let createdCats = 0, createdTasks = 0, updatedTasks = 0, skipped = 0;

  for (const c of cats.slice(0, 200)) {
    const id = cleanId(c && c.id) || slugify(c && c.name);
    const name = text(c && c.name, 60);
    if (!name) { skipped++; continue; }
    const existing = await env.DB.prepare("SELECT * FROM categories WHERE id = ?").bind(id).first();
    if (existing) {
      await env.DB.prepare("UPDATE categories SET name = ?, color = ?, icon = ?, position = ?, deleted = 0, updated_at = ? WHERE id = ?")
        .bind(name, cleanColor(c.color) || existing.color, cleanEmoji(c.icon), Number.isFinite(Number(c.position)) ? Math.round(Number(c.position)) : existing.position, Date.now(), id).run();
    } else {
      const now = Date.now();
      await env.DB.prepare("INSERT INTO categories (id, name, color, icon, position, deleted, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 0, ?, ?)")
        .bind(id, name, cleanColor(c.color) || CAT_COLORS[createdCats % CAT_COLORS.length], cleanEmoji(c.icon), Number.isFinite(Number(c.position)) ? Math.round(Number(c.position)) : createdCats, now, now).run();
      createdCats++;
    }
  }

  for (const t of tasks.slice(0, 5000)) {
    if (!t || typeof t.text !== "string") { skipped++; continue; }
    const id = cleanId(t.id) || crypto.randomUUID();
    const existing = await env.DB.prepare("SELECT * FROM todos WHERE id = ?").bind(id).first();
    if (existing && Number(t.updatedAt || 0) <= existing.updated_at) { skipped++; continue; }
    const res = await todoCreate(env, null, new Request("https://x/", { method: "POST" }), { ...t, id }, auth);
    if (res.status >= 300) { skipped++; continue; }
    if (existing) updatedTasks++; else createdTasks++;
  }
  await logActivity(env, auth.actor, "data.imported", "data", null, { createdCats, createdTasks, updatedTasks, skipped });
  return json({ ok: true, createdCategories: createdCats, createdTasks, updatedTasks, skipped });
}

/* ================= الويبهوكس ================= */

const hookOut = (r) => ({
  id: r.id, url: r.url, events: String(r.events || "*").split(",").filter(Boolean),
  active: !!r.active, createdAt: r.created_at, lastStatus: r.last_status ?? null, lastFiredAt: r.last_fired_at ?? null,
  secretSet: !!r.secret,
});

async function webhooksList(env) {
  const { results } = await env.DB.prepare("SELECT * FROM webhooks ORDER BY created_at DESC").all();
  return json((results || []).map(hookOut));
}

async function webhooksCreate(env, b, auth) {
  const url = cleanUrl(b && b.url);
  if (!url) return err("bad_url");
  const events = Array.isArray(b.events) && b.events.length ? b.events.join(",") : "*";
  const secret = text(b.secret, 100) || "whsec_" + Array.from(crypto.getRandomValues(new Uint8Array(16))).map((x) => x.toString(16).padStart(2, "0")).join("");
  const id = crypto.randomUUID();
  await env.DB.prepare("INSERT INTO webhooks (id, url, secret, events, active, created_at) VALUES (?, ?, ?, ?, 1, ?)")
    .bind(id, url, secret, events, Date.now()).run();
  await logActivity(env, auth.actor, "webhook.created", "webhook", id, { url, events });
  return json({ ...hookOut(await env.DB.prepare("SELECT * FROM webhooks WHERE id = ?").bind(id).first()), secret }, 201);
}

async function webhooksDelete(env, id, auth) {
  const r = await env.DB.prepare("DELETE FROM webhooks WHERE id = ?").bind(id).run();
  if (!r.meta.changes) return err("not_found", 404);
  await logActivity(env, auth.actor, "webhook.deleted", "webhook", id, null);
  return json({ ok: true });
}

/* ================= المرفقات الصغيرة ================= */

const attOut = (r) => ({ id: r.id, todoId: r.todo_id, filename: r.filename, mime: r.mime, size: Number(r.size || 0), createdAt: r.created_at, url: "/attachments/" + r.id });

async function attachmentsList(env, todoId) {
  const { results } = await env.DB.prepare("SELECT id, todo_id, filename, mime, size, created_at FROM attachments WHERE todo_id = ? ORDER BY created_at").bind(todoId).all();
  return json((results || []).map(attOut));
}

async function attachmentCreate(env, todoId, b, auth) {
  const todo = await env.DB.prepare("SELECT id FROM todos WHERE id = ? AND deleted = 0").bind(todoId).first();
  if (!todo) return err("not_found", 404);
  const filename = text(b && b.filename, 120);
  const data = typeof (b && b.data) === "string" ? b.data : "";
  if (!filename || !data) return err("bad_request");
  const size = Math.floor((data.length * 3) / 4);
  if (size > MAX_ATTACH) return err("too_large", 413);
  const id = crypto.randomUUID();
  await env.DB.prepare("INSERT INTO attachments (id, todo_id, filename, mime, size, data, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)")
    .bind(id, todoId, filename, text(b.mime, 100) || "application/octet-stream", size, data, Date.now()).run();
  await logActivity(env, auth.actor, "attachment.added", "attachment", id, { todoId, filename, size });
  return json(attOut(await env.DB.prepare("SELECT id, todo_id, filename, mime, size, created_at FROM attachments WHERE id = ?").bind(id).first()), 201);
}

async function attachmentGet(env, id) {
  const r = await env.DB.prepare("SELECT * FROM attachments WHERE id = ?").bind(id).first();
  if (!r) return err("not_found", 404);
  const bin = Uint8Array.from(atob(r.data), (c) => c.charCodeAt(0));
  return new Response(bin, {
    headers: {
      "Content-Type": r.mime || "application/octet-stream",
      "Content-Disposition": 'inline; filename="' + String(r.filename).replace(/"/g, "") + '"',
      "Cache-Control": "private, max-age=300",
      ...CORS,
    },
  });
}

async function attachmentDelete(env, id) {
  const r = await env.DB.prepare("DELETE FROM attachments WHERE id = ?").bind(id).run();
  if (!r.meta.changes) return err("not_found", 404);
  return json({ ok: true });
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

  return {
    openapi: "3.1.0",
    info: {
      title: "GlassTodo API",
      version: "2.0.0",
      description:
        "API المهام والتصنيفات على Cloudflare Worker + D1. المصادقة بـ Authorization: Bearer <توكن>، " +
        "والتوكن إما كلمة سر المزامنة (كل الصلاحيات) أو Personal Access Token بصلاحيات read/write. " +
        "لمنع تكرار المهام ابعت external_id (أو هيدر Idempotency-Key) مع نفس المهمة.",
    },
    servers: [{ url: origin }],
    security: [{ bearerAuth: [] }],
    components: {
      securitySchemes: { bearerAuth: { type: "http", scheme: "bearer" } },
      schemas: { Task: task, Category: category, Error: { type: "object", properties: { error: { type: "string" } } } },
    },
    paths: {
      "/todos": {
        get: {
          summary: "كل المهام",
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
        get: { summary: "مهمة واحدة", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ $ref: "#/components/schemas/Task" }), 404: errResp } },
        patch: {
          summary: "تعديل جزئي",
          parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }],
          requestBody: jsonBody({ type: "object", properties: task.properties }),
          responses: { 200: okJson({ $ref: "#/components/schemas/Task" }), 404: errResp },
        },
        delete: { summary: "حذف", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }), 404: errResp } },
      },
      "/todos/bulk": {
        post: {
          summary: "تعديل جماعي",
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
        get: { summary: "خطوات المهمة", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "array", items: { type: "object" } }) } },
        post: {
          summary: "إضافة خطوة",
          parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }],
          requestBody: jsonBody({ type: "object", required: ["text"], properties: { text: { type: "string" }, done: { type: "boolean" }, position: { type: "integer" } } }),
          responses: { 201: okJson({ type: "object" }) },
        },
      },
      "/subtasks/{id}": {
        patch: { summary: "تعديل خطوة", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], requestBody: jsonBody({ type: "object", properties: { text: { type: "string" }, done: { type: "boolean" }, position: { type: "integer" } } }), responses: { 200: okJson({ type: "object" }) } },
        delete: { summary: "حذف خطوة", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }) } },
      },
      "/categories": {
        get: { summary: "التصنيفات", responses: { 200: okJson({ type: "array", items: { $ref: "#/components/schemas/Category" } }) } },
        post: {
          summary: "إضافة تصنيف",
          requestBody: jsonBody({ type: "object", required: ["name"], properties: { name: { type: "string" }, color: { type: "string" }, icon: { type: "string" }, position: { type: "integer" }, id: { type: "string" } } }),
          responses: { 201: okJson({ $ref: "#/components/schemas/Category" }) },
        },
      },
      "/categories/{id}": {
        patch: { summary: "تعديل تصنيف", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], requestBody: jsonBody({ type: "object", properties: { name: { type: "string" }, color: { type: "string" }, icon: { type: "string" }, position: { type: "integer" } } }), responses: { 200: okJson({ $ref: "#/components/schemas/Category" }) } },
        delete: { summary: "حذف تصنيف", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }, { name: "reassign", in: "query", schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }) } },
      },
      "/categories/reorder": {
        post: { summary: "ترتيب التصنيفات", requestBody: jsonBody({ type: "object", required: ["order"], properties: { order: { type: "array", items: { type: "string" } } } }), responses: { 200: okJson({ type: "array", items: { $ref: "#/components/schemas/Category" } }) } },
      },
      "/tokens": {
        get: { summary: "التوكنات (بدون القيم) — بكلمة سر المزامنة بس", responses: { 200: okJson({ type: "array", items: { type: "object" } }), 403: errResp } },
        post: {
          summary: "إنشاء توكن شخصي — القيمة بترجع مرة واحدة بس",
          requestBody: jsonBody({ type: "object", properties: { name: { type: "string" }, scopes: { type: "array", items: { type: "string", enum: ["read", "write"] } } } }),
          responses: { 201: okJson({ type: "object", properties: { id: { type: "string" }, token: { type: "string" }, scopes: { type: "array", items: { type: "string" } } } }) },
        },
      },
      "/tokens/{id}": {
        delete: { summary: "إلغاء توكن", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }) } },
      },
      "/stats": { get: { summary: "إحصائيات وسلسلة إنجاز", parameters: [{ name: "days", in: "query", schema: { type: "integer" } }], responses: { 200: okJson({ type: "object" }) } } },
      "/activity": { get: { summary: "سجل النشاط", parameters: [{ name: "limit", in: "query", schema: { type: "integer" } }], responses: { 200: okJson({ type: "array", items: { type: "object" } }) } } },
      "/export": { get: { summary: "تصدير", parameters: [{ name: "format", in: "query", schema: { type: "string", enum: ["json", "csv"] } }], responses: { 200: { description: "ملف" } } } },
      "/import": { post: { summary: "استيراد", requestBody: jsonBody({ type: "object", properties: { tasks: { type: "array", items: { $ref: "#/components/schemas/Task" } }, categories: { type: "array", items: { $ref: "#/components/schemas/Category" } } } }), responses: { 200: okJson({ type: "object" }) } } },
      "/webhooks": {
        get: { summary: "الويبهوكس", responses: { 200: okJson({ type: "array", items: { type: "object" } }) } },
        post: { summary: "إضافة ويبهوك", requestBody: jsonBody({ type: "object", required: ["url"], properties: { url: { type: "string" }, events: { type: "array", items: { type: "string" } } } }), responses: { 201: okJson({ type: "object" }) } },
      },
      "/webhooks/{id}": { delete: { summary: "حذف ويبهوك", parameters: [{ name: "id", in: "path", required: true, schema: { type: "string" } }], responses: { 200: okJson({ type: "object" }) } } },
    },
  };
}

/* ================= الراوتر ================= */

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const method = request.method;
    if (method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });

    const p = url.pathname.replace(/\/+$/, "") || "/";

    if (p === "/openapi.json") return json(openapi(url));
    if (p === "/health") return json({ ok: true, time: Date.now() });

    const auth = await authorize(request, env);
    if (!auth.ok) return err("unauthorized", 401);
    if (needsWrite(method) && !auth.scopes.includes("write")) return err("read_only_token", 403);

    try {
      if (p === "/todos") {
        if (method === "GET") {
          const hasFilter = ["q", "category", "tag", "status", "due_from", "due_to", "done", "external_id", "limit", "offset"]
            .some((k) => url.searchParams.has(k));
          if (!hasFilter) {
            await env.DB.prepare("DELETE FROM todos WHERE deleted = 1 AND updated_at < ?").bind(Date.now() - TOMBSTONE_TTL_MS).run();
          }
          return await todosList(env, url, !hasFilter);
        }
        if (method === "POST") return await todoCreate(env, ctx, request, await readBody(request), auth);
        return err("method_not_allowed", 405);
      }

      if (p === "/todos/bulk" && method === "POST") return await todoBulk(env, ctx, await readBody(request), auth);

      let m = /^\/todos\/([^/]+)\/subtasks$/.exec(p);
      if (m) {
        const id = decodeURIComponent(m[1]);
        if (method === "GET") return await subtasksList(env, id);
        if (method === "POST") return await subtaskCreate(env, id, await readBody(request), auth);
        return err("method_not_allowed", 405);
      }

      m = /^\/todos\/([^/]+)\/attachments$/.exec(p);
      if (m) {
        const id = decodeURIComponent(m[1]);
        if (method === "GET") return await attachmentsList(env, id);
        if (method === "POST") return await attachmentCreate(env, id, await readBody(request), auth);
        return err("method_not_allowed", 405);
      }

      m = /^\/todos\/([^/]+)$/.exec(p);
      if (m) {
        const id = decodeURIComponent(m[1]);
        if (method === "GET") return await todoGet(env, id);
        if (method === "PATCH" || method === "PUT") return await todoPatch(env, ctx, id, await readBody(request), auth);
        if (method === "DELETE") return await todoDelete(env, ctx, id, auth);
        return err("method_not_allowed", 405);
      }

      m = /^\/subtasks\/([^/]+)$/.exec(p);
      if (m) {
        const id = decodeURIComponent(m[1]);
        if (method === "PATCH" || method === "PUT") return await subtaskPatch(env, id, await readBody(request), auth);
        if (method === "DELETE") return await subtaskDelete(env, id);
        return err("method_not_allowed", 405);
      }

      if (p === "/categories") {
        if (method === "GET") return json(await categoriesList(env));
        if (method === "POST") return await categoriesCreate(env, await readBody(request), auth);
        return err("method_not_allowed", 405);
      }
      if (p === "/categories/reorder" && method === "POST") return await categoriesReorder(env, await readBody(request), auth);
      m = /^\/categories\/([^/]+)$/.exec(p);
      if (m) {
        const id = decodeURIComponent(m[1]);
        if (method === "PATCH" || method === "PUT") return await categoriesPatch(env, id, await readBody(request), auth);
        if (method === "DELETE") return await categoriesDelete(env, id, url, auth);
        return err("method_not_allowed", 405);
      }

      if (p === "/tokens") {
        if (!isAdmin(auth)) return err("admin_only", 403);
        if (method === "GET") return await tokensList(env);
        if (method === "POST") return await tokensCreate(env, await readBody(request), auth);
        return err("method_not_allowed", 405);
      }
      m = /^\/tokens\/([^/]+)$/.exec(p);
      if (m) {
        if (!isAdmin(auth)) return err("admin_only", 403);
        if (method === "DELETE") return await tokensRevoke(env, decodeURIComponent(m[1]), auth);
        return err("method_not_allowed", 405);
      }

      if (p === "/stats" && method === "GET") return await stats(env, url);
      if (p === "/activity" && method === "GET") return await activityList(env, url);
      if (p === "/export" && method === "GET") return await exportData(env, url);
      if (p === "/import" && method === "POST") return await importData(env, await readBody(request), auth);

      if (p === "/webhooks") {
        if (method === "GET") return await webhooksList(env);
        if (method === "POST") return await webhooksCreate(env, await readBody(request), auth);
        return err("method_not_allowed", 405);
      }
      m = /^\/webhooks\/([^/]+)$/.exec(p);
      if (m && method === "DELETE") return await webhooksDelete(env, decodeURIComponent(m[1]), auth);

      m = /^\/attachments\/([^/]+)$/.exec(p);
      if (m) {
        const id = decodeURIComponent(m[1]);
        if (method === "GET") return await attachmentGet(env, id);
        if (method === "DELETE") return await attachmentDelete(env, id);
        return err("method_not_allowed", 405);
      }

      return err("not_found", 404);
    } catch (e) {
      return json({ error: "server_error", message: String(e && e.message || e).slice(0, 300) }, 500);
    }
  },
};
