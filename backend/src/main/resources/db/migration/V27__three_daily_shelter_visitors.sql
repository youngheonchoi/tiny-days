-- Preserve the animal already selected for each day, while allowing three distinct visitors.
ALTER TABLE gm_shelter_daily_visitor RENAME TO gm_shelter_daily_visitor_legacy;
CREATE TABLE gm_shelter_daily_visitor (
    visit_date DATE NOT NULL,
    animal_id UUID NOT NULL REFERENCES gm_animal(animal_id) ON DELETE CASCADE,
    PRIMARY KEY (visit_date,animal_id)
);
INSERT INTO gm_shelter_daily_visitor(visit_date,animal_id) SELECT visit_date,animal_id FROM gm_shelter_daily_visitor_legacy;
DROP TABLE gm_shelter_daily_visitor_legacy;
CREATE TABLE gm_shelter_visitor_day (visit_date DATE PRIMARY KEY);
COMMENT ON TABLE gm_shelter_visitor_day IS '오늘 온 동물 선정 완료 날짜. 하루 최대 세 종류, 다음 오전 9시까지 고정';
