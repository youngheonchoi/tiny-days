CREATE TABLE gm_decoration_placement (
    placement_id UUID PRIMARY KEY,
    farm_id UUID NOT NULL,
    item_id UUID NOT NULL REFERENCES gm_decoration_object(item_id),
    position DOUBLE PRECISION NOT NULL CHECK (position >= 0 AND position <= 1),
    version BIGINT NOT NULL DEFAULT 0,
    reg_dtm TIMESTAMP WITH TIME ZONE NOT NULL,
    FOREIGN KEY (farm_id, item_id) REFERENCES gm_inventory(farm_id, item_id) ON DELETE CASCADE
);
CREATE INDEX ix_gm_decoration_placement_farm ON gm_decoration_placement(farm_id, item_id);
COMMENT ON TABLE gm_decoration_placement IS 'Placed decorations; inventory quantity is total owned, unused quantity excludes placements';
COMMENT ON COLUMN gm_decoration_placement.position IS 'Horizontal fraction 0..1 of available space; bottom aligned to floor';
