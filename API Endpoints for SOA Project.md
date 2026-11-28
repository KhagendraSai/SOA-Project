# EduPulse Academy (PS031) – API Endpoints

All endpoints are called through the **API Gateway**: `http://localhost:8080` (`{{baseUrl}}` in Postman).
Business services are not meant to be called directly. Even if you do, they still require a valid JWT.

* Auth header for protected endpoints: `Authorization: Bearer <token from /api/auth/login>`
* Dates use `yyyy-MM-dd`. Roll numbers are case-insensitive and stored in upper case (`21cs001` → `21CS001`).
* Every error uses the same JSON body:

```json
{
  "timestamp": "2026-11-28T21:30:00.123",
  "status": 409,
  "error": "Conflict",
  "message": "Student with roll number 21CS001 already exists",
  "path": "/api/students",
  "validationErrors": { "field": "message" }
}
```
`validationErrors` is present only for 400 validation failures.

| Status | Meaning |
|---|---|
| 200 | OK |
| 201 | Created (plus a `Location` header) |
| 400 | Validation failed / malformed JSON / invalid parameter |
| 401 | Missing, invalid, tampered or expired JWT; wrong login |
| 403 | Authenticated, but the role is not allowed |
| 404 | Resource or route not found (also unknown student roll number) |
| 409 | Duplicate resource (roll number, attendance slot, result) |
| 500 | Unexpected error (no stack trace is exposed) |
| 503 | A dependent service is down or has no running instance |
| 504 | A downstream service timed out (gateway) |

---

## 1. Auth Service – `/api/auth/**` (AUTH-SERVICE, port 8083)

| Method | Path | Access | Description | Success |
|---|---|---|---|---|
| POST | `/api/auth/register` | Public* | Register an ADMIN or FACULTY user | 201 |
| POST | `/api/auth/login` | Public | Log in and receive a JWT | 200 |
| GET | `/api/auth/me` | Any authenticated user | The current user | 200 |
| GET | `/api/auth/users` | ADMIN | List users (never returns passwords) | 200 |
| GET | `/api/auth/users/{id}` | ADMIN | Get one user | 200 |
| DELETE | `/api/auth/users/{id}` | ADMIN | Delete a user (not yourself) | 200 |

\* The **first** ADMIN can register without a token. After that, creating another ADMIN requires an ADMIN token (otherwise 403). FACULTY accounts can always self-register.

**Register** – `POST /api/auth/register`
```json
{ "username": "admin", "email": "admin@edupulse.edu", "password": "Admin@12345", "role": "ADMIN" }
```
Response `201`:
```json
{ "id": 1, "username": "admin", "email": "admin@edupulse.edu", "role": "ADMIN", "enabled": true }
```
Rules: username 3–50 characters `[A-Za-z0-9._-]`, valid email, password 8–100 characters, role `ADMIN|FACULTY`.
Duplicate username or email → 409.

**Login** – `POST /api/auth/login`
```json
{ "username": "admin", "password": "Admin@12345" }
```
Response `200`:
```json
{ "token": "eyJhbGciOiJIUzI1NiJ9...", "tokenType": "Bearer", "expiresIn": 86400, "username": "admin", "role": "ADMIN" }
```
Wrong credentials → 401 `Invalid username or password`.

JWT: HS256. Claims: `sub` (username), `role` (ADMIN | FACULTY), `iss` = `edupulse-auth-service`, `iat`, `exp`.

---

## 2. Student Service – `/api/students/**` (STUDENT-SERVICE, port 8081)

Entity: `studentId` (PK, auto), `rollnumber` (unique, required), `name`, `yearOfStudy` (1–4), `branch`.

| Method | Path | ADMIN | FACULTY | Success |
|---|---|---|---|---|
| POST | `/api/students` | ✔ | ✘ 403 | 201 |
| GET | `/api/students` | ✔ | ✔ | 200 |
| GET | `/api/students/{id}` | ✔ | ✔ | 200 |
| GET | `/api/students/roll/{rollnumber}` | ✔ | ✔ | 200 (also used by other services) |
| GET | `/api/students/search?name=ana` | ✔ | ✔ | 200 |
| GET | `/api/students/branch/{branch}` | ✔ | ✔ | 200 |
| GET | `/api/students/year/{yearOfStudy}` | ✔ | ✔ | 200 |
| PUT | `/api/students/{id}` | ✔ | ✘ 403 | 200 |
| DELETE | `/api/students/{id}` | ✔ | ✘ 403 | 200 |

Request body (POST/PUT):
```json
{ "rollnumber": "21CS001", "name": "Ananya Sharma", "yearOfStudy": 2, "branch": "Computer Science and Engineering" }
```
Response:
```json
{ "studentId": 1, "rollnumber": "21CS001", "name": "Ananya Sharma", "yearOfStudy": 2, "branch": "Computer Science and Engineering" }
```
Errors: duplicate roll number → 409; `yearOfStudy` not 1–4 → 400 (`"Year of study must be 1, 2, 3 or 4"`); unknown id or roll number → 404.

---

## 3. Attendance Service – `/api/attendance/**` (ATTENDANCE-SERVICE, port 8082)

Entity: `attendanceId` (PK, auto), `studentrollnumber`, `subject`, `date` (LocalDate), `status` (enum `PRESENT|ABSENT`).
Unique per (student, subject, date). The student is verified in the Student Service (OpenFeign + Eureka + LoadBalancer) before saving.

