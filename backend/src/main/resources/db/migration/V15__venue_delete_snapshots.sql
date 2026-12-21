-- V15__venue_delete_snapshots.sql
-- Preserve historical booking and change-request venue details in snapshot columns
-- and relax venue FKs (ON DELETE SET NULL) so administrators can permanently delete
-- unused or decommissioned venues while retaining complete audit history.

ALTER TABLE booking ADD COLUMN IF NOT EXISTS venue_name_snapshot VARCHAR(150);
ALTER TABLE booking ADD COLUMN IF NOT EXISTS venue_type_snapshot VARCHAR(50);
ALTER TABLE booking ADD COLUMN IF NOT EXISTS venue_location_snapshot VARCHAR(255);
ALTER TABLE booking ADD COLUMN IF NOT EXISTS venue_capacity_snapshot INT;

UPDATE booking
SET venue_name_snapshot = (SELECT v.name FROM venue v WHERE v.id = booking.venue_id),
    venue_type_snapshot = (SELECT v.type FROM venue v WHERE v.id = booking.venue_id),
    venue_location_snapshot = (
        SELECT CONCAT(
            v.building,
            CASE WHEN v.floor IS NOT NULL AND v.floor <> '' THEN CONCAT(', ', v.floor) ELSE '' END,
            CASE WHEN v.room_number IS NOT NULL AND v.room_number <> '' THEN CONCAT(', Room ', v.room_number) ELSE '' END
        )
        FROM venue v WHERE v.id = booking.venue_id
    ),
    venue_capacity_snapshot = (SELECT v.capacity FROM venue v WHERE v.id = booking.venue_id)
WHERE venue_id IS NOT NULL
  AND (venue_name_snapshot IS NULL OR venue_name_snapshot = '');

ALTER TABLE booking DROP CONSTRAINT IF EXISTS fk_booking_venue;
ALTER TABLE booking ALTER COLUMN venue_id DROP NOT NULL;
ALTER TABLE booking
    ADD CONSTRAINT fk_booking_venue
    FOREIGN KEY (venue_id) REFERENCES venue(id)
    ON DELETE SET NULL;

ALTER TABLE event_change_request ADD COLUMN IF NOT EXISTS current_venue_name_snapshot VARCHAR(150);
ALTER TABLE event_change_request ADD COLUMN IF NOT EXISTS proposed_venue_name_snapshot VARCHAR(150);
ALTER TABLE event_change_request ADD COLUMN IF NOT EXISTS proposed_venue_capacity_snapshot INT;

UPDATE event_change_request
SET current_venue_name_snapshot = (SELECT v.name FROM venue v WHERE v.id = event_change_request.current_venue_id)
WHERE current_venue_id IS NOT NULL
  AND (current_venue_name_snapshot IS NULL OR current_venue_name_snapshot = '');

UPDATE event_change_request
SET proposed_venue_name_snapshot = (SELECT v.name FROM venue v WHERE v.id = event_change_request.proposed_venue_id),
    proposed_venue_capacity_snapshot = (SELECT v.capacity FROM venue v WHERE v.id = event_change_request.proposed_venue_id)
WHERE proposed_venue_id IS NOT NULL
  AND (proposed_venue_name_snapshot IS NULL OR proposed_venue_name_snapshot = '');

ALTER TABLE event_change_request DROP CONSTRAINT IF EXISTS fk_ecr_curr_venue;
ALTER TABLE event_change_request ALTER COLUMN current_venue_id DROP NOT NULL;
ALTER TABLE event_change_request
    ADD CONSTRAINT fk_ecr_curr_venue
    FOREIGN KEY (current_venue_id) REFERENCES venue(id)
    ON DELETE SET NULL;

ALTER TABLE event_change_request DROP CONSTRAINT IF EXISTS fk_ecr_prop_venue;
ALTER TABLE event_change_request
    ADD CONSTRAINT fk_ecr_prop_venue
    FOREIGN KEY (proposed_venue_id) REFERENCES venue(id)
    ON DELETE SET NULL;
