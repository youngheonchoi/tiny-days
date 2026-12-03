-- Preserve all earned experience, currency, and animals; only recalculate grades.
UPDATE gm_farm SET grade = CASE
    WHEN experience_points >= 4620000 THEN 'PARADISE'
    WHEN experience_points >= 3230000 THEN 'SUNLIGHT'
    WHEN experience_points >= 2240000 THEN 'MOONLIGHT'
    WHEN experience_points >= 1480000 THEN 'STARLIGHT'
    WHEN experience_points >= 930000 THEN 'RAINBOW'
    WHEN experience_points >= 550000 THEN 'FIELD'
    WHEN experience_points >= 300000 THEN 'FOREST'
    WHEN experience_points >= 150000 THEN 'TREE'
    WHEN experience_points >= 65000 THEN 'FLOWER'
    WHEN experience_points >= 20000 THEN 'LEAF'
    WHEN experience_points >= 1000 THEN 'SPROUT'
    ELSE 'SEED'
END, version = version + 1;
