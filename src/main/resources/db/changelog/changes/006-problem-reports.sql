--liquibase formatted sql

--changeset fleetlog:006-problem-reports
-- A problem with a vehicle, reported from one of the reporter's own trips (SPEC-03, BR-19). The vehicle
-- isn't stored: it is the trip's, and a reportable trip (plan approved or completed) can't change it.
CREATE TABLE problem_report
(
    id              UUID PRIMARY KEY,
    organization_id UUID          NOT NULL REFERENCES organization (id),
    trip_id         UUID          NOT NULL REFERENCES trip (id),
    reported_by_id  UUID          NOT NULL REFERENCES app_user (id),
    severity        VARCHAR(16)   NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
    description     VARCHAR(2000) NOT NULL,
    status          VARCHAR(16)   NOT NULL CHECK (status IN ('OPEN', 'PENDING', 'RESOLVED')),
    reported_at     TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_problem_report_organization ON problem_report (organization_id);
CREATE INDEX ix_problem_report_trip ON problem_report (trip_id);

-- One entry per status change, each with the Fleet Manager's note (BR-17). Creating a report adds none.
CREATE TABLE problem_report_history
(
    id                UUID PRIMARY KEY,
    problem_report_id UUID          NOT NULL REFERENCES problem_report (id) ON DELETE CASCADE,
    status            VARCHAR(16)   NOT NULL CHECK (status IN ('OPEN', 'PENDING', 'RESOLVED')),
    note              VARCHAR(1000) NOT NULL,
    changed_by_id     UUID          NOT NULL REFERENCES app_user (id),
    changed_at        TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_problem_report_history_report ON problem_report_history (problem_report_id);
