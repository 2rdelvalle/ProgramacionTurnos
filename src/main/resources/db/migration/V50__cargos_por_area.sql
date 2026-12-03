CREATE TABLE cargo_area (
    cargo_id bigint NOT NULL REFERENCES cargo(id),
    area_id bigint NOT NULL REFERENCES area(id),
    PRIMARY KEY (cargo_id, area_id)
);

INSERT INTO cargo_area (cargo_id, area_id)
SELECT DISTINCT cargo_id, area_id FROM colaborador
WHERE cargo_id IS NOT NULL AND area_id IS NOT NULL;
