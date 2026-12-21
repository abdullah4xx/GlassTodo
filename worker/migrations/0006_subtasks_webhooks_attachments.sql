-- المهام الفرعية، الويبهوكس، المرفقات الصغيرة، وامتدادات التكرار والرابط.
-- subtasks:      خطوات جوه المهمة، كل واحدة بتتعلم لوحدها
-- webhooks:      عناوين بتتبلّغ لما مهمة تتغير
-- attachments:   ملفات صغيرة (حد أقصى 512KB) متخزنة base64 في D1
-- repeat_until:  آخر يوم للتكرار
-- link:          رابط في المهمة (فيديو مراجعة مثلًا)

ALTER TABLE todos ADD COLUMN repeat_until TEXT;
ALTER TABLE todos ADD COLUMN link TEXT;

CREATE TABLE IF NOT EXISTS subtasks (
  id         TEXT PRIMARY KEY,
  todo_id    TEXT NOT NULL,
  text       TEXT NOT NULL,
  done       INTEGER NOT NULL DEFAULT 0,
  position   INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_subtasks_todo ON subtasks (todo_id, position);

CREATE TABLE IF NOT EXISTS webhooks (
  id            TEXT PRIMARY KEY,
  url           TEXT NOT NULL,
  secret        TEXT,
  events        TEXT NOT NULL DEFAULT '*',
  active        INTEGER NOT NULL DEFAULT 1,
  created_at    INTEGER NOT NULL,
  last_status   INTEGER,
  last_fired_at INTEGER
);

CREATE TABLE IF NOT EXISTS attachments (
  id         TEXT PRIMARY KEY,
  todo_id    TEXT NOT NULL,
  filename   TEXT NOT NULL,
  mime       TEXT NOT NULL DEFAULT 'application/octet-stream',
  size       INTEGER NOT NULL DEFAULT 0,
  data       TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_attachments_todo ON attachments (todo_id);
