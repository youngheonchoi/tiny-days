CREATE TABLE gm_coupon (
    coupon_id UUID CONSTRAINT pk_gm_coupon PRIMARY KEY,
    code VARCHAR(40) NOT NULL CONSTRAINT uq_gm_coupon_code UNIQUE,
    name VARCHAR(80) NOT NULL,
    points BIGINT NOT NULL DEFAULT 0 CONSTRAINT chk_gm_coupon_points CHECK (points BETWEEN 0 AND 1000000000),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    starts_dtm TIMESTAMP WITH TIME ZONE,
    expires_dtm TIMESTAMP WITH TIME ZONE,
    max_uses BIGINT CONSTRAINT chk_gm_coupon_max_uses CHECK (max_uses > 0),
    used_count BIGINT NOT NULL DEFAULT 0 CONSTRAINT chk_gm_coupon_used_count CHECK (used_count >= 0),
    version BIGINT NOT NULL DEFAULT 0,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_gm_coupon_period CHECK (starts_dtm IS NULL OR expires_dtm IS NULL OR expires_dtm > starts_dtm)
);
CREATE TABLE gm_coupon_reward (
    coupon_id UUID NOT NULL CONSTRAINT fk_gm_coupon_reward_coupon REFERENCES gm_coupon(coupon_id),
    item_id UUID NOT NULL,
    asset_type VARCHAR(16) NOT NULL CONSTRAINT chk_gm_coupon_reward_type CHECK (asset_type IN ('STRUCTURE','MAP_TILE','TOY')),
    quantity BIGINT NOT NULL CONSTRAINT chk_gm_coupon_reward_quantity CHECK (quantity BETWEEN 1 AND 9999 AND (asset_type <> 'MAP_TILE' OR quantity = 1)),
    CONSTRAINT pk_gm_coupon_reward PRIMARY KEY (coupon_id,item_id),
    CONSTRAINT fk_gm_coupon_reward_item FOREIGN KEY(item_id,asset_type) REFERENCES gm_item(item_id,asset_type)
);
CREATE TABLE mb_coupon_redemption (
    member_id UUID NOT NULL CONSTRAINT fk_mb_coupon_redemption_member REFERENCES mb_member(member_id) ON DELETE CASCADE,
    coupon_id UUID NOT NULL CONSTRAINT fk_mb_coupon_redemption_coupon REFERENCES gm_coupon(coupon_id),
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_mb_coupon_redemption PRIMARY KEY (member_id,coupon_id)
);
CREATE INDEX ix_mb_coupon_redemption_coupon_date ON mb_coupon_redemption(coupon_id,reg_dtm);
COMMENT ON TABLE gm_coupon IS '공용 쿠폰 정의 및 익명 누적 사용 건수, 탈퇴 시 보존';
COMMENT ON COLUMN gm_coupon.coupon_id IS '쿠폰 ID';
COMMENT ON COLUMN gm_coupon.code IS '공용 쿠폰 코드, 대문자 영문 숫자 밑줄 하이픈';
COMMENT ON COLUMN gm_coupon.name IS '관리자용 쿠폰 이름';
COMMENT ON COLUMN gm_coupon.points IS '지급 포인트, 0이면 아이템만 지급';
COMMENT ON COLUMN gm_coupon.active IS '쿠폰 사용 허용 여부';
COMMENT ON COLUMN gm_coupon.starts_dtm IS '사용 시작 시각, NULL이면 즉시 사용';
COMMENT ON COLUMN gm_coupon.expires_dtm IS '사용 종료 시각, 해당 시각부터 사용 불가, NULL이면 기한 없음';
COMMENT ON COLUMN gm_coupon.max_uses IS '전체 사용 한도, NULL이면 무제한';
COMMENT ON COLUMN gm_coupon.used_count IS '성공한 누적 사용 건수, 탈퇴 시 감소하지 않는 비식별 집계';
COMMENT ON COLUMN gm_coupon.version IS '중지 및 재개 동시 수정 검증 버전';
COMMENT ON COLUMN gm_coupon.reg_dtm IS '발급 시각';
COMMENT ON COLUMN gm_coupon.mod_dtm IS '상태 변경 시각';
COMMENT ON TABLE gm_coupon_reward IS '공용 쿠폰 가방 아이템 보상, 발급 후 고정, 탈퇴 시 보존';
COMMENT ON COLUMN gm_coupon_reward.coupon_id IS '쿠폰 ID';
COMMENT ON COLUMN gm_coupon_reward.item_id IS '지급할 공용 아이템 ID';
COMMENT ON COLUMN gm_coupon_reward.asset_type IS '장식 바닥 장난감으로 제한한 아이템 종류';
COMMENT ON COLUMN gm_coupon_reward.quantity IS '지급 수량, 바닥은 1개만 허용';
COMMENT ON TABLE mb_coupon_redemption IS '계정당 쿠폰 1회 사용 기록, 탈퇴 시 삭제';
COMMENT ON COLUMN mb_coupon_redemption.member_id IS '사용한 회원 ID';
COMMENT ON COLUMN mb_coupon_redemption.coupon_id IS '사용한 쿠폰 ID';
COMMENT ON COLUMN mb_coupon_redemption.reg_dtm IS '보상 지급 완료 시각';
