-- Status history: one row per status transition, so the analytics funnel
-- can credit stages an application actually passed through (e.g. rejected
-- after interviewing) instead of guessing from the current status.
-- from_status is NULL for the creation entry.
CREATE TABLE status_history (
    id             BIGSERIAL   PRIMARY KEY,
    application_id BIGINT      NOT NULL REFERENCES job_applications (id) ON DELETE CASCADE,
    from_status    VARCHAR(30) CHECK (from_status IN
                       ('APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN')),
    to_status      VARCHAR(30) NOT NULL CHECK (to_status IN
                       ('APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN')),
    changed_at     TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_status_history_application ON status_history (application_id, changed_at);

-- Backfill: applications that predate this table get a single creation
-- entry stamped at their created_at with their current status. Their
-- intermediate transitions were never recorded and are NOT invented here,
-- so the funnel for those rows remains a floor (see AnalyticsResponse).
INSERT INTO status_history (application_id, from_status, to_status, changed_at)
SELECT id, NULL, status, created_at FROM job_applications;
