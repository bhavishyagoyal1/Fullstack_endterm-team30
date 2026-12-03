-- Munim AI — PostgreSQL reference schema.
-- The default application profile uses the H2 migration in ../migration/h2.
-- To use PostgreSQL, replace the H2 Flyway migration with this schema (or keep
-- Flyway and move these statements into a PostgreSQL migration folder), then set:
--   MUNIMAI_DB_URL=jdbc:postgresql://localhost:5432/munimai
--   MUNIMAI_DB_USERNAME=munim
--   MUNIMAI_DB_PASSWORD=your-password
-- and add the PostgreSQL JDBC driver to backend/pom.xml.

CREATE TABLE app_users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(80) NOT NULL UNIQUE,
    password_hash VARCHAR(120) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    role VARCHAR(20) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE contacts (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    normalized_name VARCHAR(160) NOT NULL UNIQUE,
    phone_number VARCHAR(40),
    notes VARCHAR(500),
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE inbound_messages (
    id BIGSERIAL PRIMARY KEY,
    external_id VARCHAR(255) NOT NULL UNIQUE,
    sender_id VARCHAR(80) NOT NULL,
    sender_name VARCHAR(160),
    message_type VARCHAR(20) NOT NULL,
    provider VARCHAR(40) NOT NULL,
    raw_payload TEXT,
    media_id VARCHAR(255),
    media_url VARCHAR(1024),
    status VARCHAR(30) NOT NULL,
    reply_text VARCHAR(2000),
    error_message VARCHAR(1000),
    duplicate_of_id BIGINT,
    received_at TIMESTAMPTZ NOT NULL,
    processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE transcripts (
    id BIGSERIAL PRIMARY KEY,
    inbound_message_id BIGINT NOT NULL UNIQUE REFERENCES inbound_messages(id) ON DELETE CASCADE,
    text TEXT NOT NULL,
    language VARCHAR(20) NOT NULL,
    confidence DOUBLE PRECISION NOT NULL,
    engine VARCHAR(40) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE pending_confirmations (
    id BIGSERIAL PRIMARY KEY,
    token VARCHAR(64) NOT NULL UNIQUE,
    inbound_message_id BIGINT NOT NULL REFERENCES inbound_messages(id),
    contact_id BIGINT REFERENCES contacts(id),
    intent_json TEXT,
    contact_candidates TEXT,
    proposed_contact_name VARCHAR(160),
    proposed_amount DECIMAL(19, 2),
    proposed_direction VARCHAR(20),
    proposed_category VARCHAR(80),
    note VARCHAR(1000),
    reason VARCHAR(2000) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,
    resolved_by VARCHAR(120),
    resulting_entry_id BIGINT,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE ledger_entries (
    id BIGSERIAL PRIMARY KEY,
    contact_id BIGINT REFERENCES contacts(id),
    inbound_message_id BIGINT REFERENCES inbound_messages(id),
    confirmation_id BIGINT REFERENCES pending_confirmations(id),
    amount DECIMAL(19, 2) NOT NULL,
    direction VARCHAR(20) NOT NULL,
    entry_type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    category VARCHAR(80),
    narration VARCHAR(1000),
    reverses_entry_id BIGINT UNIQUE REFERENCES ledger_entries(id),
    reversed_by_entry_id BIGINT,
    occurred_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    created_by VARCHAR(120) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE audit_events (
    id BIGSERIAL PRIMARY KEY,
    entity_type VARCHAR(40) NOT NULL,
    entity_id BIGINT NOT NULL,
    action VARCHAR(80) NOT NULL,
    actor VARCHAR(120) NOT NULL,
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_contacts_name ON contacts(name);
CREATE INDEX idx_inbound_messages_received ON inbound_messages(received_at DESC);
CREATE INDEX idx_inbound_messages_status ON inbound_messages(status);
CREATE INDEX idx_pending_confirmations_status ON pending_confirmations(status);
CREATE INDEX idx_pending_confirmations_message ON pending_confirmations(inbound_message_id);
CREATE INDEX idx_ledger_entries_contact ON ledger_entries(contact_id);
CREATE INDEX idx_ledger_entries_message ON ledger_entries(inbound_message_id);
CREATE INDEX idx_ledger_entries_occurred ON ledger_entries(occurred_at DESC);
CREATE INDEX idx_audit_events_entity ON audit_events(entity_type, entity_id);
CREATE INDEX idx_audit_events_created ON audit_events(created_at DESC);
