-- وقت آخر تغيير لصورة البروفايل، علشان /auth/me يقدر يقول للعميل امتى يعيد تحميلها
ALTER TABLE users ADD COLUMN avatar_updated_at INTEGER NOT NULL DEFAULT 0;
