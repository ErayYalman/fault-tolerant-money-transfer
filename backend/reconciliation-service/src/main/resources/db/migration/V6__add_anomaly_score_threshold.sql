ALTER TABLE anomaly_scores
    ADD COLUMN anomaly_score_threshold DOUBLE PRECISION;

ALTER TABLE anomaly_scores
    ADD CONSTRAINT chk_anomaly_score_threshold
    CHECK (
        anomaly_score_threshold IS NULL
        OR anomaly_score_threshold BETWEEN 0 AND 1
    );
