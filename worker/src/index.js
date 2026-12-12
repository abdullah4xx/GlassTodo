// GlassTodo API: Cloudflare Worker + D1.
// الحقول: id, text, done, deleted, createdAt, updatedAt, dueDate (yyyy-MM-dd أو null), tag, emoji,
//        time (HH:mm أو null), repeat (null | all | count:N | dow:1,3,5), durationMin (دقايق أو null),
//        allDay (true لو المهمة واخدة يومها كله), endDate (آخر يوم لو ممتدة من يوم ليوم، أو null)
// GET /todos            -> كل المهام (بما فيها المحذوفة deleted=true علشان الموبايل يعرف)
// POST /todos           -> upsert بمعرّف من العميل (id, text, done, deleted, updatedAt, createdAt)
// PATCH /todos/:id      -> تعديل جزئي (text / done)
// DELETE /todos/:id     -> حذف (tombstone)
// كل الطلبات محتاجة: Authorization: Bearer <API_TOKEN>

const MAX_TEXT = 500;
const TOMBSTONE_TTL_MS = 30 * 24 * 3600 * 1000;

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET,POST,PATCH,DELETE,OPTIONS",
  "Access-Control-Allow-Headers": "Authorization,Content-Type",
  "Access-Control-Max-Age": "86400",
};

const json = (data, status = 200) =>
  new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store", ...CORS },
  });

const out = (r) => ({
  id: r.id,
  text: r.text,
  done: !!r.done,
  deleted: !!r.deleted,
  createdAt: r.created_at,
  updatedAt: r.updated_at,
  dueDate: r.due_date || null,
  tag: r.tag || "",
  emoji: r.emoji || "",
  time: r.time || null,
  repeat: r.repeat_rule || null,
  durationMin: r.duration_min == null ? null : Number(r.duration_min),
  allDay: !!r.all_day,
  endDate: r.end_date || null,
});

const TAGS = new Set(["", "work", "shopping", "personal", "groceries"]);
const cleanTag = (v) => (typeof v === "string" && TAGS.has(v) ? v : "");
const cleanDate = (v) => (typeof v === "string" && /^\d{4}-\d{2}-\d{2}$/.test(v) ? v : null);
const cleanEmoji = (v) => (typeof v === "string" ? Array.from(v).slice(0, 4).join("") : "");
// وقت المهمة HH:mm، شكل التكرار، والمدة بالدقايق — كلهم اختياريين
const cleanTime = (v) => (typeof v === "string" && /^([01]\d|2[0-3]):[0-5]\d$/.test(v.trim()) ? v.trim() : null);
const cleanRepeat = (v) => {
  if (typeof v !== "string") return null;
  const s = v.trim();
  if (s === "all") return s;
  const c = /^count:(\d{1,2})$/.exec(s);
  if (c) return Number(c[1]) >= 2 && Number(c[1]) <= 60 ? `count:${Number(c[1])}` : null;
  return /^dow:[1-7](?:,[1-7]){0,6}$/.test(s) ? s : null;
};
const cleanDuration = (v) => {
  const n = Number(v);
  return Number.isFinite(n) && n > 0 && n <= 24 * 60 ? Math.round(n) : null;
};
// آخر يوم في المهمة: لازم يكون بعد أول يوم، وإلا معناها إنها في يوم واحد
const cleanEnd = (due, end) => {
  const e = cleanDate(end);
  return e && due && e > due ? e : null;
};

// مقارنة بوقت ثابت علشان التوكن
async function authorized(request, env) {
  const expected = env.API_TOKEN;
  if (!expected) return false;
  const m = /^Bearer (.+)$/.exec(request.headers.get("Authorization") || "");
  if (!m) return false;
  const enc = new TextEncoder();
  const [a, b] = await Promise.all([
    crypto.subtle.digest("SHA-256", enc.encode(m[1])),
    crypto.subtle.digest("SHA-256", enc.encode(expected)),
  ]);
  const x = new Uint8Array(a), y = new Uint8Array(b);
  let diff = 0;
  for (let i = 0; i < x.length; i++) diff |= x[i] ^ y[i];
  return diff === 0;
}

const validId = (id) => typeof id === "string" && /^[A-Za-z0-9_-]{1,64}$/.test(id);

function clampTime(v, now) {
  const n = Number(v);
  if (!Number.isFinite(n) || n <= 0) return now;
  return Math.min(Math.floor(n), now + 24 * 3600 * 1000); // مش أبعد من يوم قدام
}

