-- البصمة (WebAuthn): كل حساب يقدر يسجّل passkey على جهازه ويدخل بالبصمة بدل كلمة السر.
--
-- passkeys:            المفتاح العام بس. المفتاح الخاص عمره ما بيسيب الجهاز.
-- webauthn_challenges: تحدي لمرة واحدة لكل محاولة، بيتمسح أول ما يتستخدم أو بعد ٥ دقايق.
-- كلمة السر فضلت زي ما هي: البصمة زيادة، مش بديل.

CREATE TABLE IF NOT EXISTS passkeys (
  id           TEXT PRIMARY KEY,
  user_id      TEXT NOT NULL,
  public_key   TEXT NOT NULL,
  alg          INTEGER NOT NULL DEFAULT -7,
  label        TEXT NOT NULL DEFAULT '',
  created_at   INTEGER NOT NULL DEFAULT 0,
  last_used_at INTEGER
);
CREATE INDEX IF NOT EXISTS idx_passkeys_user ON passkeys (user_id);

CREATE TABLE IF NOT EXISTS webauthn_challenges (
  id         TEXT PRIMARY KEY,
  user_id    TEXT NOT NULL DEFAULT '',
  kind       TEXT NOT NULL,
  challenge  TEXT NOT NULL,
  created_at INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_webauthn_challenges_created ON webauthn_challenges (created_at);
