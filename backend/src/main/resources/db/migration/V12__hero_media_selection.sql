ALTER TABLE venue
    ADD COLUMN hero_media_id BIGINT;

ALTER TABLE venue
    ADD COLUMN hero_display_mode VARCHAR(20);

ALTER TABLE venue
    ADD CONSTRAINT fk_venue_hero_media
    FOREIGN KEY (hero_media_id) REFERENCES venue_media(id) ON DELETE SET NULL;
