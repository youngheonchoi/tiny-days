ALTER TABLE gm_walk_place ADD COLUMN thumbnail_key VARCHAR(255);
COMMENT ON COLUMN gm_walk_place.thumbnail_key IS '공용 산책 장소 썸네일 PNG 저장 경로, 회원탈퇴 시 보존';
