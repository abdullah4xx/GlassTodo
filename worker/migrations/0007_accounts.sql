-- حسابات: كل واحد ليه يوزر وباسورد، وبياناته معزولة عنه.
--
-- users:      الحسابات. الباسورد متخزن PBKDF2-SHA256 بملح عشوائي لكل حساب + pepper سري في الـWorker.
-- sessions:   جلسات صفحة الويب (الكوكي متخزن متجزّأ SHA-256، مش القيمة نفسها).
-- auth_throttle: حد لمحاولات الدخول الغلط.
--
-- كل جدول بقى فيه user_id، وكل استعلام بيتفلتر بيه. الجداول اللي معرّفها متكرر
-- (todos و categories) اتعادت بفهرس مركّب (user_id, id) علشان مفيش تصادم بين الحسابات.
--
-- صاحب النسخة القديمة: حساب واحد اسمه abdullah، وكل البيانات القديمة اتنقلت عليه.

CREATE TABLE IF NOT EXISTS users (
  id             TEXT PRIMARY KEY,
  username       TEXT NOT NULL,
  username_lower TEXT NOT NULL UNIQUE,
  display_name   TEXT NOT NULL DEFAULT '',
  pass_hash      TEXT NOT NULL DEFAULT '',
  pass_salt      TEXT NOT NULL DEFAULT '',
  pass_algo      TEXT NOT NULL DEFAULT '',
  created_at     INTEGER NOT NULL DEFAULT 0,
  updated_at     INTEGER NOT NULL DEFAULT 0,
  disabled       INTEGER NOT NULL DEFAULT 0,
  -- 1 = كلمة سر المزامنة القديمة لسه بتفتح الحساب ده (بتتقفل أول ما الباسورد يتغير)
  legacy_ok      INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS sessions (
  id           TEXT PRIMARY KEY,
  user_id      TEXT NOT NULL,
  created_at   INTEGER NOT NULL,
  expires_at   INTEGER NOT NULL,
  last_seen_at INTEGER,
  ua           TEXT
);
CREATE INDEX IF NOT EXISTS idx_sessions_user ON sessions (user_id);
CREATE INDEX IF NOT EXISTS idx_sessions_exp ON sessions (expires_at);

CREATE TABLE IF NOT EXISTS auth_throttle (
  key           TEXT PRIMARY KEY,
  fails         INTEGER NOT NULL DEFAULT 0,
  window_start  INTEGER NOT NULL,
  blocked_until INTEGER
);

-- ---------- المهام ----------
CREATE TABLE IF NOT EXISTS todos_new (
  id           TEXT NOT NULL,
  user_id      TEXT NOT NULL,
  text         TEXT NOT NULL,
  done         INTEGER NOT NULL DEFAULT 0,
  deleted      INTEGER NOT NULL DEFAULT 0,
  created_at   INTEGER NOT NULL,
  updated_at   INTEGER NOT NULL,
  due_date     TEXT,
  tag          TEXT NOT NULL DEFAULT '',
  emoji        TEXT NOT NULL DEFAULT '',
  time         TEXT,
  repeat_rule  TEXT,
  duration_min INTEGER,
  all_day      INTEGER NOT NULL DEFAULT 0,
  end_date     TEXT,
  external_id  TEXT,
  description  TEXT NOT NULL DEFAULT '',
  priority     INTEGER NOT NULL DEFAULT 0,
  status       TEXT NOT NULL DEFAULT 'open',
  tz           TEXT,
  reminder_min INTEGER,
  repeat_until TEXT,
  link         TEXT,
  PRIMARY KEY (user_id, id)
);

INSERT INTO todos_new (id, user_id, text, done, deleted, created_at, updated_at, due_date, tag, emoji,
                       time, repeat_rule, duration_min, all_day, end_date, external_id, description,
                       priority, status, tz, reminder_min, repeat_until, link)
SELECT id, 'u_owner', text, done, deleted, created_at, updated_at, due_date, tag, emoji,
       time, repeat_rule, duration_min, all_day, end_date, external_id, description,
       priority, status, tz, reminder_min, repeat_until, link
FROM todos;

DROP TABLE todos;
ALTER TABLE todos_new RENAME TO todos;
CREATE INDEX IF NOT EXISTS idx_todos_updated ON todos (user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_todos_user ON todos (user_id, deleted, created_at);
CREATE UNIQUE INDEX IF NOT EXISTS idx_todos_external ON todos (user_id, external_id) WHERE external_id IS NOT NULL;

-- ---------- التصنيفات ----------
CREATE TABLE IF NOT EXISTS categories_new (
  id         TEXT NOT NULL,
  user_id    TEXT NOT NULL,
  name       TEXT NOT NULL,
  color      TEXT NOT NULL DEFAULT '#C4A87F',
  icon       TEXT NOT NULL DEFAULT '',
  position   INTEGER NOT NULL DEFAULT 0,
  deleted    INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (user_id, id)
);

INSERT INTO categories_new (id, user_id, name, color, icon, position, deleted, created_at, updated_at)
SELECT id, 'u_owner', name, color, icon, position, deleted, created_at, updated_at FROM categories;

DROP TABLE categories;
ALTER TABLE categories_new RENAME TO categories;
CREATE INDEX IF NOT EXISTS idx_categories_pos ON categories (user_id, deleted, position);

-- ---------- باقي الجداول: عمود user_id ----------
ALTER TABLE subtasks ADD COLUMN user_id TEXT;
UPDATE subtasks SET user_id = 'u_owner' WHERE user_id IS NULL;
CREATE INDEX IF NOT EXISTS idx_subtasks_user ON subtasks (user_id, todo_id, position);

ALTER TABLE attachments ADD COLUMN user_id TEXT;
UPDATE attachments SET user_id = 'u_owner' WHERE user_id IS NULL;
CREATE INDEX IF NOT EXISTS idx_attachments_user ON attachments (user_id, todo_id);

ALTER TABLE activity ADD COLUMN user_id TEXT;
UPDATE activity SET user_id = 'u_owner' WHERE user_id IS NULL;
CREATE INDEX IF NOT EXISTS idx_activity_user ON activity (user_id, ts);

ALTER TABLE api_tokens ADD COLUMN user_id TEXT;
ALTER TABLE api_tokens ADD COLUMN expires_at INTEGER;
UPDATE api_tokens SET user_id = 'u_owner' WHERE user_id IS NULL;
CREATE INDEX IF NOT EXISTS idx_tokens_user ON api_tokens (user_id);

ALTER TABLE webhooks ADD COLUMN user_id TEXT;
UPDATE webhooks SET user_id = 'u_owner' WHERE user_id IS NULL;
CREATE INDEX IF NOT EXISTS idx_webhooks_user ON webhooks (user_id);

-- ---------- حساب صاحب النسخة القديمة ----------
-- الباسورد بيتملى تلقائيًا من كلمة سر المزامنة القديمة أول مرة حد يدخل.
INSERT OR IGNORE INTO users (id, username, username_lower, display_name, pass_hash, pass_salt, pass_algo, created_at, updated_at, disabled)
VALUES ('u_owner', 'abdullah', 'abdullah', 'Abdullah', '', '', '', 0, 0, 0);
