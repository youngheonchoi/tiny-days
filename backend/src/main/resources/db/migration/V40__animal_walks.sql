CREATE TABLE gm_walk_place (
    walk_place_id UUID CONSTRAINT pk_gm_walk_place PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    description VARCHAR(1000) NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT FALSE,
    drop_chance INTEGER NOT NULL DEFAULT 30 CONSTRAINT chk_gm_walk_place_drop_chance CHECK (drop_chance BETWEEN 0 AND 100),
    version BIGINT NOT NULL DEFAULT 0,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mod_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE gm_walk_reward (
    walk_place_id UUID NOT NULL CONSTRAINT fk_gm_walk_reward_place REFERENCES gm_walk_place(walk_place_id) ON DELETE CASCADE,
    item_id UUID NOT NULL CONSTRAINT fk_gm_walk_reward_item REFERENCES gm_toy_item(item_id) ON DELETE CASCADE,
    weight INTEGER NOT NULL CONSTRAINT chk_gm_walk_reward_weight CHECK (weight BETWEEN 1 AND 10000),
    CONSTRAINT pk_gm_walk_reward PRIMARY KEY(walk_place_id,item_id)
);
ALTER TABLE gm_farm_animal ADD COLUMN walk_end_dtm TIMESTAMP WITH TIME ZONE;
ALTER TABLE gm_farm_animal ADD CONSTRAINT chk_gm_farm_animal_sheltered_walk CHECK (NOT sheltered OR walk_end_dtm IS NULL);
CREATE TABLE gm_animal_walk (
    walk_id UUID CONSTRAINT pk_gm_animal_walk PRIMARY KEY,
    farm_id UUID NOT NULL CONSTRAINT fk_gm_animal_walk_farm REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    farm_animal_id UUID NOT NULL CONSTRAINT fk_gm_animal_walk_animal REFERENCES gm_farm_animal(farm_animal_id) ON DELETE CASCADE,
    walk_place_id UUID NOT NULL CONSTRAINT fk_gm_animal_walk_place REFERENCES gm_walk_place(walk_place_id),
    reward_item_id UUID CONSTRAINT fk_gm_animal_walk_reward REFERENCES gm_toy_item(item_id) ON DELETE SET NULL,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    return_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_dtm TIMESTAMP WITH TIME ZONE,
    CONSTRAINT chk_gm_animal_walk_duration CHECK (return_dtm > reg_dtm)
);
CREATE INDEX ix_gm_animal_walk_farm_return ON gm_animal_walk(farm_id,completed_dtm,return_dtm);
COMMENT ON TABLE gm_walk_place IS '공용 산책 장소 카탈로그, 탈퇴 시 보존';
COMMENT ON COLUMN gm_walk_place.walk_place_id IS '산책 장소 ID';
COMMENT ON COLUMN gm_walk_place.name IS '산책 장소 이름';
COMMENT ON COLUMN gm_walk_place.description IS '산책 장소 설명';
COMMENT ON COLUMN gm_walk_place.active IS '산책 출발 허용 여부';
COMMENT ON COLUMN gm_walk_place.drop_chance IS '장난감 발견 확률, 0~100 퍼센트';
COMMENT ON COLUMN gm_walk_place.version IS '동시 수정 검증 버전';
COMMENT ON COLUMN gm_walk_place.reg_dtm IS '등록 일시';
COMMENT ON COLUMN gm_walk_place.mod_dtm IS '수정 일시';
COMMENT ON TABLE gm_walk_reward IS '장소별 공용 장난감 보상과 상대 가중치, 탈퇴 시 보존';
COMMENT ON COLUMN gm_walk_reward.walk_place_id IS '산책 장소 ID';
COMMENT ON COLUMN gm_walk_reward.item_id IS '발견 가능한 장난감 ID';
COMMENT ON COLUMN gm_walk_reward.weight IS '발견 성공 시 장난감 선택 상대 가중치, 1~10000';
COMMENT ON COLUMN gm_farm_animal.walk_end_dtm IS '산책 귀환 예정 시각, NULL이면 농장에 있음';
COMMENT ON TABLE gm_animal_walk IS '농장 소유 산책 이력 및 보상 중복 지급 방지, 탈퇴 시 삭제';
COMMENT ON COLUMN gm_animal_walk.walk_id IS '클라이언트 산책 요청 UUID, 재전송 시 중복 출발 방지';
COMMENT ON COLUMN gm_animal_walk.farm_id IS '산책 소유 농장 ID';
COMMENT ON COLUMN gm_animal_walk.farm_animal_id IS '산책 동물 ID';
COMMENT ON COLUMN gm_animal_walk.walk_place_id IS '출발한 산책 장소 ID';
COMMENT ON COLUMN gm_animal_walk.reward_item_id IS '서버가 출발 시 결정한 보상 장난감, 없으면 NULL';
COMMENT ON COLUMN gm_animal_walk.reg_dtm IS '산책 출발 시각';
COMMENT ON COLUMN gm_animal_walk.return_dtm IS '1시간 뒤 자동 귀환 시각';
COMMENT ON COLUMN gm_animal_walk.completed_dtm IS '서버가 귀환 보상 지급을 완료한 시각';
