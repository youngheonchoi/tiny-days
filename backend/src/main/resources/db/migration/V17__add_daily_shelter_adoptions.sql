CREATE TABLE gm_shelter_adoption (
    farm_id UUID NOT NULL REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    animal_id UUID NOT NULL REFERENCES gm_animal(animal_id) ON DELETE CASCADE,
    visit_date DATE NOT NULL,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (farm_id, animal_id, visit_date)
);

-- 09:00 Asia/Seoul is 00:00 UTC. Preserve acquisitions in their original cycle.
INSERT INTO gm_shelter_adoption (farm_id, animal_id, visit_date)
SELECT DISTINCT f.farm_id, COALESCE(a.parent_animal_id, a.animal_id),
    CAST(f.reg_dtm AT TIME ZONE 'UTC' AS DATE)
FROM gm_farm_animal f JOIN gm_animal a ON a.animal_id=f.animal_id;

COMMENT ON TABLE gm_shelter_adoption IS '한국 시간 매일 오전 9시 갱신 주기별 기본 동물 입양 기록';
