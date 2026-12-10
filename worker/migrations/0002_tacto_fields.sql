-- Tacto: due date (yyyy-MM-dd, local day), category tag, emoji tile
ALTER TABLE todos ADD COLUMN due_date TEXT;
ALTER TABLE todos ADD COLUMN tag TEXT NOT NULL DEFAULT '';
ALTER TABLE todos ADD COLUMN emoji TEXT NOT NULL DEFAULT '';
