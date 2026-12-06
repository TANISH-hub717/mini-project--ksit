-- V3__add_firebase_uid_to_user.sql
-- Bind verified Firebase UID to app_user to prevent email-only account hijacking
ALTER TABLE app_user ADD COLUMN firebase_uid VARCHAR(128);
CREATE UNIQUE INDEX uk_app_user_firebase_uid ON app_user(firebase_uid);
