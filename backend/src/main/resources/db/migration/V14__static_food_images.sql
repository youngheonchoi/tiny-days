-- Still images use the whole image as one frame; sprite uploads retain their
-- existing 2048px validation limit in the application.
ALTER TABLE gm_item DROP CONSTRAINT chk_gm_world_asset_frame_width;
ALTER TABLE gm_item DROP CONSTRAINT chk_gm_world_asset_frame_height;
ALTER TABLE gm_item ADD CONSTRAINT chk_gm_item_frame_width CHECK (frame_width BETWEEN 1 AND 4096);
ALTER TABLE gm_item ADD CONSTRAINT chk_gm_item_frame_height CHECK (frame_height BETWEEN 1 AND 4096);
UPDATE gm_item SET frame_width=image_width,frame_height=image_height,frame_count=1,fps=1,
    version=version+1,mod_dtm=CURRENT_TIMESTAMP
    WHERE asset_type='FOOD' AND object_key IS NOT NULL
      AND (frame_width<>image_width OR frame_height<>image_height OR frame_count<>1 OR fps<>1);
COMMENT ON COLUMN gm_item.frame_width IS '프레임 너비(px). 정지 먹이는 전체 이미지 너비, 최대 4096';
COMMENT ON COLUMN gm_item.frame_height IS '프레임 높이(px). 정지 먹이는 전체 이미지 높이, 최대 4096';
