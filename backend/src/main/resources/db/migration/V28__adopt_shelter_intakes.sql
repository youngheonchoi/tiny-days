ALTER TABLE gm_shelter_intake ADD COLUMN adopted_dtm TIMESTAMP WITH TIME ZONE;
ALTER TABLE gm_shelter_intake ADD COLUMN adopted_animal_id UUID REFERENCES gm_farm_animal(farm_animal_id) ON DELETE SET NULL;
CREATE TABLE gm_shelter_intake_adoption (
    farm_id UUID NOT NULL REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    visit_date DATE NOT NULL,
    intake_id UUID REFERENCES gm_shelter_intake(intake_id) ON DELETE SET NULL,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (farm_id,visit_date)
);
COMMENT ON TABLE gm_shelter_intake_adoption IS '새 가족을 기다리는 동물 입양 기록. 농장당 오전 9시 갱신 주기별 한 마리';
ALTER TABLE gm_shelter_daily_intake ADD COLUMN display_order INTEGER NOT NULL DEFAULT 0;
