ALTER TABLE gm_farm_animal ALTER COLUMN farm_id DROP NOT NULL;
ALTER TABLE gm_farm_animal ADD CONSTRAINT chk_gm_farm_animal_owner CHECK (farm_id IS NOT NULL OR sheltered=TRUE);
COMMENT ON COLUMN gm_farm_animal.farm_id IS '보유 농장. 탈퇴한 회원이 보호소에 맡긴 동물은 NULL이며 개인 정보는 제거됨';
