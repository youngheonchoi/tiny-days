ALTER TABLE gm_farm ADD COLUMN points BIGINT DEFAULT 0 NOT NULL;
ALTER TABLE gm_farm ADD COLUMN total_earned_points BIGINT DEFAULT 0 NOT NULL;
ALTER TABLE gm_farm ADD COLUMN version BIGINT DEFAULT 0 NOT NULL;

ALTER TABLE gm_farm ADD CONSTRAINT chk_gm_farm_points CHECK (
    points >= 0 AND total_earned_points >= points
);

COMMENT ON COLUMN gm_farm.points IS '현재 사용 가능한 포인트 잔액';
COMMENT ON COLUMN gm_farm.total_earned_points IS '누적 획득 포인트 (등급 기준, 사용 시 차감하지 않음)';
COMMENT ON COLUMN gm_farm.version IS '동시 포인트 변경 시 갱신 충돌 검사용 버전';
