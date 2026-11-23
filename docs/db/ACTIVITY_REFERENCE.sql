-- Generated from ACTIVITY_REFERENCE.csv for PostgreSQL.
-- Assumes Hibernate has already created public.activity_reference.
BEGIN;

INSERT INTO activity_reference (activity_name, detail1_name, detail1_unit, detail1_point_per_unit, detail1_max_scored_value, detail2_name, detail2_unit, detail2_point_per_unit, detail2_max_scored_value, created_at, updated_at)
VALUES
    ('jogging', 'distance', 'km', 5, 20, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('walking', 'distance', 'km', 2, 20, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('running', 'distance', 'km', 6, 20, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('cycling', 'distance', 'km', 1.5, 60, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('swimming', 'distance', 'm', 0.04, 3000, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('hiking', 'distance', 'km', 3, 30, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('treadmill', 'distance', 'km', 4, 20, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('elliptical', 'duration', 'minutes', 0.5, 180, 'distance', 'km', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('rowing', 'distance', 'm', 0.03, 3000, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('stair_climbing', 'duration', 'minutes', 0.6, 120, 'floors', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('jump_rope', 'repetitions', 'count', 0.02, 5000, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('badminton', 'duration', 'minutes', 0.6, 180, 'player_mode', 'people', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('tennis', 'duration', 'minutes', 0.6, 180, 'player_mode', 'people', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('table_tennis', 'duration', 'minutes', 0.4, 180, 'player_mode', 'people', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('basketball', 'duration', 'minutes', 0.5, 180, 'points_scored', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('football', 'duration', 'minutes', 0.5, 180, 'goals', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('volleyball', 'duration', 'minutes', 0.4, 180, 'sets_played', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('baseball', 'duration', 'minutes', 0.4, 180, 'innings_played', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('boxing', 'duration', 'minutes', 0.8, 120, 'rounds', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('martial_arts', 'duration', 'minutes', 0.7, 120, 'rounds', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('weight_training', 'total_sets', 'count', 3, 20, 'avg_reps_per_set', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('push_ups', 'repetitions', 'count', 0.5, 200, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('sit_ups', 'repetitions', 'count', 0.35, 250, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('squats', 'repetitions', 'count', 0.4, 250, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('plank', 'duration', 'seconds', 0.05, 1200, 'sets', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('yoga', 'duration', 'minutes', 0.3, 180, NULL, NULL, 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('pilates', 'duration', 'minutes', 0.35, 180, NULL, NULL, 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('dancing', 'duration', 'minutes', 0.4, 180, NULL, NULL, 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('skiing', 'distance', 'km', 4, 25, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('snowboarding', 'distance', 'km', 4, 25, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('surfing', 'duration', 'minutes', 0.5, 180, NULL, NULL, 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('kayaking', 'distance', 'km', 3, 30, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('canoeing', 'distance', 'km', 2.5, 30, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('rock_climbing', 'duration', 'minutes', 0.8, 120, 'routes_completed', 'count', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('golf', 'holes_played', 'count', 4, 18, 'duration', 'minutes', 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT (activity_name) DO UPDATE SET
    detail1_name = EXCLUDED.detail1_name,
    detail1_unit = EXCLUDED.detail1_unit,
    detail1_point_per_unit = EXCLUDED.detail1_point_per_unit,
    detail1_max_scored_value = EXCLUDED.detail1_max_scored_value,
    detail2_name = EXCLUDED.detail2_name,
    detail2_unit = EXCLUDED.detail2_unit,
    detail2_point_per_unit = EXCLUDED.detail2_point_per_unit,
    detail2_max_scored_value = EXCLUDED.detail2_max_scored_value,
    updated_at = CURRENT_TIMESTAMP;

SELECT setval(
    pg_get_serial_sequence('activity_reference', 'activity_id'),
    COALESCE((SELECT MAX(activity_id) FROM activity_reference), 1),
    EXISTS (SELECT 1 FROM activity_reference)
);

COMMIT;
