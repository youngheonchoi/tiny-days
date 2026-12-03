-- Shared selections are disposable. Start independent member selections on first access.
-- Adoption history and limits are deliberately preserved.
DROP TABLE gm_shelter_daily_visitor;
DROP TABLE gm_shelter_visitor_day;
DROP TABLE gm_shelter_daily_intake;
DROP TABLE gm_shelter_intake_day;

CREATE TABLE gm_shelter_visitor_day (
    member_id UUID NOT NULL REFERENCES mb_member(member_id) ON DELETE CASCADE,
    visit_date DATE NOT NULL,
    PRIMARY KEY (member_id,visit_date)
);
CREATE TABLE gm_shelter_daily_visitor (
    member_id UUID NOT NULL,
    visit_date DATE NOT NULL,
    animal_id UUID NOT NULL REFERENCES gm_animal(animal_id) ON DELETE CASCADE,
    PRIMARY KEY (member_id,visit_date,animal_id),
    FOREIGN KEY (member_id,visit_date) REFERENCES gm_shelter_visitor_day(member_id,visit_date) ON DELETE CASCADE
);
CREATE TABLE gm_shelter_intake_day (
    member_id UUID NOT NULL REFERENCES mb_member(member_id) ON DELETE CASCADE,
    visit_date DATE NOT NULL,
    PRIMARY KEY (member_id,visit_date)
);
CREATE TABLE gm_shelter_daily_intake (
    member_id UUID NOT NULL,
    visit_date DATE NOT NULL,
    intake_id UUID NOT NULL REFERENCES gm_shelter_intake(intake_id) ON DELETE CASCADE,
    display_order INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (member_id,visit_date,intake_id),
    FOREIGN KEY (member_id,visit_date) REFERENCES gm_shelter_intake_day(member_id,visit_date) ON DELETE CASCADE
);
COMMENT ON TABLE gm_shelter_visitor_day IS '회원별 오늘 온 동물 선정 완료. 빈 목록도 다음 한국 시간 오전 9시까지 유지, 탈퇴 시 삭제';
COMMENT ON TABLE gm_shelter_daily_visitor IS '회원별 오늘 온 동물 최대 3종. 탈퇴 시 삭제';
COMMENT ON TABLE gm_shelter_intake_day IS '회원별 보호소 동물 선정 완료. 탈퇴 시 삭제';
COMMENT ON TABLE gm_shelter_daily_intake IS '회원별 새 가족을 기다리는 동물 최대 3마리. 탈퇴 시 삭제';
