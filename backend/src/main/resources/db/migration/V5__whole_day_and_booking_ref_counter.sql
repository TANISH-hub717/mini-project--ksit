-- V5__whole_day_and_booking_ref_counter.sql
-- Phase 1C: Whole-Day booking flag and concurrency-safe global booking reference counter

ALTER TABLE booking
    ADD COLUMN whole_day BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE booking_reference_counter (
    id INT PRIMARY KEY,
    next_seq INT NOT NULL
);

INSERT INTO booking_reference_counter (id, next_seq) VALUES (1, 1);
