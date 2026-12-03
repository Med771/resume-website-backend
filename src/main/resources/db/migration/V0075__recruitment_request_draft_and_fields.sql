ALTER TABLE recruitment_requests ALTER COLUMN tasks DROP NOT NULL;
ALTER TABLE recruitment_requests ALTER COLUMN qualification_requirements DROP NOT NULL;
ALTER TABLE recruitment_requests ALTER COLUMN work_conditions DROP NOT NULL;
ALTER TABLE recruitment_requests ALTER COLUMN student_count DROP NOT NULL;

ALTER TABLE recruitment_requests DROP CONSTRAINT ck_recruitment_requests_student_count;
ALTER TABLE recruitment_requests
    ADD CONSTRAINT ck_recruitment_requests_student_count CHECK (student_count IS NULL OR student_count >= 1);

ALTER TABLE recruitment_requests ADD COLUMN paid BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE recruitment_requests ADD COLUMN salary INTEGER;
ALTER TABLE recruitment_requests ADD COLUMN paperwork VARCHAR(32);
ALTER TABLE recruitment_requests ADD COLUMN engagement VARCHAR(32);
ALTER TABLE recruitment_requests ADD COLUMN weekly_load VARCHAR(32);
ALTER TABLE recruitment_requests
    ADD CONSTRAINT ck_recruitment_requests_salary CHECK (salary IS NULL OR salary >= 0);

CREATE TABLE recruitment_request_skills
(
    recruitment_request_id UUID   NOT NULL,
    skill_id               BIGINT NOT NULL,
    CONSTRAINT pk_recruitment_request_skills PRIMARY KEY (recruitment_request_id, skill_id),
    CONSTRAINT fk_rr_skills_request FOREIGN KEY (recruitment_request_id) REFERENCES recruitment_requests (id) ON DELETE CASCADE,
    CONSTRAINT fk_rr_skills_skill FOREIGN KEY (skill_id) REFERENCES skills (id) ON DELETE CASCADE
);

CREATE INDEX idx_rr_skills_skill ON recruitment_request_skills (skill_id);
