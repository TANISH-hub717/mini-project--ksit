-- V16__department_and_designation_order.sql
-- Add administrator-managed display_order to department_cell and designation so the admin
-- controls the exact ordering used across all registration, profile, booking, and filter forms.

ALTER TABLE department_cell ADD COLUMN IF NOT EXISTS display_order INT NOT NULL DEFAULT 0;
ALTER TABLE designation ADD COLUMN IF NOT EXISTS display_order INT NOT NULL DEFAULT 0;

UPDATE department_cell
SET display_order = (
    SELECT COUNT(*)
    FROM department_cell d2
    WHERE LOWER(d2.name) < LOWER(department_cell.name)
       OR (LOWER(d2.name) = LOWER(department_cell.name) AND d2.id < department_cell.id)
);

UPDATE designation
SET display_order = (
    SELECT COUNT(*)
    FROM designation g2
    WHERE LOWER(g2.title) < LOWER(designation.title)
       OR (LOWER(g2.title) = LOWER(designation.title) AND g2.id < designation.id)
);
