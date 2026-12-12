ALTER TABLE gm_walk_place ADD COLUMN experience_reward INTEGER NOT NULL DEFAULT 100 CONSTRAINT chk_walk_place_experience CHECK (experience_reward BETWEEN 0 AND 1000000);
ALTER TABLE gm_animal_walk ADD COLUMN experience_reward INTEGER NOT NULL DEFAULT 0 CONSTRAINT chk_animal_walk_experience CHECK (experience_reward BETWEEN 0 AND 1000000);
COMMENT ON COLUMN gm_walk_place.experience_reward IS '산책 완료 경험치, 공용 설정으로 탈퇴 시 보존';
COMMENT ON COLUMN gm_animal_walk.experience_reward IS '출발 시 확정한 완료 경험치, 중간 귀환 시 0, 기존 산책은 소급 지급하지 않음, 탈퇴 시 개인 산책 이력과 삭제';
