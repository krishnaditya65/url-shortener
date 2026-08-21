-- Keyspace: single-node dev topology (SimpleStrategy RF=1).
-- Production would use NetworkTopologyStrategy with RF>=3 per datacenter.
CREATE KEYSPACE IF NOT EXISTS url_shortener
    WITH replication = {'class': 'SimpleStrategy', 'replication_factor': 1};

-- Primary lookup table: short code -> URL mapping.
CREATE TABLE IF NOT EXISTS url_shortener.url_mappings (
    short_code          text PRIMARY KEY,
    long_url            text,
    custom_alias        text,
    created_at          timestamp,
    expires_at          timestamp,
    creator_ip_address  text,
    owner_account_id    text,
    visibility          text,
    status              text,
    last_accessed_at    timestamp
);

-- Reverse index for idempotent creation: long URL -> existing short code.
CREATE TABLE IF NOT EXISTS url_shortener.url_by_long_url (
    long_url   text PRIMARY KEY,
    short_code text
);

-- Tenant registry. The API key hash is the partition key so that request
-- authentication is a single primary-key read at any cluster size.
CREATE TABLE IF NOT EXISTS url_shortener.accounts (
    api_key_hash  text PRIMARY KEY,
    account_id    text,
    account_name  text,
    role          text,
    status        text,
    created_at    timestamp
);

-- Click counters. One row per (short code, day bucket); the reserved
-- 'ALL_TIME' bucket holds the lifetime total. Counter tables cannot mix
-- non-counter columns, hence a dedicated table.
CREATE TABLE IF NOT EXISTS url_shortener.click_counts_by_day (
    short_code text,
    day        text,
    clicks     counter,
    PRIMARY KEY (short_code, day)
);