| Method | Path | ADMIN | FACULTY | Description |
|---|---|---|---|---|
| POST | `/api/attendance` | ✔ | ✔ | Mark attendance (201) |
| GET | `/api/attendance` | ✔ | ✔ | All records |
| GET | `/api/attendance/{id}` | ✔ | ✔ | By id |
| GET | `/api/attendance/student/{rollnumber}` | ✔ | ✔ | By roll number |
| GET | `/api/attendance/subject/{subject}` | ✔ | ✔ | By subject (case-insensitive) |
| GET | `/api/attendance/date/{yyyy-MM-dd}` | ✔ | ✔ | By date |
| PUT | `/api/attendance/{id}` | ✔ | ✔ | Update |
| DELETE | `/api/attendance/{id}` | ✔ | ✘ 403 | Delete |
| GET | `/api/attendance/student/{rollnumber}/percentage` | ✔ | ✔ | Attendance percentage |
| GET | `/api/attendance/student/{rollnumber}/summary` | ✔ | ✔ | Overall + subject-wise for one student |
| GET | `/api/attendance/statistics/subjects[?rollnumber=]` | ✔ | ✔ | Subject-wise statistics (all students or one student) |
| GET | `/api/attendance/subject/{subject}/statistics` | ✔ | ✔ | One subject with a student-wise breakdown |

Request body:
```json
{ "studentrollnumber": "21CS001", "subject": "Data Structures", "date": "2026-11-25", "status": "PRESENT" }
```
`status` accepts `PRESENT`/`ABSENT` (case-insensitive). `date` cannot be in the future.

**Attendance Percentage = (Present Classes / Total Classes) × 100** (2 decimals; 0 when there are no classes)
```json
{ "studentrollnumber": "21CS001", "totalClasses": 4, "presentClasses": 3, "absentClasses": 1, "attendancePercentage": 75.0 }
```
Summary `attendanceStatus`: `SATISFACTORY` (≥ 75%), `SHORTAGE` (< 75%) or `NO_RECORDS`. The 75% threshold can be changed with `attendance.minimum-percentage`.

Errors: unknown roll number → 404; same student/subject/date again → 409; invalid status, missing fields or future date → 400; Student Service down → 503.

---

## 4. Result Service – `/api/results/**` (RESULT-SERVICE, port 8084)

Entity: `resultId` (PK, auto), `studentrollnumber`, `subject`, `grade`, `academicYear`, `semester` (Integer).
Unique per (student, subject, academic year, semester).

| Method | Path | ADMIN | FACULTY | Description |
|---|---|---|---|---|
| POST | `/api/results` | ✔ | ✔ | Add result (201) |
| GET | `/api/results` | ✔ | ✔ | All results |
| GET | `/api/results/{id}` | ✔ | ✔ | By id |
| GET | `/api/results/student/{rollnumber}` | ✔ | ✔ | Student-wise results |
| GET | `/api/results/subject/{subject}` | ✔ | ✔ | By subject |
| GET | `/api/results/academic-year/{YYYY-YYYY}` | ✔ | ✔ | By academic year |
| GET | `/api/results/semester/{1-8}` | ✔ | ✔ | By semester |
| PUT | `/api/results/{id}` | ✔ | ✔ | Update |
| DELETE | `/api/results/{id}` | ✔ | ✘ 403 | Delete |
| GET | `/api/results/student/{rollnumber}/transcript` | ✔ | ✔ | Academic transcript |

Request body:
```json
{ "studentrollnumber": "21CS001", "subject": "Data Structures", "grade": "A+", "academicYear": "2025-2026", "semester": 3 }
```
Validation:
* `grade` ∈ `O(10) A+(9) A(8) B+(7) B(6) C(5) P(4) F(0)` (case-insensitive)
* `academicYear` = `YYYY-YYYY`, with the second year = first year + 1
* `semester` 1–8 **and** ≤ 2 × the student's `yearOfStudy` (a 2nd-year student cannot have semester 5)

Transcript: semesters in chronological order with SGPA. CGPA is the average of grade points (equal credits). Classification: `FIRST CLASS WITH DISTINCTION` (≥ 8.5), `FIRST CLASS` (≥ 6.5), `SECOND CLASS` (≥ 5.5), `PASS CLASS`, or `PROMOTED WITH BACKLOGS` when any grade is F.

---

## 5. Academic Dashboard – `/api/dashboard/**` (served by RESULT-SERVICE)

| Method | Path | ADMIN | FACULTY | Description |
|---|---|---|---|---|
| GET | `/api/dashboard/student/{rollnumber}` | ✔ | ✔ | Complete dashboard |
| GET | `/api/dashboard/student/{rollnumber}/attendance` | ✔ | ✔ | Attendance summary |
| GET | `/api/dashboard/student/{rollnumber}/subjects` | ✔ | ✔ | Subject-wise attendance + grade |

The complete dashboard contains:
* `student`: profile from the Student Service
* `attendance`: total, present, absent, percentage, status and subject-wise attendance (from the Attendance Service)
* `academicRecords`: semester-wise grades with SGPA, academic year and semester
* `subjectPerformance`: for every subject, attendance and the latest grade side by side, with a remark
* `performanceSummary`: CGPA, academic standing, attendance status, passed/failed counts, backlog subjects, top subjects, `overallRating` (`EXCELLENT | GOOD | AVERAGE | AT_RISK | INSUFFICIENT_DATA`) and remarks
* `warnings`: non-fatal problems

Failure behaviour: unknown student → 404. Student Service down → 503. **Attendance Service down → 200 with `attendance: null` and a warning** (graceful degradation). `/attendance` alone returns 503 in that case.

---

## 6. Infrastructure

| URL | Description |
|---|---|
| `GET http://localhost:8080/` | Gateway liveness message |
| `GET http://localhost:8080/actuator/health` | Gateway health |
| `http://localhost:8761` | Eureka dashboard (all registered instances) |
| `GET http://localhost:8761/eureka/apps` (Accept: application/json) | Registry as JSON |
