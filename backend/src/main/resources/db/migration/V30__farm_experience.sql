ALTER TABLE gm_farm ADD COLUMN experience_points BIGINT NOT NULL DEFAULT 0
    CONSTRAINT chk_gm_farm_experience CHECK (experience_points >= 0);

-- Experience starts fresh; do not convert currency earnings into experience.
UPDATE gm_farm SET grade = 'SEED', version = version + 1;

COMMENT ON COLUMN gm_farm.experience_points IS '개인 농장 돌봄 누적 경험치. 등급 기준이며 포인트와 독립. 농장 탈퇴 삭제 시 함께 삭제';
