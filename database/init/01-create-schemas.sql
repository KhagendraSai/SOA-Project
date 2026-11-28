-- =============================================================================
-- EduPulse Academy (PS031) - schema per service
-- Every microservice owns exactly one schema inside edupulse_db and only ever
-- connects to its own schema (database-per-service pattern on one PostgreSQL
-- instance). Tables are created / updated by Hibernate (ddl-auto=update).
--
-- Local:  psql -h localhost -p 5433 -U postgres -d edupulse_db -f database/init/01-create-schemas.sql
-- Docker: executed automatically from /docker-entrypoint-initdb.d on first start.
-- (Hibernate also creates missing schemas thanks to hbm2ddl.create_namespaces=true,
--  so this script is a safety net and documents the layout.)
-- =============================================================================
CREATE SCHEMA IF NOT EXISTS auth_schema;        -- auth-service       : users
CREATE SCHEMA IF NOT EXISTS student_schema;     -- student-service    : students
CREATE SCHEMA IF NOT EXISTS attendance_schema;  -- attendance-service : attendance
CREATE SCHEMA IF NOT EXISTS result_schema;      -- result-service     : results

COMMENT ON SCHEMA auth_schema       IS 'Owned by auth-service (users and BCrypt password hashes)';
COMMENT ON SCHEMA student_schema    IS 'Owned by student-service (student master data)';
COMMENT ON SCHEMA attendance_schema IS 'Owned by attendance-service (attendance records)';
COMMENT ON SCHEMA result_schema     IS 'Owned by result-service (academic results)';
