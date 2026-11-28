# EduPulse Academy – Student Information & Academic Performance Platform (PS031)

A Spring Boot 3 / Spring Cloud microservices backend for managing students, attendance and academic
results. It uses JWT security, Eureka service discovery, an API Gateway, OpenFeign with
LoadBalancer, PostgreSQL, Docker Compose and a complete Postman suite.

| | |
|---|---|
| Java | 21 |
| Spring Boot | 3.3.4 |
| Spring Cloud | 2023.0.3 (Gateway, Netflix Eureka, OpenFeign, LoadBalancer) |
| Database | PostgreSQL 16 on **localhost:5433**, user `postgres`, password `root`, database `edupulse_db` |
| Security | JWT (HS256, jjwt 0.12.6), BCrypt, roles `ADMIN` / `FACULTY` |
| Tests | JUnit 5, Mockito, AssertJ, Spring Boot Test, MockMvc / WebTestClient, H2 (171 test methods) |

Contents: [Architecture](#1-architecture) · [Run locally](#2-run-locally-without-docker) ·
[Run with Docker](#3-run-with-docker-compose) · [Postman](#4-testing-with-postman) ·
[Automated tests](#5-automated-tests) · [Configuration](#6-configuration) · [AWS](#7-aws-deployment-docker--terraform--ec2) ·
[What changed](#8-what-was-changed-from-the-original-project) · [Verification status](#9-verification-status) ·
[Troubleshooting](#10-troubleshooting)

Full endpoint reference: **[API Endpoints for SOA Project.md](API%20Endpoints%20for%20SOA%20Project.md)**

---

## 1. Architecture

```mermaid
flowchart LR
    C[Postman / Web client] -->|":8080 /api/**"| GW[API Gateway<br/>JWT filter · CORS · routing]
    GW -->|lb://AUTH-SERVICE| AUTH[Auth Service :8083]
    GW -->|lb://STUDENT-SERVICE| ST[Student Service :8081]
    GW -->|lb://ATTENDANCE-SERVICE| AT[Attendance Service :8082]
    GW -->|"lb://RESULT-SERVICE<br/>/api/results + /api/dashboard"| RS[Result Service :8084]
    AT -->|"OpenFeign: verify roll number"| ST
    RS -->|"OpenFeign: verify roll number / profile"| ST
    RS -->|"OpenFeign: attendance summary (dashboard)"| AT
    AUTH --- E[(Eureka :8761)]
    ST --- E
    AT --- E
    RS --- E
    GW --- E
    AUTH --> DB[(PostgreSQL :5433<br/>edupulse_db)]
    ST --> DB
    AT --> DB
    RS --> DB
```

| Service | Port | Eureka name | Responsibility | DB schema |
|---|---|---|---|---|
| eureka-server | 8761 | – | Service registry and discovery (10 s heartbeat, 30 s lease expiry, 15 s eviction) | – |
| api-gateway | 8080 | API-GATEWAY | The single public entry point. Validates JWTs, routes through `lb://`, handles CORS, and returns JSON 404/503/504 | – |
| auth-service | 8083 | AUTH-SERVICE | Registration, login, BCrypt, JWT issuing, user management | `auth_schema` |
| student-service | 8081 | STUDENT-SERVICE | Student CRUD (`studentId, rollnumber, name, yearOfStudy, branch`) | `student_schema` |
| attendance-service | 8082 | ATTENDANCE-SERVICE | Attendance CRUD, percentage and statistics | `attendance_schema` |
| result-service | 8084 | RESULT-SERVICE | Result CRUD, transcript (SGPA/CGPA) and the **Academic Performance Dashboard** | `result_schema` |

**Inter-service communication.** All calls use Eureka service IDs through Spring Cloud OpenFeign and Spring Cloud LoadBalancer. No URLs are hard-coded.

* Attendance → Student: verifies the roll number before attendance is marked, updated or summarised.
* Result → Student: verifies the roll number, and checks `semester ≤ 2 × yearOfStudy`.
* Result → Attendance: the dashboard fetches the attendance summary.

The call graph is acyclic: Result → Attendance → Student, and Result → Student. The caller's JWT is forwarded on every Feign call, so each downstream service authorises the original user.

Failures are mapped consistently:

| Failure | Response |
|---|---|
| Student not found | 404 |
| Service down, no instance, timeout (3 s connect / 5 s read), 5xx or invalid response | 503 |
| Attendance unavailable while building the dashboard | 200 with `attendance: null` and a warning |

**Security design (defence in depth).**
1. **Gateway:** every route runs `JwtGatewayFilter`. Only `POST /api/auth/login` and `/api/auth/register` are public. Missing, malformed, tampered, wrongly signed or expired tokens get a 401 before any service is reached. The filter also overwrites the `X-Authenticated-User` and `X-Authenticated-Role` headers so they can't be spoofed.
2. **Services:** each business service is an OAuth2 resource server that validates the same HS256 token again (signature and expiry). It enforces roles with `@PreAuthorize`. Calling a service port directly therefore still needs a valid token.
3. In Docker, only the gateway (8080), Eureka (8761) and PostgreSQL (5433) are published. The business services can't be reached from the host.

| Capability | ADMIN | FACULTY |
|---|---|---|
| Students: create / update / delete | ✔ | ✘ |
| Students: view | ✔ | ✔ |
| Attendance: mark / update / view / statistics | ✔ | ✔ |
| Attendance: delete | ✔ | ✘ |
| Results: add / update / view / transcript | ✔ | ✔ |
| Results: delete | ✔ | ✘ |
| Dashboard | ✔ | ✔ |
| Users: list / view / delete, create additional ADMINs | ✔ | ✘ |

**Database design.** There is one PostgreSQL instance and one database (`edupulse_db`). Each service owns its own schema and can only see its own tables. Services never share tables; they only share data through REST.

| Table | Constraints |
|---|---|
| `students` | Unique on `rollnumber`; `year_of_study` checked to be 1–4 |
| `attendance` | Unique on (`studentrollnumber`, `subject`, `attendance_date`) |
| `results` | Unique on (`studentrollnumber`, `subject`, `academic_year`, `semester`); `semester` checked to be 1–8 |

`database/reference-schema.sql` shows the exact DDL. The constraints are enforced in three places:
* Bean Validation, which returns 400
* Duplicate checks in the service layer, which return 409
* Database constraints, which also return 409 if two requests race

---

## 2. Run locally (without Docker)

### Prerequisites
* JDK 21. Maven 3.9+ is optional because the Maven wrapper `./mvnw` is included.
* PostgreSQL running on **port 5433** with user `postgres` and password `root`.

### Step 1 – create the database (once)
```bash
psql -h localhost -p 5433 -U postgres -f database/create-database.sql
psql -h localhost -p 5433 -U postgres -d edupulse_db -f database/init/01-create-schemas.sql
```
On Windows, run the same commands from *SQL Shell (psql)*, or create `edupulse_db` in pgAdmin. Hibernate
creates missing schemas and all tables automatically (`ddl-auto=update`, `create_namespaces=true`).

### Step 2 – build everything (and run the tests)
```bash
./mvnw clean verify            # Windows: mvnw.cmd clean verify
# faster, without tests:
./mvnw clean package -DskipTests
```

### Step 3 – start the services **in this order**
Use one terminal per service and wait until each one has started:

| # | Service | Command |
|---|---|---|
| 1 | Eureka | `java -jar eureka-server/target/school-eureka-server-0.0.1-SNAPSHOT.jar` → open http://localhost:8761 |
| 2 | Auth | `java -jar auth-service/target/auth-service-0.0.1-SNAPSHOT.jar` |
| 3 | Student | `java -jar student-service/target/student-service-0.0.1-SNAPSHOT.jar` |
| 4 | Attendance | `java -jar attendance-service/target/attendance-service-0.0.1-SNAPSHOT.jar` |
| 5 | Result | `java -jar result-service/target/result-service-0.0.1-SNAPSHOT.jar` |
| 6 | Gateway | `java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar` |

You can also run `./mvnw -pl <module> spring-boot:run`, or run each `*Application` class from the IDE.
Wait about 30 seconds after the gateway starts, so it can fetch the registry. Then check that the Eureka
dashboard lists **API-GATEWAY, AUTH-SERVICE, STUDENT-SERVICE, ATTENDANCE-SERVICE and RESULT-SERVICE**.

### Step 4 – smoke test with curl
```bash
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"username":"admin","email":"admin@edupulse.edu","password":"Admin@12345","role":"ADMIN"}'
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"Admin@12345"}' | sed -E 's/.*"token":"([^"]+)".*/\1/')
curl -s -X POST localhost:8080/api/students -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"rollnumber":"21CS001","name":"Ananya Sharma","yearOfStudy":2,"branch":"CSE"}'
curl -s localhost:8080/api/dashboard/student/21CS001 -H "Authorization: Bearer $TOKEN"
```

---

## 3. Run with Docker Compose

```bash
cp .env.example .env        # optional: change JWT_SECRET / passwords
docker compose up -d --build
docker compose ps           # wait until every container is "healthy" (about 2-3 minutes on first build)
```
* The containers start in this order, using health checks: postgres → eureka → auth/student → attendance → result → gateway.
* PostgreSQL is published on host **5433** (inside the network it is `postgres:5432`). The data is kept in the volume `edupulse-postgres-data`, and `database/init/*.sql` runs on first start.
* Services use the `docker` Spring profile (`application-docker.properties`) and Docker service names (`postgres`, `eureka-server`), never `localhost`.
* Logs: `docker compose logs -f api-gateway`. Stop: `docker compose down`. Stop and wipe the data: `docker compose down -v`.
* Gateway: http://localhost:8080 · Eureka: http://localhost:8761

If PostgreSQL is already running locally on 5433, stop it first or change the host port in `docker-compose.yml`.

---

## 4. Testing with Postman

1. Import `postman/EduPulse-PS031.postman_collection.json` and `postman/EduPulse-Local.postman_environment.json`.
2. Select the environment **"EduPulse Local (Gateway :8080)"**.
3. Run the whole collection with the **Collection Runner**, or send the requests one by one in folder order:

| Folder | Covers |
|---|---|
| 00 Health & Discovery | Gateway health and Eureka registrations |
| 01 Authentication | Register Admin/Faculty, Login Admin/Faculty (tokens are saved automatically), invalid credentials, invalid JWT, expired JWT |
| 02 Student Service | Create, get all/by id/by roll, search, update, delete, duplicate roll number (409), invalid year (400), 403 for faculty |
| 03 Attendance Service | PRESENT/ABSENT, all/by id/roll/subject/date, update, delete, percentage (expects 75%), summary, statistics, duplicate (409), nonexistent student (404) |
| 04 Result Service | Add, all/by id/roll/subject/year/semester, update, delete, transcript (expects CGPA 8.67), duplicate (409), nonexistent student (404), invalid grade/semester/year (400) |
| 05 Academic Dashboard | Full dashboard, attendance summary, subject-wise performance, nonexistent student |
| 06 Security Testing | No token, invalid, tampered or expired token (401), valid ADMIN/FACULTY (200), role restrictions (403), unknown route (404) |

* Every request has test scripts that check the status code and key fields (84 requests).
* The collection creates a **random roll number per run**, so it can be re-run without clean-up. The "Register" requests return 409 on later runs, which is accepted.
* Environment variables: `baseUrl`, `adminToken`, `facultyToken`, `studentId`, `studentRollNumber`, `attendanceId`, `resultId` (plus temporary ids, `date1`/`date2` and `expiredToken`).
* `expiredToken` is a genuine HS256 token signed with the **default** dev secret that expired on 2025-01-01. If you change `JWT_SECRET`, that request still returns 401, but with "Invalid JWT token".
* The `/api/students` and `/api/results` requests include example responses (Postman "Examples").

---

## 5. Automated tests

```bash
./mvnw clean verify                     # all modules
./mvnw -pl attendance-service test      # one module
```
No running PostgreSQL, Eureka or other service is needed. Tests use **H2** in PostgreSQL mode. The
inter-service tests start a small in-process HTTP stub that is registered under the real Eureka service ID,
so the real OpenFeign → LoadBalancer path is exercised.

| Requirement | Test class(es) |
|---|---|
| 1 Student CRUD | `StudentServiceTest`, `StudentCrudIntegrationTest`, `StudentControllerTest`, `StudentRepositoryTest` |
| 2 Attendance creation & validation | `AttendanceServiceTest`, `AttendanceControllerTest` |
| 3 Attendance duplicate prevention | `AttendanceServiceTest`, `AttendanceRepositoryTest` (DB constraint), `StudentServiceCommunicationTest` |
| 4 Attendance percentage | `AttendanceServiceTest` (`percentageFormula`, `studentPercentage…`, summary, subject statistics) |
| 5 Result creation & validation | `ResultServiceTest`, `ResultControllerTest`, `AcademicCalculatorTest` |
| 6 Result duplicate prevention | `ResultServiceTest`, `ResultRepositoryTest`, `DashboardCommunicationTest` |
| 7 JWT generation | `JwtServiceTest`, `AuthServiceTest` |
| 8 JWT validation | `JwtServiceTest`, `AuthControllerTest`, `*ControllerTest` (real Nimbus decoder), `GatewayRoutingTest` |
| 9 Expired tokens | `JwtServiceTest`, `AuthControllerTest`, `StudentControllerTest`, `AttendanceControllerTest`, `GatewayRoutingTest` |
| 10 Role-based authorisation | `AuthControllerTest`, `AuthIntegrationTest`, all `*ControllerTest` (403 cases) |
| 11 Gateway routing | `GatewayRoutingTest` (route table, forwarding, public paths, 404, 503, CORS, header spoofing) |
| 12 Inter-service communication | `StudentServiceCommunicationTest`, `DashboardCommunicationTest`, `StudentVerificationServiceTest`, `DashboardServiceTest` |
| 13 Invalid/missing roll numbers | `StudentVerificationServiceTest`, `*ServiceTest`, communication tests (404) |
| 14 Negative API cases | 400/401/403/404/409/503 cases in every controller test |

Test count: Eureka 2 · Gateway 15 · Auth 29 · Student 36 · Attendance 42 · Result 47 = **171**.

---

## 6. Configuration

Every setting has a local default and can be overridden with an environment variable:

| Variable | Default | Used by |
|---|---|---|
| `DB_HOST` / `DB_PORT` / `DB_NAME` | `localhost` / `5433` / `edupulse_db` | auth, student, attendance, result |
| `DB_USERNAME` / `DB_PASSWORD` | `postgres` / `root` | " |
| `DB_SCHEMA` | `auth_schema`, `student_schema`, … | " |
| `EUREKA_SERVER_URL` | `http://localhost:8761/eureka/` | all clients |
| `JWT_SECRET` | `EduPulseAcademy-PS031-Local-Dev-JWT-Secret-Key-2026` (≥ 32 chars) | auth, gateway, all business services – **must be identical** |
| `JWT_EXPIRATION_MS` | `86400000` (24 h) | auth |
| `CORS_ALLOWED_ORIGINS` | `*` | gateway |
| `SERVER_PORT` | the service's port | all |

The resulting connection string is exactly
`spring.datasource.url=jdbc:postgresql://localhost:5433/edupulse_db` with `postgres` / `root`,
`ddl-auto=update` and `show-sql=true`. In production, set a strong `JWT_SECRET` and DB password and
restrict `CORS_ALLOWED_ORIGINS`.

---

## 7. AWS deployment (Docker + Terraform + EC2)

Production runs on **one EC2 instance (Amazon Linux 2023) in a custom VPC**, provisioned by Terraform, with
all seven containers started by Docker Compose. Only the API Gateway is public:
**`http://<ELASTIC_IP>:8080`**.

| File / folder | Purpose |
|---|---|
| [terraform/](terraform/) | VPC, public subnet, internet gateway, route table, security group, IAM role, key pair, EC2, Elastic IP |
| [docker-compose.prod.yml](docker-compose.prod.yml) | Production override: required secrets, memory limits, Postgres/Eureka bound to 127.0.0.1 |
| [.env.prod.example](.env.prod.example) | Production variables template (no real secrets) |
| [deploy/](deploy/) | `generate-env.sh`, `deploy.sh`, `verify.sh` (run on EC2); `windows/check-tools.ps1` (run on your PC) |
| [postman/EduPulse-AWS.postman_environment.json](postman/EduPulse-AWS.postman_environment.json) | Postman environment for the public URL |
| [docs/AWS-ARCHITECTURE.md](docs/AWS-ARCHITECTURE.md) | Architecture diagram, request flow, design decisions |
| [docs/DEPLOYMENT-GUIDE.md](docs/DEPLOYMENT-GUIDE.md) | Step-by-step deployment and troubleshooting |
| [docs/REVIEW3-CHECKLIST.md](docs/REVIEW3-CHECKLIST.md) | Verification checklist and demo sequence |

```powershell
# your PC
cd terraform; Copy-Item terraform.tfvars.example terraform.tfvars   # set admin_cidr, instance_type
terraform init; terraform validate; terraform plan; terraform apply
terraform output api_gateway_url
```
```bash
# on EC2
git clone https://github.com/KhagendraSai/SOA-Project.git /opt/edupulse/app && cd /opt/edupulse/app
bash deploy/generate-env.sh && bash deploy/deploy.sh && bash deploy/verify.sh
```

---

## 8. What was changed from the original project

Package names (`com.school.*`), service names, ports and the overall architecture are preserved.

| Area | Before | After |
|---|---|---|
| Entities | Student had 13 fields (className, section, guardian…); Attendance used `studentId` and String date/status with LATE/HALF_DAY; Result had marks/maxMarks/examType/remarks | Exactly the PS031 fields: `Student(studentId, rollnumber, name, yearOfStudy, branch)`, `Attendance(attendanceId, studentrollnumber, subject, date: LocalDate, status: enum)`, `Result(resultId, studentrollnumber, subject, grade, academicYear, semester: Integer)` |
| Roles | TEACHER / STUDENT | ADMIN / FACULTY with the required permission matrix |
| Auth | Returned the `User` entity including the password hash; `/users` was public; any role could be registered | DTOs only, `/users` is ADMIN-only, admin bootstrap rule, `/me`, 401 on bad credentials |
| JWT | jjwt picked HS384 from the key length; services had mismatched HS384/HmacSHA256 key specs | Explicit HS256 everywhere, shared `JWT_SECRET`, distinct messages for missing, invalid and expired tokens |
| Gateway | Plain 401 without a body; no CORS; no handling for unavailable services | JSON errors, CORS, 404/503/504 handling, timeouts, header-spoofing protection, dashboard route |
| Feign | Looked students up by numeric id; any failure became "not found" | Looks up by roll number; 404 → 404, outage/timeout → 503; JWT propagated; timeouts configured |
| Errors | `RuntimeException` messages were string-matched; stack-trace text could leak | Custom exceptions plus one `ApiError` format with 400/401/403/404/409/500/503 |
| Database | Password `Kada@123`, four separate DBs | Password `root`, `edupulse_db` on 5433 with a schema per service, plus init scripts |
| New | – | Dashboard, transcript (SGPA/CGPA), attendance statistics, 171 tests, Dockerfiles, Compose, Terraform, Postman suite, root aggregator `pom.xml` |
| Removed | `attendance-service/bin/` (stale Eclipse output) | – |

---

## 9. Verification status

The project was prepared in a sandbox **without access to Maven Central**, so the Spring dependencies
could not be downloaded. These checks **were** done:

| Check | Result |
|---|---|
| Java syntax of all 129 source and test files (javac parser) | ✔ 0 errors |
| Cross-references between project classes (javac without libraries: every unresolved symbol is a library type) | ✔ |
| SQL scripts run against a real PostgreSQL 16 on port 5433, including the unique/check constraints | ✔ |
| `docker compose config` | ✔ valid |
| Postman collection/environment JSON, and the JavaScript syntax of all 87 test scripts (Node) | ✔ |
| Expired-JWT fixture signature/expiry checked with PyJWT | ✔ |

These checks **could not** be run here and must be run on your machine:
1. `./mvnw clean verify`, which compiles against the real libraries and runs the 171 tests
2. Start the services (section 2 or 3) and confirm the five registrations on http://localhost:8761
3. Run the Postman collection end to end through the gateway
4. `docker compose up -d --build` and `docker compose ps`, then check that every container is healthy

If a test or compile step fails on your machine, the message will point to the exact class. Every class
follows the standard Spring Boot 3.3 / Spring Cloud 2023.0 APIs.

---

## 10. Troubleshooting

| Symptom | Fix |
|---|---|
| `Connection refused localhost:5433` | PostgreSQL is not running on 5433. Check `postgresql.conf` (`port = 5433`) or use Docker |
| `database "edupulse_db" does not exist` | Run step 1 of section 2 |
| Gateway returns **503** right after start-up | The service has not registered yet. Wait 10–30 s and check Eureka |
| **401 "Invalid JWT token"** with a fresh token | `JWT_SECRET` differs between auth-service and gateway/services |
| Attendance **400** "future date" just after midnight | Services use the JVM time zone. Docker sets `TZ=Asia/Kolkata` |
| 409 on "Register Admin" | That user already exists. Simply run "Login Admin" |
