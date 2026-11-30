CREATE TABLE gm_farm_animal (
    farm_animal_id UUID PRIMARY KEY,
    farm_id UUID NOT NULL REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    animal_id UUID NOT NULL REFERENCES gm_animal(animal_id),
    growth_stage INTEGER NOT NULL DEFAULT 1 CHECK (growth_stage BETWEEN 1 AND 3),
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_gm_farm_animal_type UNIQUE (farm_id, animal_id)
);
CREATE INDEX ix_gm_farm_animal_animal ON gm_farm_animal(animal_id);
COMMENT ON TABLE gm_farm_animal IS 'Animals adopted from the shelter and owned by a farm';
