CREATE TABLE gm_food_drop (
    food_drop_id UUID CONSTRAINT pk_gm_food_drop PRIMARY KEY,
    farm_id UUID NOT NULL CONSTRAINT fk_gm_food_drop_farm_id REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    item_id UUID NOT NULL CONSTRAINT fk_gm_food_drop_item_id REFERENCES gm_food_item(item_id),
    position_x DOUBLE PRECISION NOT NULL CONSTRAINT chk_gm_food_drop_position_x CHECK (position_x BETWEEN 0 AND 1),
    start_y DOUBLE PRECISION NOT NULL CONSTRAINT chk_gm_food_drop_start_y CHECK (start_y BETWEEN 0 AND 1),
    status VARCHAR(12) NOT NULL CONSTRAINT chk_gm_food_drop_status CHECK (status IN ('ACTIVE','EATEN','RETURNED')),
    consumed_by UUID CONSTRAINT fk_gm_food_drop_consumed_by REFERENCES gm_farm_animal(farm_animal_id) ON DELETE CASCADE,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_gm_food_drop_consumed CHECK ((status='EATEN' AND consumed_by IS NOT NULL) OR (status<>'EATEN' AND consumed_by IS NULL))
);
CREATE INDEX ix_gm_food_drop_farm_status ON gm_food_drop(farm_id,status);
CREATE INDEX ix_gm_food_drop_status_expires ON gm_food_drop(status,expires_dtm);
COMMENT ON TABLE gm_food_drop IS '농장 바닥 먹이 예약, 섭취 및 미섭취 자동 회수 이력';
COMMENT ON COLUMN gm_food_drop.food_drop_id IS '클라이언트 생성 먹이 놓기 요청 UUID. 재전송 중복 소비 방지';
COMMENT ON COLUMN gm_food_drop.farm_id IS '먹이가 놓인 농장 ID';
COMMENT ON COLUMN gm_food_drop.item_id IS '예약한 먹이 아이템 ID. 한 번에 1개';
COMMENT ON COLUMN gm_food_drop.position_x IS '동물 이동 영역 내 가로 위치 비율, 0~1';
COMMENT ON COLUMN gm_food_drop.start_y IS '클릭한 낙하 시작 높이 비율, 위 0~바닥 1';
COMMENT ON COLUMN gm_food_drop.status IS 'ACTIVE: 바닥 예약 중, EATEN: 섭취 완료, RETURNED: 자동 회수';
COMMENT ON COLUMN gm_food_drop.consumed_by IS '실제로 먹은 보유 동물 ID. 미섭취 시 NULL';
COMMENT ON COLUMN gm_food_drop.reg_dtm IS '먹이를 놓은 서버 시각. 600ms 후 착지';
COMMENT ON COLUMN gm_food_drop.expires_dtm IS '미섭취 먹이 자동 회수 시각, 등록 후 60초';
