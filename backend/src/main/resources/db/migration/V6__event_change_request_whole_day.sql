ALTER TABLE event_change_request ADD COLUMN current_whole_day BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE event_change_request ADD COLUMN proposed_whole_day BOOLEAN NOT NULL DEFAULT FALSE;
