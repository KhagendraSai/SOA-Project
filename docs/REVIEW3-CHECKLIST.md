# Review 3 – Level 5 Cloud Deployment Checklist

Tick each item only after you have actually seen it working.

## A. Evidence checklist

| # | Requirement | How to show it | ✔ |
|---|---|---|---|
| 1 | Docker containerisation | 6 `Dockerfile`s (multi-stage) + `docker-compose.yml` + `docker-compose.prod.yml`; `[EC2] dc ps` shows 7 containers **healthy** | ☐ |
| 2 | Terraform IaC | `terraform/` files; `[TF] terraform output`; `terraform state list` (15 resources) | ☐ |
| 3 | Infrastructure in AWS console | VPC, public subnet, IGW, route table, security group, EC2 *Running 3/3*, Elastic IP | ☐ |
| 4 | Only gateway public | Security group inbound: 8080 + 22 (/32) only; `verify.sh` section 5 | ☐ |
| 5 | PostgreSQL connectivity | `verify.sh` section 2: schemas/tables; data survives `dc restart` | ☐ |
| 6 | Eureka registration | SSH tunnel → http://localhost:8761 shows 5 services UP | ☐ |
| 7 | API Gateway routing | Every Postman request uses `{{baseUrl}}` = `http://<EIP>:8080` | ☐ |
| 8 | JWT authentication | Login returns token; no token → 401; invalid token → 401 | ☐ |
| 9 | Role-based authorization | FACULTY delete student → 403 | ☐ |
| 10 | Business APIs | Student / Attendance / Result CRUD, percentage, transcript, dashboard → 2xx | ☐ |
| 11 | Inter-service communication | Attendance for nonexistent roll → 404 (attendance → student via Feign); dashboard combines 3 services | ☐ |
| 12 | Public deployment URL | `http://<EIP>:8080/actuator/health` → `{"status":"UP"}` from phone/another network | ☐ |
| 13 | Postman run | Collection Runner summary, all tests passed (screenshot) | ☐ |

## B. Demo sequence (≈ 10 minutes)

**Before the review (30 min earlier):** start the instance, SSH in, `bash deploy/verify.sh` → all PASS;
open the Eureka SSH tunnel; log in to the AWS console; open Postman with the AWS environment.

1. **Architecture (1 min)** – show `docs/AWS-ARCHITECTURE.md` diagram; explain request flow.
2. **Infrastructure as Code (2 min)** – open `terraform/network.tf`, `security_groups.tf`, `ec2.tf`;
   run `terraform plan` → *"No changes. Your infrastructure matches the configuration."*; `terraform output`.
3. **AWS console (1.5 min)** – VPC → subnet → route table (0.0.0.0/0 → igw) → EC2 instance (Running, Elastic IP)
   → security group inbound rules (only 8080 and 22/32).
4. **Docker on EC2 (1.5 min)** – `dc ps` (7 healthy), `docker images | grep edupulse`, `docker volume ls`,
   `dc logs --tail=20 api-gateway`.
5. **Eureka (0.5 min)** – http://localhost:8761 via tunnel → 5 instances UP.
6. **Postman through the public URL (3 min)** – Login Admin (show JWT) → Create Student → Mark Attendance →
   Attendance Percentage → Add Result → Transcript → Dashboard → Missing token (401) → Invalid token (401) →
   Faculty delete (403) → Nonexistent student attendance (404, Feign).
7. **Persistence (0.5 min)** – `dc restart student-service`, then GET the student again → still there.

## C. Backup evidence
Take screenshots of: `terraform apply` output, AWS console resources, `dc ps`, Eureka dashboard,
Postman runner summary, `/actuator/health` in a browser. If the network fails during the review, show these.
