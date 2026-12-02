-- Keep recognized grades; normalize old free-form grades to the default.
UPDATE gm_toy_item SET grade='일반' WHERE grade NOT IN ('일반','특별','희귀','명품');
ALTER TABLE gm_toy_item ADD CONSTRAINT chk_gm_toy_item_grade CHECK (grade IN ('일반','특별','희귀','명품'));
