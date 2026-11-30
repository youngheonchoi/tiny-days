-- Preserve catalog IDs, S3 keys, equipped floors and ownership.
ALTER TABLE gm_world_asset RENAME TO gm_item;
ALTER TABLE gm_item RENAME COLUMN world_asset_id TO item_id;
ALTER TABLE gm_item DROP CONSTRAINT chk_gm_world_asset_asset_type;
ALTER TABLE gm_item ADD CONSTRAINT chk_gm_item_type
    CHECK (asset_type IN ('STRUCTURE', 'MAP_TILE', 'FOOD', 'TOY'));
ALTER TABLE gm_item ADD CONSTRAINT uq_gm_item_id_type UNIQUE (item_id, asset_type);

-- Each typed definition extends the shared catalog. Composite foreign keys
-- prevent, for example, a floor from being registered as a decoration.
CREATE TABLE gm_decoration_object (
    item_id UUID PRIMARY KEY,
    asset_type VARCHAR(16) NOT NULL DEFAULT 'STRUCTURE' CHECK (asset_type='STRUCTURE'),
    FOREIGN KEY (item_id, asset_type) REFERENCES gm_item(item_id, asset_type) ON DELETE CASCADE
);
CREATE TABLE gm_floor_object (
    item_id UUID PRIMARY KEY,
    asset_type VARCHAR(16) NOT NULL DEFAULT 'MAP_TILE' CHECK (asset_type='MAP_TILE'),
    FOREIGN KEY (item_id, asset_type) REFERENCES gm_item(item_id, asset_type) ON DELETE CASCADE
);
CREATE TABLE gm_food_item (
    item_id UUID PRIMARY KEY,
    asset_type VARCHAR(16) NOT NULL DEFAULT 'FOOD' CHECK (asset_type='FOOD'),
    FOREIGN KEY (item_id, asset_type) REFERENCES gm_item(item_id, asset_type) ON DELETE CASCADE
);
CREATE TABLE gm_toy_item (
    item_id UUID PRIMARY KEY,
    asset_type VARCHAR(16) NOT NULL DEFAULT 'TOY' CHECK (asset_type='TOY'),
    FOREIGN KEY (item_id, asset_type) REFERENCES gm_item(item_id, asset_type) ON DELETE CASCADE
);
INSERT INTO gm_decoration_object (item_id) SELECT item_id FROM gm_item WHERE asset_type='STRUCTURE';
INSERT INTO gm_floor_object (item_id) SELECT item_id FROM gm_item WHERE asset_type='MAP_TILE';

ALTER TABLE gm_farm_tile RENAME TO gm_inventory;
ALTER TABLE gm_inventory RENAME COLUMN farm_tile_id TO inventory_id;
ALTER TABLE gm_inventory RENAME COLUMN world_asset_id TO item_id;
ALTER TABLE gm_inventory ADD COLUMN asset_type VARCHAR(16);
UPDATE gm_inventory SET asset_type=(SELECT asset_type FROM gm_item WHERE gm_item.item_id=gm_inventory.item_id);
ALTER TABLE gm_inventory ALTER COLUMN asset_type SET NOT NULL;
ALTER TABLE gm_inventory ADD COLUMN quantity BIGINT NOT NULL DEFAULT 1;
ALTER TABLE gm_inventory ADD CONSTRAINT fk_gm_inventory_item_type
    FOREIGN KEY (item_id, asset_type) REFERENCES gm_item(item_id, asset_type);
ALTER TABLE gm_inventory ADD CONSTRAINT chk_gm_inventory_quantity
    CHECK (quantity > 0 AND (asset_type <> 'MAP_TILE' OR quantity=1));

COMMENT ON TABLE gm_item IS 'Shared item catalog: identity, type, display and image metadata';
COMMENT ON TABLE gm_decoration_object IS 'Decoration object definitions';
COMMENT ON TABLE gm_floor_object IS 'Floor object definitions';
COMMENT ON TABLE gm_food_item IS 'Food item definitions';
COMMENT ON TABLE gm_toy_item IS 'Toy item definitions';
COMMENT ON TABLE gm_inventory IS 'One inventory per farm; quantities by item, floors permanently owned once';
