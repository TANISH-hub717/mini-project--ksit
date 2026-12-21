-- V14__clean_initial_catalogs_and_booking_dept_snapshot.sql
-- Safely detach legacy initial department/designation seed records so both catalogues
-- start completely empty (0 records) for administrator setup, while preserving all
-- faculty/admin accounts, venues, bookings, user profile text, and booking department names.

ALTER TABLE booking ADD COLUMN IF NOT EXISTS department_name_snapshot VARCHAR(150);
ALTER TABLE booking ADD COLUMN IF NOT EXISTS department_type_snapshot VARCHAR(50);

UPDATE booking
SET department_name_snapshot = (
        SELECT d.name
        FROM department_cell d
        WHERE d.id = booking.department_cell_id
    ),
    department_type_snapshot = (
        SELECT d.type
        FROM department_cell d
        WHERE d.id = booking.department_cell_id
    )
WHERE department_cell_id IS NOT NULL
  AND (department_name_snapshot IS NULL OR department_name_snapshot = '');

ALTER TABLE booking DROP CONSTRAINT IF EXISTS fk_booking_dept;
ALTER TABLE booking ALTER COLUMN department_cell_id DROP NOT NULL;
ALTER TABLE booking
    ADD CONSTRAINT fk_booking_dept
    FOREIGN KEY (department_cell_id) REFERENCES department_cell(id)
    ON DELETE SET NULL;

UPDATE booking SET department_cell_id = NULL WHERE department_cell_id IS NOT NULL;

DELETE FROM department_cell;
DELETE FROM designation;
