-- Interview prep per application: question bank + checklist.
-- Both cascade-delete with their application.
CREATE TABLE interview_questions (
    id             BIGSERIAL    PRIMARY KEY,
    application_id BIGINT       NOT NULL REFERENCES job_applications (id) ON DELETE CASCADE,
    category       VARCHAR(30)  NOT NULL CHECK (category IN ('BEHAVIORAL', 'TECHNICAL', 'COMPANY')),
    question       VARCHAR(500) NOT NULL,
    answer_notes   TEXT,
    confidence     INTEGER      CHECK (confidence BETWEEN 1 AND 5),
    practiced      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_interview_questions_application
    ON interview_questions (application_id, created_at);

CREATE TABLE prep_checklist_items (
    id             BIGSERIAL    PRIMARY KEY,
    application_id BIGINT       NOT NULL REFERENCES job_applications (id) ON DELETE CASCADE,
    label          VARCHAR(300) NOT NULL,
    done           BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_order     INTEGER      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_prep_checklist_application
    ON prep_checklist_items (application_id, sort_order);
