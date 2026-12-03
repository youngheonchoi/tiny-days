-- Preserve earned experience and currency; align stored grades with the new curve.
UPDATE gm_farm SET grade = CASE
    WHEN experience_points >= 1000000 THEN 'PARADISE'
    WHEN experience_points >= 710000 THEN 'SUNLIGHT'
    WHEN experience_points >= 480000 THEN 'MOONLIGHT'
    WHEN experience_points >= 300000 THEN 'STARLIGHT'
    WHEN experience_points >= 170000 THEN 'RAINBOW'
    WHEN experience_points >= 85000 THEN 'FIELD'
    WHEN experience_points >= 35000 THEN 'FOREST'
    WHEN experience_points >= 12000 THEN 'TREE'
    WHEN experience_points >= 3000 THEN 'FLOWER'
    WHEN experience_points >= 500 THEN 'LEAF'
    WHEN experience_points >= 100 THEN 'SPROUT'
    ELSE 'SEED'
END, version = version + 1;
