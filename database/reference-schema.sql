-- =============================================================================
-- EduPulse Academy (PS031) - REFERENCE ONLY
-- The DDL Hibernate generates for the three business entities (plus the auth
-- users table). You do not need to run this: ddl-auto=update creates the tables.
-- It is useful for reviewing constraints or for creating the tables manually.
-- =============================================================================

CREATE TABLE IF NOT EXISTS auth_schema.users (
    id        BIGSERIAL    PRIMARY KEY,
    username  VARCHAR(50)  NOT NULL UNIQUE,
    email     VARCHAR(100) NOT NULL UNIQUE,
    password  VARCHAR(255) NOT NULL,            -- BCrypt hash, never plain text
    role      VARCHAR(20)  NOT NULL CHECK (role IN ('ADMIN', 'FACULTY')),
    enabled   BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS student_schema.students (
    student_id    BIGSERIAL    PRIMARY KEY,
    rollnumber    VARCHAR(20)  NOT NULL,
    name          VARCHAR(100) NOT NULL,
    year_of_study INTEGER      NOT NULL,
    branch        VARCHAR(100) NOT NULL,
    CONSTRAINT uk_students_rollnumber UNIQUE (rollnumber),
    CONSTRAINT ck_students_year_of_study CHECK (year_of_study BETWEEN 1 AND 4)
);

CREATE TABLE IF NOT EXISTS attendance_schema.attendance (
    attendance_id     BIGSERIAL    PRIMARY KEY,
    studentrollnumber VARCHAR(20)  NOT NULL,
    subject           VARCHAR(100) NOT NULL,
    attendance_date   DATE         NOT NULL,     -- entity field: date
    status            VARCHAR(10)  NOT NULL CHECK (status IN ('PRESENT', 'ABSENT')),
    CONSTRAINT uk_attendance_student_subject_date UNIQUE (studentrollnumber, subject, attendance_date)
);
CREATE INDEX IF NOT EXISTS idx_attendance_rollnumber ON attendance_schema.attendance (studentrollnumber);
CREATE INDEX IF NOT EXISTS idx_attendance_subject    ON attendance_schema.attendance (subject);
CREATE INDEX IF NOT EXISTS idx_attendance_date       ON attendance_schema.attendance (attendance_date);

CREATE TABLE IF NOT EXISTS result_schema.results (
    result_id         BIGSERIAL    PRIMARY KEY,
    studentrollnumber VARCHAR(20)  NOT NULL,
    subject           VARCHAR(100) NOT NULL,
    grade             VARCHAR(2)   NOT NULL CHECK (grade IN ('O', 'A+', 'A', 'B+', 'B', 'C', 'P', 'F')),
    academic_year     VARCHAR(9)   NOT NULL,
    semester          INTEGER      NOT NULL,
    CONSTRAINT uk_results_student_subject_year_semester UNIQUE (studentrollnumber, subject, academic_year, semester),
    CONSTRAINT ck_results_semester CHECK (semester BETWEEN 1 AND 8)
);
CREATE INDEX IF NOT EXISTS idx_results_rollnumber ON result_schema.results (studentrollnumber);
CREATE INDEX IF NOT EXISTS idx_results_subject    ON result_schema.results (subject);
