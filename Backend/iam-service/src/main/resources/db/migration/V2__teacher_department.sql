-- A teacher picks a department once (id comes from academic-core, so no FK across databases).
-- NULL = not chosen yet. After it is set, only an admin can change it.
ALTER TABLE teachers
    ADD COLUMN department_id BIGINT NULL,
    ADD COLUMN department_name VARCHAR(100) NULL;
