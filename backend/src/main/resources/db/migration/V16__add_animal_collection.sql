CREATE TABLE gm_animal_collection (
    farm_id UUID NOT NULL REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    animal_id UUID NOT NULL REFERENCES gm_animal(animal_id) ON DELETE CASCADE,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (farm_id, animal_id)
);

INSERT INTO gm_animal_collection (farm_id, animal_id)
SELECT farm_id, animal_id FROM gm_farm_animal
UNION
SELECT a.farm_id, e.from_animal_id FROM gm_animal_evolution e
JOIN gm_farm_animal a ON a.farm_animal_id=e.farm_animal_id
UNION
SELECT a.farm_id, e.to_animal_id FROM gm_animal_evolution e
JOIN gm_farm_animal a ON a.farm_animal_id=e.farm_animal_id;

COMMENT ON TABLE gm_animal_collection IS '농장별 한 번 이상 보유한 동물 도감';
