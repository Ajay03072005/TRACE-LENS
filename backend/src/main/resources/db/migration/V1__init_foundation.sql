-- TraceLens Phase 0 Foundation Migration
-- Initializes baseline PostgreSQL extensions and schema metadata.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

COMMENT ON SCHEMA public IS 'TraceLens modular monolith baseline schema';
