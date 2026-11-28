package com.school.auth.entity;

/**
 * Roles supported by EduPulse Academy.
 * ADMIN   - full access to students, attendance, results and user management.
 * FACULTY - read students, create/update attendance and results, read academic records.
 */
public enum Role {
    ADMIN,
    FACULTY
}
