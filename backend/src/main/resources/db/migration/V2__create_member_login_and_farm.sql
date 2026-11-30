CREATE TABLE mb_member_social (
    member_social_id UUID NOT NULL,
    member_id UUID NOT NULL,
    provider VARCHAR(16) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_mb_member_social PRIMARY KEY (member_social_id),
    CONSTRAINT fk_mb_member_social_member_id FOREIGN KEY (member_id) REFERENCES mb_member(member_id),
    CONSTRAINT uq_mb_member_social_provider_subject UNIQUE (provider, subject),
    CONSTRAINT uq_mb_member_social_member_id_provider UNIQUE (member_id, provider),
    CONSTRAINT chk_mb_member_social_provider CHECK (provider = 'GOOGLE')
);
COMMENT ON TABLE mb_member_social IS '회원 Google 소셜 계정 연동';
COMMENT ON COLUMN mb_member_social.member_social_id IS '회원 소셜 연동 ID';
COMMENT ON COLUMN mb_member_social.member_id IS '회원 ID (mb_member.member_id 참조)';
COMMENT ON COLUMN mb_member_social.provider IS '소셜 제공자 (GOOGLE)';
COMMENT ON COLUMN mb_member_social.subject IS 'Google에서 검증된 고유 sub 값';
COMMENT ON COLUMN mb_member_social.reg_dtm IS '연동 등록 일시';

CREATE TABLE mb_member_session (
    member_session_id UUID NOT NULL,
    member_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_mb_member_session PRIMARY KEY (member_session_id),
    CONSTRAINT fk_mb_member_session_member_id FOREIGN KEY (member_id) REFERENCES mb_member(member_id),
    CONSTRAINT uq_mb_member_session_token_hash UNIQUE (token_hash)
);
COMMENT ON TABLE mb_member_session IS '게임 클라이언트 로그인 세션';
COMMENT ON COLUMN mb_member_session.member_session_id IS '회원 세션 ID';
COMMENT ON COLUMN mb_member_session.member_id IS '회원 ID (mb_member.member_id 참조)';
COMMENT ON COLUMN mb_member_session.token_hash IS '세션 토큰 SHA-256 해시 (원문 저장 안 함)';
COMMENT ON COLUMN mb_member_session.reg_dtm IS '세션 발급 일시';
COMMENT ON COLUMN mb_member_session.expires_dtm IS '세션 만료 일시 (발급 후 30일)';

CREATE TABLE gm_farm (
    farm_id UUID NOT NULL,
    member_id UUID NOT NULL,
    name VARCHAR(20) NOT NULL,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_gm_farm PRIMARY KEY (farm_id),
    CONSTRAINT fk_gm_farm_member_id FOREIGN KEY (member_id) REFERENCES mb_member(member_id),
    CONSTRAINT uq_gm_farm_member_id UNIQUE (member_id),
    CONSTRAINT chk_gm_farm_name CHECK (CHAR_LENGTH(TRIM(name)) BETWEEN 1 AND 20)
);
COMMENT ON TABLE gm_farm IS '회원의 농장 기본 정보';
COMMENT ON COLUMN gm_farm.farm_id IS '농장 ID';
COMMENT ON COLUMN gm_farm.member_id IS '소유 회원 ID (회원당 농장 하나)';
COMMENT ON COLUMN gm_farm.name IS '농장 이름 (앞뒤 공백 제거, 1~20자)';
COMMENT ON COLUMN gm_farm.reg_dtm IS '농장 등록 일시';

