CREATE TABLE IF NOT EXISTS todos (
  id         TEXT PRIMARY KEY,
  text       TEXT NOT NULL,
  done       INTEGER NOT NULL DEFAULT 0,
  deleted    INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_todos_updated ON todos (updated_at);
