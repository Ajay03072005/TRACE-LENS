-- TraceLens Phase 2 Migration: Applications, Application API Keys, and Integrations

CREATE TABLE applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000),
    application_type VARCHAR(40) NOT NULL,
    technology_stack VARCHAR(160) NOT NULL,
    application_url VARCHAR(500),
    environment VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    last_ingested_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_applications_organization FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT chk_applications_type CHECK (application_type IN (
        'WEB_APPLICATION', 'BACKEND_SERVICE', 'MOBILE_APPLICATION', 'MICROSERVICE', 'OTHER'
    )),
    CONSTRAINT chk_applications_environment CHECK (environment IN (
        'DEVELOPMENT', 'TESTING', 'STAGING', 'PRODUCTION'
    )),
    CONSTRAINT chk_applications_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'ARCHIVED'))
);

CREATE INDEX idx_applications_organization_id ON applications (organization_id);
CREATE INDEX idx_applications_org_status ON applications (organization_id, status);
CREATE UNIQUE INDEX uq_applications_org_name_env_active
    ON applications (organization_id, LOWER(name), environment)
    WHERE status <> 'ARCHIVED';

CREATE TABLE application_api_keys (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    key_name VARCHAR(120) NOT NULL,
    key_prefix VARCHAR(24) NOT NULL,
    key_hash VARCHAR(64) NOT NULL,
    key_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    expires_at TIMESTAMPTZ,
    last_used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_api_keys_application FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_api_keys_organization FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT uq_application_api_keys_hash UNIQUE (key_hash),
    CONSTRAINT chk_api_keys_status CHECK (key_status IN ('ACTIVE', 'REVOKED', 'EXPIRED'))
);

CREATE INDEX idx_api_keys_application_id ON application_api_keys (application_id);
CREATE INDEX idx_api_keys_organization_id ON application_api_keys (organization_id);
CREATE INDEX idx_api_keys_app_revoked ON application_api_keys (application_id, revoked_at);

CREATE TABLE integrations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    integration_name VARCHAR(120) NOT NULL,
    integration_type VARCHAR(40) NOT NULL,
    configuration TEXT NOT NULL,
    status VARCHAR(32) NOT NULL,
    last_connected_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_integrations_application FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_integrations_organization FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT chk_integrations_type CHECK (integration_type IN (
        'REST_API', 'OPENTELEMETRY', 'GRAFANA_LOKI', 'ELASTICSEARCH', 'FILE_INGESTION'
    )),
    CONSTRAINT chk_integrations_status CHECK (status IN (
        'CONFIGURED', 'CONNECTED', 'DISCONNECTED', 'ERROR', 'DISABLED'
    ))
);

CREATE INDEX idx_integrations_application_id ON integrations (application_id);
CREATE INDEX idx_integrations_organization_id ON integrations (organization_id);
CREATE UNIQUE INDEX uq_integrations_app_name ON integrations (application_id, LOWER(integration_name));
