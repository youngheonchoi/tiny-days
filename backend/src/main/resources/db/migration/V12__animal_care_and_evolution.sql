ALTER TABLE gm_animal ADD COLUMN parent_animal_id UUID CONSTRAINT fk_gm_animal_parent_animal_id REFERENCES gm_animal(animal_id);
ALTER TABLE gm_animal ADD COLUMN evolution_weight INTEGER NOT NULL DEFAULT 0 CONSTRAINT chk_gm_animal_evolution_weight CHECK (evolution_weight BETWEEN 0 AND 10000);
ALTER TABLE gm_animal ADD COLUMN care_points BIGINT NOT NULL DEFAULT 0 CONSTRAINT chk_gm_animal_care_points CHECK (care_points BETWEEN 0 AND 1000000);
ALTER TABLE gm_animal ADD CONSTRAINT chk_gm_animal_parent CHECK (parent_animal_id IS NULL OR parent_animal_id <> animal_id);
CREATE INDEX ix_gm_animal_parent ON gm_animal(parent_animal_id);

ALTER TABLE gm_farm_animal DROP CONSTRAINT uq_gm_farm_animal_type;
ALTER TABLE gm_farm_animal ADD COLUMN fullness INTEGER NOT NULL DEFAULT 100 CONSTRAINT chk_gm_farm_animal_fullness CHECK (fullness BETWEEN 0 AND 100);
ALTER TABLE gm_farm_animal ADD COLUMN health INTEGER NOT NULL DEFAULT 100 CONSTRAINT chk_gm_farm_animal_health CHECK (health BETWEEN 0 AND 100);
ALTER TABLE gm_farm_animal ADD COLUMN intimacy INTEGER NOT NULL DEFAULT 0 CONSTRAINT chk_gm_farm_animal_intimacy CHECK (intimacy BETWEEN 0 AND 100);
ALTER TABLE gm_farm_animal ADD COLUMN state_check_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE gm_farm_animal ADD COLUMN last_pet_dtm TIMESTAMP WITH TIME ZONE;
ALTER TABLE gm_farm_animal ADD COLUMN toy_item_id UUID CONSTRAINT fk_gm_farm_animal_toy_item_id REFERENCES gm_toy_item(item_id);
CREATE INDEX ix_gm_farm_animal_due ON gm_farm_animal(state_check_dtm);

ALTER TABLE gm_item ADD COLUMN price BIGINT NOT NULL DEFAULT 0 CONSTRAINT chk_gm_item_price CHECK (price BETWEEN 0 AND 1000000);
ALTER TABLE gm_toy_item ADD COLUMN grade VARCHAR(30) NOT NULL DEFAULT '일반';
ALTER TABLE gm_toy_item ADD COLUMN intimacy_gain INTEGER NOT NULL DEFAULT 1 CONSTRAINT chk_gm_toy_item_intimacy_gain CHECK (intimacy_gain BETWEEN 1 AND 100);

CREATE TABLE gm_item_purchase (
    purchase_id UUID CONSTRAINT pk_gm_item_purchase PRIMARY KEY,
    farm_id UUID NOT NULL CONSTRAINT fk_gm_item_purchase_farm_id REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    item_id UUID NOT NULL CONSTRAINT fk_gm_item_purchase_item_id REFERENCES gm_item(item_id),
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE gm_animal_evolution (
    evolution_id UUID CONSTRAINT pk_gm_animal_evolution PRIMARY KEY,
    farm_animal_id UUID NOT NULL CONSTRAINT fk_gm_animal_evolution_farm_animal_id REFERENCES gm_farm_animal(farm_animal_id) ON DELETE CASCADE,
    from_animal_id UUID NOT NULL CONSTRAINT fk_gm_animal_evolution_from_animal_id REFERENCES gm_animal(animal_id),
    to_animal_id UUID NOT NULL CONSTRAINT fk_gm_animal_evolution_to_animal_id REFERENCES gm_animal(animal_id),
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON COLUMN gm_animal.parent_animal_id IS '성장 전 기본 동물 ID. 기본 동물은 NULL, 하위 동물은 기본 동물 보상 상속';
COMMENT ON COLUMN gm_animal.evolution_weight IS '성장 확률, 1=0.01%, 활성 후보 합계 10000';
COMMENT ON COLUMN gm_animal.care_points IS '유효한 밥 주기 및 쓰다듬기 공통 보상 포인트, 0~1000000';
COMMENT ON COLUMN gm_farm_animal.fullness IS '포만감, 초기 100, 0~100%, 시간당 5 감소';
COMMENT ON COLUMN gm_farm_animal.health IS '건강, 초기 100, 0~100%, 시간 체크 후 포만감 0이면 10 감소';
COMMENT ON COLUMN gm_farm_animal.intimacy IS '친밀도, 초기 0, 0~100%, 감소 없음';
COMMENT ON COLUMN gm_farm_animal.state_check_dtm IS '마지막으로 반영한 시간 단위 경계. 미접속 경과 시간 이월 기준';
COMMENT ON COLUMN gm_farm_animal.last_pet_dtm IS '마지막 유효 쓰다듬기 시각. NULL이면 최초 획득 가능';
COMMENT ON COLUMN gm_farm_animal.toy_item_id IS '장착 장난감 ID. 농장 인벤토리 보유 수량 내에서 동물별 장착';
COMMENT ON COLUMN gm_item.price IS '상점 구매 포인트, 0이면 무료, 0~1000000';
COMMENT ON COLUMN gm_toy_item.grade IS '장난감 등급 표시 이름, 1~30자';
COMMENT ON COLUMN gm_toy_item.intimacy_gain IS '쓰다듬기 친밀도 증가량, 1~100%';
COMMENT ON TABLE gm_item_purchase IS '아이템 구매 이력과 구매 요청 재전송 중복 결제 방지';
COMMENT ON COLUMN gm_item_purchase.purchase_id IS '클라이언트 생성 구매 요청 UUID';
COMMENT ON COLUMN gm_item_purchase.farm_id IS '구매 농장 ID';
COMMENT ON COLUMN gm_item_purchase.item_id IS '구매 아이템 ID, 요청당 수량 1';
COMMENT ON COLUMN gm_item_purchase.reg_dtm IS '구매 완료 일시';
COMMENT ON TABLE gm_animal_evolution IS '기본 동물에서 확률에 따라 결정된 성장 결과 이력';
COMMENT ON COLUMN gm_animal_evolution.evolution_id IS '성장 이력 ID';
COMMENT ON COLUMN gm_animal_evolution.farm_animal_id IS '성장한 보유 동물 ID';
COMMENT ON COLUMN gm_animal_evolution.from_animal_id IS '성장 전 기본 동물 ID';
COMMENT ON COLUMN gm_animal_evolution.to_animal_id IS '성장 후 하위 동물 ID';
COMMENT ON COLUMN gm_animal_evolution.reg_dtm IS '성장 완료 일시';
COMMENT ON COLUMN gm_animal_asset.growth_stage IS '이전 단계별 에셋 호환용 컬럼. 현재 성장 판정에는 사용하지 않음';
COMMENT ON COLUMN gm_farm_animal.growth_stage IS '이전 단계 성장 호환용 컬럼. 현재 성장 판정에는 사용하지 않음';
