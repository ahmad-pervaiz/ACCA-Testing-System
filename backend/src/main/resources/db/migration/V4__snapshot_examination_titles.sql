ALTER TABLE examination_versions ADD COLUMN title VARCHAR(200);
UPDATE examination_versions v SET title=e.title FROM examinations e WHERE e.id=v.examination_id;
ALTER TABLE examination_versions ALTER COLUMN title SET NOT NULL;
