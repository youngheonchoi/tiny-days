CREATE TABLE gm_shelter_visit_lock (id INTEGER PRIMARY KEY CHECK (id=1));
INSERT INTO gm_shelter_visit_lock(id) VALUES(1);
CREATE TABLE gm_shelter_daily_visitor (
    visit_date DATE PRIMARY KEY,
    animal_id UUID NOT NULL REFERENCES gm_animal(animal_id) ON DELETE CASCADE
);
