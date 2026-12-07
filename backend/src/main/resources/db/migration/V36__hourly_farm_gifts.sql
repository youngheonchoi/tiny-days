-- Retain pickup counts and the farm ownership/cascade boundary.
ALTER TABLE gm_farm_gift DROP CONSTRAINT chk_gm_farm_gift_expiration;
ALTER TABLE gm_farm_gift DROP CONSTRAINT chk_gm_farm_gift_pending;
ALTER TABLE gm_farm_gift DROP COLUMN active_seconds;
ALTER TABLE gm_farm_gift DROP COLUMN last_visit_dtm;
ALTER TABLE gm_farm_gift DROP COLUMN pending_gift_id;
ALTER TABLE gm_farm_gift DROP COLUMN gift_position;
ALTER TABLE gm_farm_gift DROP COLUMN pending_expires_dtm;
COMMENT ON TABLE gm_farm_gift IS '정각 선물 일일 수령 기록. 개인 데이터로 탈퇴 시 농장과 함께 삭제';
COMMENT ON COLUMN gm_farm_gift.last_collected_id IS '마지막 수령 시간대 ID. 동일 시간대 중복 지급 방지';
