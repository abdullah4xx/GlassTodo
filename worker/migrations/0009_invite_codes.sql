-- كود الدعوة زي Futurity بالظبط: كود لكل واحد، بيتخزن مبصوم (hash) ومش بيظهر
-- تاني بعد ما يتعمل، وبنحتفظ باللمحة اللي بتتقرا منه (TD-XXXX-****).
CREATE TABLE IF NOT EXISTS invite_codes (
  id          TEXT PRIMARY KEY,
  code_hash   TEXT NOT NULL UNIQUE,
  code_hint   TEXT NOT NULL,
  note        TEXT NOT NULL DEFAULT '',
  created_at  INTEGER NOT NULL,
  expires_at  INTEGER,
  max_uses    INTEGER NOT NULL DEFAULT 1,
  uses        INTEGER NOT NULL DEFAULT 0,
  used_by     TEXT,
  used_at     INTEGER,
  revoked_at  INTEGER
);
CREATE INDEX IF NOT EXISTS idx_invite_codes_created ON invite_codes (created_at DESC);
