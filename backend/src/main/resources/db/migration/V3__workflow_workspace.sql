CREATE TABLE workflow_definitions (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    title VARCHAR(100) NOT NULL,
    fields JSONB NOT NULL,
    stages JSONB NOT NULL,
    UNIQUE (organization_id, id)
);

CREATE TABLE workflow_requests (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    definition_id BIGINT NOT NULL,
    requester_id BIGINT NOT NULL,
    submission_key UUID NOT NULL,
    answers JSONB NOT NULL,
    stage INTEGER NOT NULL DEFAULT 0 CHECK (stage >= 0),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, id),
    UNIQUE (organization_id, requester_id, submission_key),
    FOREIGN KEY (organization_id, definition_id) REFERENCES workflow_definitions(organization_id, id),
    FOREIGN KEY (organization_id, requester_id) REFERENCES organization_members(organization_id, user_id)
);

CREATE TABLE workspace_events (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    request_id BIGINT,
    action VARCHAR(32) NOT NULL,
    detail VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (organization_id, actor_id) REFERENCES organization_members(organization_id,user_id),
    FOREIGN KEY (organization_id, request_id) REFERENCES workflow_requests(organization_id,id)
);

CREATE INDEX workflow_request_queue ON workflow_requests(organization_id, status, id DESC);
CREATE INDEX workspace_activity ON workspace_events(organization_id, id DESC);
