CREATE TABLE job_applications (
    id             BIGSERIAL    PRIMARY KEY,
    owner_id       BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    company        VARCHAR(150) NOT NULL,
    role           VARCHAR(150) NOT NULL,
    location       VARCHAR(150),
    job_url        VARCHAR(1000),
    status         VARCHAR(30)  NOT NULL CHECK (status IN
                       ('APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN')),
    applied_date   DATE         NOT NULL,
    follow_up_date DATE,
    salary_min     NUMERIC(12, 2),
    salary_max     NUMERIC(12, 2),
    notes          TEXT,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_job_applications_owner ON job_applications (owner_id);
CREATE INDEX idx_job_applications_owner_status ON job_applications (owner_id, status);
CREATE INDEX idx_job_applications_owner_follow_up ON job_applications (owner_id, follow_up_date);
