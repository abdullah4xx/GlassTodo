-- إدارة التصنيفات، توكنات الـ API، والحقول الجديدة للمهمة.
-- categories: كل تصنيف بلون وأيقونة وترتيب، والـ id بيتحفظ في todos.tag
-- api_tokens: توكنات شخصية متجزّأة (SHA-256) بصلاحيات قراءة/كتابة
-- external_id: مفتاح منع التكرار للمهام الجاية من الـ API

CREATE TABLE IF NOT EXISTS categories (
  id         TEXT PRIMARY KEY,
  name       TEXT NOT NULL,
  color      TEXT NOT NULL DEFAULT '#C4A87F',
  icon       TEXT NOT NULL DEFAULT '',
  position   INTEGER NOT NULL DEFAULT 0,
  deleted    INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_categories_pos ON categories (deleted, position);

INSERT OR IGNORE INTO categories (id, name, color, icon, position, deleted, created_at, updated_at) VALUES
  ('work',      'Work',      '#7C9CF5', '💼', 0, 0, 1765000000000, 1765000000000),
  ('shopping',  'Shopping',  '#E0A458', '🛒', 1, 0, 1765000000000, 1765000000000),
  ('personal',  'Personal',  '#A98BF0', '🙂', 2, 0, 1765000000000, 1765000000000),
  ('groceries', 'Groceries', '#7FC8A9', '🥛', 3, 0, 1765000000000, 1765000000000);

ALTER TABLE todos ADD COLUMN external_id TEXT;
ALTER TABLE todos ADD COLUMN description TEXT NOT NULL DEFAULT '';
ALTER TABLE todos ADD COLUMN priority INTEGER NOT NULL DEFAULT 0;
ALTER TABLE todos ADD COLUMN status TEXT NOT NULL DEFAULT 'open';
ALTER TABLE todos ADD COLUMN tz TEXT;
ALTER TABLE todos ADD COLUMN reminder_min INTEGER;
CREATE UNIQUE INDEX IF NOT EXISTS idx_todos_external ON todos (external_id) WHERE external_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS api_tokens (
  id           TEXT PRIMARY KEY,
  name         TEXT NOT NULL,
  token_hash   TEXT NOT NULL UNIQUE,
  scopes       TEXT NOT NULL DEFAULT 'read,write',
  created_at   INTEGER NOT NULL,
  last_used_at INTEGER,
  revoked_at   INTEGER
);

CREATE TABLE IF NOT EXISTS activity (
  id        INTEGER PRIMARY KEY AUTOINCREMENT,
  ts        INTEGER NOT NULL,
  actor     TEXT NOT NULL DEFAULT 'api',
  action    TEXT NOT NULL,
  entity    TEXT NOT NULL,
  entity_id TEXT,
  detail    TEXT
);
CREATE INDEX IF NOT EXISTS idx_activity_ts ON activity (ts);
