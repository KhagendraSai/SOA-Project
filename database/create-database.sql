-- =============================================================================
-- EduPulse Academy (PS031) - LOCAL setup, step 1
-- Creates the edupulse_db database on the local PostgreSQL (port 5433).
-- Run with:
--   psql -h localhost -p 5433 -U postgres -f database/create-database.sql
-- (Docker Compose does this automatically through POSTGRES_DB.)
-- =============================================================================
SELECT 'CREATE DATABASE edupulse_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'edupulse_db')\gexec
