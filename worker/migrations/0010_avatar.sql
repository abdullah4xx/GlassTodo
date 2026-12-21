-- صورة البروفايل: تخزين واحد بيستخدمه التطبيق والويب مع بعض.
-- في جدول لوحده مش على users، لأن users بيتقرأ في كل طلب مصادقة وماينفعش يتقل.
CREATE TABLE IF NOT EXISTS avatars (
  user_id    TEXT PRIMARY KEY,
  mime       TEXT NOT NULL,
  data       TEXT NOT NULL,          -- base64
  size       INTEGER NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL DEFAULT 0
);
