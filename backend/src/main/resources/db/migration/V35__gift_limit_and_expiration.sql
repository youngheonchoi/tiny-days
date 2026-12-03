ALTER TABLE gm_farm_gift DROP CONSTRAINT chk_gm_farm_gift_count;
ALTER TABLE gm_farm_gift ADD CONSTRAINT chk_gm_farm_gift_count CHECK (collected_count BETWEEN 0 AND 5);
ALTER TABLE gm_farm_gift ADD COLUMN pending_expires_dtm TIMESTAMP WITH TIME ZONE;
UPDATE gm_farm_gift SET pending_expires_dtm=CURRENT_TIMESTAMP + INTERVAL '5' MINUTE WHERE pending_gift_id IS NOT NULL;
ALTER TABLE gm_farm_gift ADD CONSTRAINT chk_gm_farm_gift_expiration CHECK (
    (pending_gift_id IS NULL AND pending_expires_dtm IS NULL) OR
    (pending_gift_id IS NOT NULL AND pending_expires_dtm IS NOT NULL)
);
COMMENT ON COLUMN gm_farm_gift.collected_count IS '한국 오전 9시 기준 당일 실제 획득 수, 최대 5개. 만료는 미포함';
COMMENT ON COLUMN gm_farm_gift.pending_expires_dtm IS '대기 선물 만료 시각, 등장 후 5분. 농장 삭제 시 함께 삭제';
