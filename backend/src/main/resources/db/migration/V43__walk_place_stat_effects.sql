ALTER TABLE gm_walk_place ADD COLUMN fullness_cost INTEGER NOT NULL DEFAULT 30 CONSTRAINT chk_walk_place_fullness_cost CHECK (fullness_cost BETWEEN 0 AND 100);
ALTER TABLE gm_walk_place ADD COLUMN intimacy_gain INTEGER NOT NULL DEFAULT 5 CONSTRAINT chk_walk_place_intimacy_gain CHECK (intimacy_gain BETWEEN 0 AND 100);
ALTER TABLE gm_farm_animal ADD COLUMN walk_fullness_cost INTEGER CONSTRAINT chk_animal_walk_fullness_cost CHECK (walk_fullness_cost BETWEEN 0 AND 100);
ALTER TABLE gm_farm_animal ADD COLUMN walk_intimacy_gain INTEGER CONSTRAINT chk_animal_walk_intimacy_gain CHECK (walk_intimacy_gain BETWEEN 0 AND 100);
UPDATE gm_farm_animal SET walk_fullness_cost=30,walk_intimacy_gain=5 WHERE walk_end_dtm IS NOT NULL;
COMMENT ON COLUMN gm_walk_place.fullness_cost IS '귀환 시 포만감 감소량, 0~100 퍼센트포인트, 공용 설정으로 탈퇴 시 보존';
COMMENT ON COLUMN gm_walk_place.intimacy_gain IS '귀환 시 친밀도 증가량, 0~100 퍼센트포인트, 공용 설정으로 탈퇴 시 보존';
COMMENT ON COLUMN gm_farm_animal.walk_fullness_cost IS '출발 시 확정한 포만감 감소량, 귀환 시 제거, 탈퇴 시 소유 동물과 삭제 또는 보호소 동물 익명화 시 제거';
COMMENT ON COLUMN gm_farm_animal.walk_intimacy_gain IS '출발 시 확정한 친밀도 증가량, 귀환 시 제거, 탈퇴 시 소유 동물과 삭제 또는 보호소 동물 익명화 시 제거';
