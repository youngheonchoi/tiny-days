-- NULL means unchecked. A unique nullable flag permits exactly one checked map.
ALTER TABLE gm_world_asset ADD COLUMN default_tile BOOLEAN;
ALTER TABLE gm_world_asset ADD CONSTRAINT uq_gm_world_asset_default_tile UNIQUE (default_tile);
ALTER TABLE gm_world_asset ADD CONSTRAINT chk_gm_world_asset_default_tile
    CHECK (default_tile IS NULL OR (default_tile=TRUE AND asset_type='MAP_TILE'));
COMMENT ON COLUMN gm_world_asset.default_tile IS '기본 제공 타일 (TRUE: 선택, NULL: 미선택, 최대 하나)';
