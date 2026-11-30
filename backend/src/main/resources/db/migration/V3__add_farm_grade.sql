ALTER TABLE gm_farm ADD COLUMN grade VARCHAR(16) DEFAULT 'SEED' NOT NULL;

ALTER TABLE gm_farm ADD CONSTRAINT chk_gm_farm_grade CHECK (
    grade IN ('SEED', 'SPROUT', 'LEAF', 'FLOWER', 'TREE', 'FOREST',
              'FIELD', 'RAINBOW', 'STARLIGHT', 'MOONLIGHT', 'SUNLIGHT', 'PARADISE')
);

COMMENT ON COLUMN gm_farm.grade IS '농장 등급 (씨앗, 새싹, 풀잎, 꽃, 나무, 숲, 들판, 무지개, 별빛, 달빛, 햇빛, 낙원)';
