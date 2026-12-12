-- المهمة واخدة يومها كله، أو ممتدة من يوم ليوم.
-- all_day:  1 لو المهمة مش مربوطة بعدد دقايق (اليوم كله)، 0 غير كده
-- end_date: آخر يوم في المهمة (yyyy-MM-dd)، أو NULL لو المهمة في يوم واحد
ALTER TABLE todos ADD COLUMN all_day INTEGER NOT NULL DEFAULT 0;
ALTER TABLE todos ADD COLUMN end_date TEXT;
