-- Munim AI — MySQL 8 reference schema.
-- The default application profile uses the H2 migration in ../migration/h2.
-- Add com.mysql:mysql-connector-j to backend/pom.xml before switching to MySQL.

CREATE TABLE app_users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(80) NOT NULL UNIQUE,
    password_hash VARCHAR(120) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    role VARCHAR(20) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE contacts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    normalized_name VARCHAR(160) NOT NULL UNIQUE,
    phone_number VARCHAR(40),
    notes VARCHAR(500),
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE inbound_messages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    external_id VARCHAR(255) NOT NULL UNIQUE,
    sender_id VARCHAR(80) NOT NULL,
    sender_name VARCHAR(160),
    message_type VARCHAR(20) NOT NULL,
    provider VARCHAR(40) NOT NULL,
    raw_payload LONGTEXT,
    media_id VARCHAR(255),
    media_url VARCHAR(1024),
    status VARCHAR(30) NOT NULL,
    reply_text VARCHAR(2000),
    error_message VARCHAR(1000),
    duplicate_of_id BIGINT,
    received_at DATETIME(6) NOT NULL,
    processed_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE transcripts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    inbound_message_id BIGINT NOT NULL UNIQUE,
    text LONGTEXT NOT NULL,
    language VARCHAR(20) NOT NULL,
    confidence DOUBLE NOT NULL,
    engine VARCHAR(40) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_transcripts_message FOREIGN KEY (inbound_message_id)
        REFERENCES inbound_messages(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE pending_confirmations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    token VARCHAR(64) NOT NULL UNIQUE,
    inbound_message_id BIGINT NOT NULL,
    contact_id BIGINT,
    intent_json LONGTEXT,
    contact_candidates LONGTEXT,
    proposed_contact_name VARCHAR(160),
    proposed_amount DECIMAL(19, 2),
    proposed_direction VARCHAR(20),
    proposed_category VARCHAR(80),
    note VARCHAR(1000),
    reason VARCHAR(2000) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6),
    resolved_by VARCHAR(120),
    resulting_entry_id BIGINT,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_confirmations_message FOREIGN KEY (inbound_message_id)
        REFERENCES inbound_messages(id),
    CONSTRAINT fk_confirmations_contact FOREIGN KEY (contact_id)
        REFERENCES contacts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE ledger_entries (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    contact_id BIGINT,
    inbound_message_id BIGINT,
    confirmation_id BIGINT,
    amount DECIMAL(19, 2) NOT NULL,
    direction VARCHAR(20) NOT NULL,
    entry_type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    category VARCHAR(80),
    narration VARCHAR(1000),
    reverses_entry_id BIGINT UNIQUE,
    reversed_by_entry_id BIGINT,
    occurred_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(120) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_ledger_contact FOREIGN KEY (contact_id) REFERENCES contacts(id),
    CONSTRAINT fk_ledger_message FOREIGN KEY (inbound_message_id) REFERENCES inbound_messages(id),
    CONSTRAINT fk_ledger_confirmation FOREIGN KEY (confirmation_id) REFERENCES pending_confirmations(id),
    CONSTRAINT fk_ledger_reverses FOREIGN KEY (reverses_entry_id) REFERENCES ledger_entries(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE audit_events (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    entity_type VARCHAR(40) NOT NULL,
    entity_id BIGINT NOT NULL,
    action VARCHAR(80) NOT NULL,
    actor VARCHAR(120) NOT NULL,
    details LONGTEXT,
    created_at DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_contacts_name ON contacts(name);
CREATE INDEX idx_inbound_messages_received ON inbound_messages(received_at);
CREATE INDEX idx_inbound_messages_status ON inbound_messages(status);
CREATE INDEX idx_pending_confirmations_status ON pending_confirmations(status);
CREATE INDEX idx_pending_confirmations_message ON pending_confirmations(inbound_message_id);
CREATE INDEX idx_ledger_entries_contact ON ledger_entries(contact_id);
CREATE INDEX idx_ledger_entries_message ON ledger_entries(inbound_message_id);
CREATE INDEX idx_ledger_entries_occurred ON ledger_entries(occurred_at);
CREATE INDEX idx_audit_events_entity ON audit_events(entity_type, entity_id);
CREATE INDEX idx_audit_events_created ON audit_events(created_at);
