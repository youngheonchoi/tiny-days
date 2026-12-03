CREATE TABLE gm_farm_gift (
    farm_id UUID CONSTRAINT pk_gm_farm_gift PRIMARY KEY CONSTRAINT fk_gm_farm_gift_farm REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    cycle_date DATE NOT NULL,
    collected_count INTEGER NOT NULL DEFAULT 0 CONSTRAINT chk_gm_farm_gift_count CHECK (collected_count BETWEEN 0 AND 3),
    active_seconds INTEGER NOT NULL DEFAULT 0 CONSTRAINT chk_gm_farm_gift_active CHECK (active_seconds BETWEEN 0 AND 1800),
    last_visit_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    pending_gift_id UUID UNIQUE,
    gift_position DOUBLE PRECISION,
    last_collected_id UUID,
    CONSTRAINT chk_gm_farm_gift_pending CHECK ((pending_gift_id IS NULL AND gift_position IS NULL) OR (pending_gift_id IS NOT NULL AND gift_position IS NOT NULL AND gift_position BETWEEN 0.15 AND 0.85))
);
COMMENT ON TABLE gm_farm_gift IS '농장 선물 대기·일일 획득·접속 누적 상태. 개인 데이터로 탈퇴 시 농장과 함께 삭제';
COMMENT ON COLUMN gm_farm_gift.farm_id IS '소유 농장 ID';
COMMENT ON COLUMN gm_farm_gift.cycle_date IS '한국 오전 9시 기준 일일 보상 주기';
COMMENT ON COLUMN gm_farm_gift.collected_count IS '당일 획득 수, 최대 3개';
COMMENT ON COLUMN gm_farm_gift.active_seconds IS '다음 선물까지 누적 접속 초, 최대 1800';
COMMENT ON COLUMN gm_farm_gift.last_visit_dtm IS '서버가 확인한 마지막 농장 방문 시각';
COMMENT ON COLUMN gm_farm_gift.pending_gift_id IS '클릭 대기 중인 선물 ID';
COMMENT ON COLUMN gm_farm_gift.gift_position IS '농장 바닥의 상대 위치';
COMMENT ON COLUMN gm_farm_gift.last_collected_id IS '마지막 수령 ID, 재시도 중복 지급 방지';
