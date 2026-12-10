-- وقت المهمة، شكل التكرار، والمدة: الحقول اللي التطبيق بقى بيزامنها مع المهمة.
-- time:        HH:mm أو NULL
-- repeat_rule: NULL (يوم واحد) | 'all' (كل يوم) | 'count:N' (عدد أيام) | 'dow:1,3,5' (أيام محددة)
-- duration_min: مدة المهمة بالدقايق أو NULL
ALTER TABLE todos ADD COLUMN time TEXT;
ALTER TABLE todos ADD COLUMN repeat_rule TEXT;
ALTER TABLE todos ADD COLUMN duration_min INTEGER;
