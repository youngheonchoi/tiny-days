CREATE TABLE gm_shelter_intake_day (
    visit_date DATE PRIMARY KEY
);
CREATE TABLE gm_shelter_daily_intake (
    visit_date DATE NOT NULL REFERENCES gm_shelter_intake_day(visit_date) ON DELETE CASCADE,
    intake_id UUID NOT NULL REFERENCES gm_shelter_intake(intake_id) ON DELETE CASCADE,
    PRIMARY KEY (visit_date, intake_id)
);
