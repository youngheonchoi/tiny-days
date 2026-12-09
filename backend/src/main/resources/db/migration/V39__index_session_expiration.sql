CREATE INDEX ix_mb_member_session_expires_dtm ON mb_member_session(expires_dtm);
COMMENT ON INDEX ix_mb_member_session_expires_dtm IS '만료 로그인 세션 정기 삭제용 만료 시각 인덱스';
