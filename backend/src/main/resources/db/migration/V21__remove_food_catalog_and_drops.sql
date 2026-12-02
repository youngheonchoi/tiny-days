-- Food is now a transient, built-in game mechanic.
DROP TABLE gm_food_drop;
DELETE FROM gm_item_purchase WHERE item_id IN (SELECT item_id FROM gm_item WHERE asset_type='FOOD');
DELETE FROM gm_inventory WHERE asset_type='FOOD';
DROP TABLE gm_food_item;
DELETE FROM gm_item WHERE asset_type='FOOD';
ALTER TABLE gm_item DROP CONSTRAINT chk_gm_item_type;
ALTER TABLE gm_item ADD CONSTRAINT chk_gm_item_type CHECK (asset_type IN ('STRUCTURE', 'MAP_TILE', 'TOY'));
