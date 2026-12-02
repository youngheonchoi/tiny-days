CREATE TABLE gm_board_post (
    post_id UUID PRIMARY KEY,
    category VARCHAR(16) NOT NULL CHECK (category IN ('NOTICE','EVENT','UPDATE','GENERAL')),
    title VARCHAR(120) NOT NULL,
    content TEXT NOT NULL,
    published BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX ix_gm_board_post_public ON gm_board_post(published,reg_dtm,post_id);
COMMENT ON TABLE gm_board_post IS '관리자 공용 게시물. 회원 소유 데이터가 아니므로 회원탈퇴와 무관하게 유지';
