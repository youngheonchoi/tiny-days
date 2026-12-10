CREATE TABLE mb_friend_code (
    member_id UUID CONSTRAINT pk_mb_friend_code PRIMARY KEY CONSTRAINT fk_mb_friend_code_member REFERENCES mb_member(member_id) ON DELETE CASCADE,
    code VARCHAR(16) NOT NULL CONSTRAINT uq_mb_friend_code_code UNIQUE
);
CREATE TABLE mb_friend_pair (
    member_a UUID NOT NULL CONSTRAINT fk_mb_friend_pair_a REFERENCES mb_member(member_id) ON DELETE CASCADE,
    member_b UUID NOT NULL CONSTRAINT fk_mb_friend_pair_b REFERENCES mb_member(member_id) ON DELETE CASCADE,
    requester_id UUID NOT NULL CONSTRAINT fk_mb_friend_pair_requester REFERENCES mb_member(member_id) ON DELETE CASCADE,
    accepted BOOLEAN NOT NULL DEFAULT FALSE,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_mb_friend_pair PRIMARY KEY(member_a,member_b),
    CONSTRAINT chk_mb_friend_pair_distinct CHECK(member_a <> member_b),
    CONSTRAINT chk_mb_friend_pair_requester CHECK(requester_id = member_a OR requester_id = member_b)
);
CREATE INDEX idx_mb_friend_pair_member_b ON mb_friend_pair(member_b);
CREATE TABLE mb_friend_daily (
    actor_id UUID NOT NULL CONSTRAINT fk_mb_friend_daily_actor REFERENCES mb_member(member_id) ON DELETE CASCADE,
    target_id UUID NOT NULL CONSTRAINT fk_mb_friend_daily_target REFERENCES mb_member(member_id) ON DELETE CASCADE,
    action_day DATE NOT NULL,
    kind VARCHAR(8) NOT NULL CONSTRAINT chk_mb_friend_daily_kind CHECK(kind IN ('GREET','PET','GIFT')),
    CONSTRAINT pk_mb_friend_daily PRIMARY KEY(actor_id,target_id,action_day,kind)
);
CREATE TABLE gm_friend_gift (
    friend_gift_id UUID CONSTRAINT pk_gm_friend_gift PRIMARY KEY,
    recipient_id UUID NOT NULL CONSTRAINT fk_gm_friend_gift_recipient REFERENCES mb_member(member_id) ON DELETE CASCADE,
    sender_id UUID CONSTRAINT fk_gm_friend_gift_sender REFERENCES mb_member(member_id) ON DELETE SET NULL,
    item_id UUID NOT NULL CONSTRAINT fk_gm_friend_gift_item REFERENCES gm_toy_item(item_id),
    position DOUBLE PRECISION NOT NULL CONSTRAINT chk_gm_friend_gift_position CHECK(position BETWEEN 0 AND 1),
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    collected_dtm TIMESTAMP WITH TIME ZONE
);
CREATE INDEX idx_gm_friend_gift_recipient_collected ON gm_friend_gift(recipient_id,collected_dtm);
CREATE INDEX idx_gm_friend_gift_sender ON gm_friend_gift(sender_id);
CREATE TABLE mb_friend_news (
    friend_news_id UUID CONSTRAINT pk_mb_friend_news PRIMARY KEY,
    recipient_id UUID NOT NULL CONSTRAINT fk_mb_friend_news_recipient REFERENCES mb_member(member_id) ON DELETE CASCADE,
    actor_id UUID CONSTRAINT fk_mb_friend_news_actor REFERENCES mb_member(member_id) ON DELETE SET NULL,
    kind VARCHAR(8) NOT NULL CONSTRAINT chk_mb_friend_news_kind CHECK(kind IN ('GREET','PET','GIFT')),
    animal_name VARCHAR(80),
    amount INTEGER NOT NULL,
    gift_id UUID CONSTRAINT fk_mb_friend_news_gift REFERENCES gm_friend_gift(friend_gift_id) ON DELETE SET NULL,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    read_dtm TIMESTAMP WITH TIME ZONE
);
CREATE INDEX idx_mb_friend_news_recipient_date ON mb_friend_news(recipient_id,reg_dtm);
CREATE INDEX idx_mb_friend_news_actor ON mb_friend_news(actor_id);
CREATE INDEX idx_mb_friend_news_date ON mb_friend_news(reg_dtm);
COMMENT ON TABLE mb_friend_code IS '개인 친구 코드, 회원탈퇴 시 삭제';
COMMENT ON COLUMN mb_friend_code.member_id IS '코드 소유 회원';
COMMENT ON COLUMN mb_friend_code.code IS '무작위 친구 요청 코드';
COMMENT ON TABLE mb_friend_pair IS '회원 ID 문자열 정렬 순서로 저장한 친구 요청과 관계, 양쪽 탈퇴 시 삭제';
COMMENT ON COLUMN mb_friend_pair.member_a IS '정렬상 앞선 회원';
COMMENT ON COLUMN mb_friend_pair.member_b IS '정렬상 뒤의 회원';
COMMENT ON COLUMN mb_friend_pair.requester_id IS '친구 요청자';
COMMENT ON COLUMN mb_friend_pair.accepted IS '수락 여부';
COMMENT ON COLUMN mb_friend_pair.reg_dtm IS '요청 시각';
COMMENT ON TABLE mb_friend_daily IS '한국 오전 9시 기준 친구별 일일 성공 횟수, 친구 해제 시 유지, 탈퇴 시 삭제';
COMMENT ON COLUMN mb_friend_daily.actor_id IS '행동 회원';
COMMENT ON COLUMN mb_friend_daily.target_id IS '상대 회원';
COMMENT ON COLUMN mb_friend_daily.action_day IS 'UTC 날짜와 일치하는 한국 오전 9시 기준 일자';
COMMENT ON COLUMN mb_friend_daily.kind IS '인사, 쓰다듬기, 선물 전송';
COMMENT ON TABLE gm_friend_gift IS '수신자 소유 장난감 선물과 수령 영수증, 수신자 탈퇴 시 삭제, 발신자 탈퇴 시 익명화';
COMMENT ON COLUMN gm_friend_gift.friend_gift_id IS '전송 중복 방지 요청 ID 겸 선물 ID';
COMMENT ON COLUMN gm_friend_gift.recipient_id IS '선물 소유 수신자';
COMMENT ON COLUMN gm_friend_gift.sender_id IS '발신자, 탈퇴 시 NULL';
COMMENT ON COLUMN gm_friend_gift.item_id IS '보존할 공용 장난감 참조';
COMMENT ON COLUMN gm_friend_gift.position IS '농장 너비 대비 상자 위치';
COMMENT ON COLUMN gm_friend_gift.reg_dtm IS '전송 확정 시각';
COMMENT ON COLUMN gm_friend_gift.collected_dtm IS '수령 시각, NULL이면 만료 없는 미수령 선물';
COMMENT ON TABLE mb_friend_news IS '수신자 개인 소식, 30일 보관, 발신자 탈퇴 시 익명화';
COMMENT ON COLUMN mb_friend_news.friend_news_id IS '소식 ID';
COMMENT ON COLUMN mb_friend_news.recipient_id IS '소식 수신자';
COMMENT ON COLUMN mb_friend_news.actor_id IS '행동 회원, 탈퇴 시 NULL';
COMMENT ON COLUMN mb_friend_news.kind IS '소식 종류';
COMMENT ON COLUMN mb_friend_news.animal_name IS '쓰다듬은 동물 이름, 관련 회원 탈퇴 시 제거';
COMMENT ON COLUMN mb_friend_news.amount IS '실제 수신 포인트 또는 친밀도 증가량';
COMMENT ON COLUMN mb_friend_news.gift_id IS '선물 확인용 참조';
COMMENT ON COLUMN mb_friend_news.reg_dtm IS '개별 활동 시각';
COMMENT ON COLUMN mb_friend_news.read_dtm IS '읽은 시각';