async function readBody(request) {
  try { return await request.json(); } catch { return null; }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });

    const m = /^\/todos(?:\/([^/]+))?\/?$/.exec(url.pathname);
    if (!m) return json({ error: "not_found" }, 404);
    if (!(await authorized(request, env))) return json({ error: "unauthorized" }, 401);

    const id = m[1] ? decodeURIComponent(m[1]) : null;
    const now = Date.now();
    const db = env.DB;

    if (!id && request.method === "GET") {
      // تنضيف tombstones القديمة
      await db.prepare("DELETE FROM todos WHERE deleted = 1 AND updated_at < ?").bind(now - TOMBSTONE_TTL_MS).run();
      const { results } = await db.prepare("SELECT * FROM todos ORDER BY created_at DESC").all();
      return json(results.map(out));
    }

    if (!id && request.method === "POST") {
      const b = await readBody(request);
      if (!b || typeof b.text !== "string") return json({ error: "bad_request" }, 400);
      const text = b.text.trim().slice(0, MAX_TEXT);
      if (!text && !b.deleted) return json({ error: "empty_text" }, 400);
      const tid = b.id === undefined ? crypto.randomUUID() : b.id;
      if (!validId(tid)) return json({ error: "bad_id" }, 400);
      const updated = clampTime(b.updatedAt, now);
      const created = clampTime(b.createdAt, updated);
      // last-write-wins: بنكتب بس لو updatedAt أحدث أو يساوي القديم
      // الحقول الاختيارية بتتكتب بس لو العميل بعتها، فعميل قديم (أو الصفحة) مش بيمسح وقت مهمة موجود
      const has = (k) => Object.prototype.hasOwnProperty.call(b, k);
      const due = cleanDate(b.dueDate);
      const endDate = cleanEnd(due, b.endDate);
      const allDay = b.allDay ? 1 : 0;
      await db.prepare(
        `INSERT INTO todos (id, text, done, deleted, created_at, updated_at, due_date, tag, emoji, time, repeat_rule, duration_min, all_day, end_date)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14)
         ON CONFLICT(id) DO UPDATE SET
           text = excluded.text, done = excluded.done, deleted = excluded.deleted,
           updated_at = excluded.updated_at, due_date = excluded.due_date,
           tag = excluded.tag, emoji = excluded.emoji,
           time = CASE WHEN ?15 THEN excluded.time ELSE todos.time END,
           repeat_rule = CASE WHEN ?16 THEN excluded.repeat_rule ELSE todos.repeat_rule END,
           duration_min = CASE WHEN ?17 THEN excluded.duration_min ELSE todos.duration_min END,
           all_day = CASE WHEN ?18 THEN excluded.all_day ELSE todos.all_day END,
           end_date = CASE WHEN ?19 THEN excluded.end_date ELSE todos.end_date END
         WHERE excluded.updated_at >= todos.updated_at`
      ).bind(tid, text, b.done ? 1 : 0, b.deleted ? 1 : 0, created, updated,
             due, cleanTag(b.tag), cleanEmoji(b.emoji),
             cleanTime(b.time), endDate ? null : cleanRepeat(b.repeat), allDay ? null : cleanDuration(b.durationMin),
             allDay, endDate,
             has("time") ? 1 : 0, has("repeat") ? 1 : 0, has("durationMin") ? 1 : 0,
             has("allDay") ? 1 : 0, has("endDate") ? 1 : 0).run();
      const row = await db.prepare("SELECT * FROM todos WHERE id = ?").bind(tid).first();
      return json(out(row), 201);
    }

    if (id && request.method === "PATCH") {
      const b = await readBody(request);
      if (!b) return json({ error: "bad_request" }, 400);
      const row = await db.prepare("SELECT * FROM todos WHERE id = ?").bind(id).first();
      if (!row || row.deleted) return json({ error: "not_found" }, 404);
      const text = typeof b.text === "string" ? b.text.trim().slice(0, MAX_TEXT) : row.text;
      if (!text) return json({ error: "empty_text" }, 400);
      const done = typeof b.done === "boolean" ? (b.done ? 1 : 0) : row.done;
      const updated = Math.max(clampTime(b.updatedAt, now), row.updated_at);
      const due = "dueDate" in b ? cleanDate(b.dueDate) : row.due_date;
      const endDate = "endDate" in b ? cleanEnd(due, b.endDate) : cleanEnd(due, row.end_date);
      const allDay = "allDay" in b ? (b.allDay ? 1 : 0) : row.all_day;
      const tag = "tag" in b ? cleanTag(b.tag) : row.tag;
      const emoji = "emoji" in b ? cleanEmoji(b.emoji) : row.emoji;
      const time = "time" in b ? cleanTime(b.time) : row.time;
      const repeatRule = "repeat" in b ? cleanRepeat(b.repeat) : row.repeat_rule;
      const dur = allDay ? null : ("durationMin" in b ? cleanDuration(b.durationMin) : row.duration_min);
      await db.prepare("UPDATE todos SET text = ?, done = ?, updated_at = ?, due_date = ?, tag = ?, emoji = ?, time = ?, repeat_rule = ?, duration_min = ?, all_day = ?, end_date = ? WHERE id = ?")
        .bind(text, done, updated, due, tag, emoji, time, endDate ? null : repeatRule, dur, allDay, endDate, id).run();
      return json(out(await db.prepare("SELECT * FROM todos WHERE id = ?").bind(id).first()));
    }

    if (id && request.method === "DELETE") {
      const res = await db.prepare("UPDATE todos SET deleted = 1, updated_at = ? WHERE id = ? AND deleted = 0")
        .bind(now, id).run();
      if (!res.meta.changes) return json({ error: "not_found" }, 404);
      return json({ ok: true });
    }

    return json({ error: "method_not_allowed" }, 405);
  },
};
