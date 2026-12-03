ALTER TABLE gm_farm_animal ADD COLUMN daily_state_check_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;
COMMENT ON COLUMN gm_farm_animal.daily_state_check_dtm IS '오전 9시 건강·친밀도 판정 반영 시각. 기존 동물은 전환 전 일일 페널티를 소급하지 않음. 탈퇴 시 삭제 또는 보호소 익명화 시 초기화';
