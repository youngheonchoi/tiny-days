CREATE TABLE gm_farm_tile (
    farm_tile_id UUID NOT NULL PRIMARY KEY,
    farm_id UUID NOT NULL REFERENCES gm_farm(farm_id) ON DELETE CASCADE,
    world_asset_id UUID NOT NULL REFERENCES gm_world_asset(world_asset_id),
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_gm_farm_tile UNIQUE (farm_id, world_asset_id)
);
ALTER TABLE gm_farm ADD COLUMN equipped_map_asset_id UUID REFERENCES gm_world_asset(world_asset_id);

INSERT INTO gm_farm_tile (farm_tile_id, farm_id, world_asset_id, reg_dtm)
SELECT f.farm_id, f.farm_id, a.world_asset_id, CURRENT_TIMESTAMP
FROM gm_farm f CROSS JOIN gm_world_asset a
WHERE a.asset_type='MAP_TILE' AND a.code='green01' AND a.active=TRUE
  AND a.object_key IS NOT NULL AND a.frame_height=1 AND a.image_height=1 AND a.frame_count=1;

UPDATE gm_farm SET equipped_map_asset_id=(
    SELECT t.world_asset_id FROM gm_farm_tile t WHERE t.farm_id=gm_farm.farm_id
);

COMMENT ON TABLE gm_farm_tile IS '농장별 보유 바닥 타일 (영구 보유 아이템)';
COMMENT ON COLUMN gm_farm.equipped_map_asset_id IS '현재 장착한 보유 맵 타일';
