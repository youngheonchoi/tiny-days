ALTER TABLE gm_farm ADD COLUMN name_key VARCHAR(20);

-- Reserve each existing name once. Historical duplicates retain their names.
UPDATE gm_farm f SET name_key=f.name
WHERE NOT EXISTS (
    SELECT 1 FROM gm_farm other
    WHERE other.name=f.name AND CAST(other.farm_id AS VARCHAR)<CAST(f.farm_id AS VARCHAR)
);

ALTER TABLE gm_farm ADD CONSTRAINT uq_gm_farm_name_key UNIQUE (name_key);
COMMENT ON COLUMN gm_farm.name_key IS '농장명 중복 방지 키 (기존 중복 이름은 대표 행에서 예약)';
