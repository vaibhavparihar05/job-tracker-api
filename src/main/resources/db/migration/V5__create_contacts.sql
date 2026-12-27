-- Networking contacts / referral tracking, owner-scoped, optionally
-- linked to one application. Deleting the application keeps the contact
-- (application_id set null); deleting the user removes their contacts.
CREATE TABLE contacts (
    id                BIGSERIAL    PRIMARY KEY,
    owner_id          BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    application_id    BIGINT       REFERENCES job_applications (id) ON DELETE SET NULL,
    name              VARCHAR(150) NOT NULL,
    company           VARCHAR(150),
    title             VARCHAR(150),
    email             VARCHAR(255),
    linkedin_url      VARCHAR(1000),
    relationship      VARCHAR(150),
    referral_status   VARCHAR(30)  NOT NULL DEFAULT 'NOT_ASKED'
        CHECK (referral_status IN ('NOT_ASKED','ASKED','AGREED','REFERRED','DECLINED','NO_RESPONSE')),
    last_contacted_date DATE,
    follow_up_date    DATE,
    notes             TEXT,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_contacts_owner ON contacts (owner_id, follow_up_date);
CREATE INDEX idx_contacts_application ON contacts (application_id);
