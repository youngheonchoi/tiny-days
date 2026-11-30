ALTER TABLE gm_animal_asset ADD COLUMN animation_json TEXT;
ALTER TABLE gm_animal_asset DROP CONSTRAINT chk_gm_animal_asset_action_code;
ALTER TABLE gm_animal_asset ADD CONSTRAINT chk_gm_animal_asset_action_code
    CHECK (action_code IN ('IDLE','WALK','EAT','SLEEP','REACT','SHEET'));
ALTER TABLE gm_animal_asset ADD CONSTRAINT chk_gm_animal_asset_animation_json
    CHECK ((action_code='SHEET' AND animation_json IS NOT NULL)
        OR (action_code<>'SHEET' AND animation_json IS NULL));
COMMENT ON COLUMN gm_animal_asset.animation_json IS 'Validated version 1 sprite layout: 8 standing directions, left/right eat and walk';
