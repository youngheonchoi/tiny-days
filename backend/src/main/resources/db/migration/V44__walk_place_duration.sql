ALTER TABLE gm_walk_place ADD COLUMN duration_minutes INTEGER NOT NULL DEFAULT 60 CONSTRAINT chk_walk_place_duration_minutes CHECK (duration_minutes BETWEEN 1 AND 1440);
COMMENT ON COLUMN gm_walk_place.duration_minutes IS '산책 소요 시간, 1~1440분, 공용 설정으로 탈퇴 시 보존';
COMMENT ON COLUMN gm_animal_walk.return_dtm IS '출발 시 장소별 소요 시간으로 확정한 귀환 시각';
