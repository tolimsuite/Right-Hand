DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM right_hand_error_log
        WHERE sample_hash IS NOT NULL
        GROUP BY sample_hash
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'right_hand_error_log contains duplicate non-null sample_hash values; resolve duplicates before creating uk_right_hand_error_log_sample_hash';
    END IF;
END
$$;

CREATE UNIQUE INDEX CONCURRENTLY IF NOT EXISTS uk_right_hand_error_log_sample_hash
    ON right_hand_error_log (sample_hash);
