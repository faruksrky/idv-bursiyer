ALTER TABLE monthly_programs
    ADD COLUMN topic VARCHAR(255),
    ADD COLUMN educator VARCHAR(255);

ALTER TABLE scholars
    ADD COLUMN photo_path VARCHAR(500),
    ADD COLUMN photo_content_type VARCHAR(100);
