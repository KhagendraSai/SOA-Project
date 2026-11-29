# EduPulse Academy (PS031) – Deployment Explanation & Review 3 Demo Guide

How the project is deployed on AWS, what every part does, how to demonstrate it, and answers to
likely questions.

| | |
|---|---|
| Public URL (API Gateway) | **http://65.2.52.61:8080** |
| Cloud | AWS, region ap-south-1 (Mumbai) |
| Infrastructure as Code | Terraform (15 resources) |
| Runtime | Docker + Docker Compose on one EC2 instance (Amazon Linux 2023, m7i-flex.large, 8 GB) |
| Verified | `mvn clean verify` 171 tests · `deploy/verify.sh` 17/17 · Postman 137/137 through the public URL |

Related documents: [AWS-ARCHITECTURE.md](AWS-ARCHITECTURE.md) ·
[DEPLOYMENT-GUIDE.md](DEPLOYMENT-GUIDE.md) · [REVIEW3-CHECKLIST.md](REVIEW3-CHECKLIST.md)

---

## 1. Opening summary (≈ 1 minute)

> "EduPulse Academy consists of six Spring Boot microservices and a PostgreSQL database. I deployed it on
> **AWS** using **Terraform** and **Docker**.
>
> Terraform creates the complete cloud infrastructure as code: a private network (VPC), a public subnet,
> an internet gateway, a firewall (security group), an EC2 server and a fixed public IP.
>
> On that server, every microservice runs in its own **Docker container**. **Docker Compose** starts all
> seven containers together on a private Docker network.
>
> Only the **API Gateway** is exposed to the internet at **http://65.2.52.61:8080**. Every request enters
> through the gateway, is checked for a valid JWT, and is routed to the correct service using **Eureka**
> service discovery. The other services and the database cannot be reached from outside."

---

## 2. The big picture

```
 Postman (anywhere on the internet)
        │  http://65.2.52.61:8080
        ▼
 ┌──────────────────────── AWS (Mumbai, ap-south-1) ────────────────────────┐
 │  Internet Gateway   ← door between the internet and my VPC                │
 │        │                                                                   │
 │  VPC 10.20.0.0/16   ← my own private network in AWS                        │
 │   └ Public subnet 10.20.1.0/24 (route table: internet traffic → IGW)       │
 │       └ Security Group  ← firewall: allow 8080 (everyone), 22 (only me)    │
 │           └ EC2 server (Amazon Linux 2023, 8 GB RAM) + Elastic IP          │
 │               └ Docker network "edupulse-net"                             │
 │                    api-gateway :8080  ← ONLY container published publicly  │
 │                    eureka-server :8761, auth :8083, student :8081,         │
 │                    attendance :8082, result :8084, postgres :5432          │
 │                    postgres data → Docker volume on the EBS disk           │
 └────────────────────────────────────────────────────────────────────────────┘
```

Three layers, each owned by one tool:

| Layer | Tool | Responsibility |
|---|---|---|
| 1. Cloud infrastructure | **Terraform** | Creates the network, firewall, server and IP in AWS |
| 2. Server preparation | **EC2 user data script** | On first boot installs Docker, Docker Compose, Buildx, Git; creates swap |
| 3. Application | **Docker + Docker Compose** | Builds and runs the 7 containers and connects them |

---

## 3. Layer 1 – Terraform (Infrastructure as Code)

> "Instead of clicking resources together in the AWS console, I described the infrastructure in code.
> Terraform reads these files and creates exactly those resources – repeatable, version-controlled, and
> removable with one command."

### 3.1 Files

| File | What it creates / does | Why it is needed |
|---|---|---|
| `provider.tf` | Connects Terraform to AWS (Mumbai, CLI profile `edupulse`); tags every resource with `Project`, `Environment`, `ManagedBy = Terraform` | Defines *where* to build. Credentials are not in the code – they come from `aws configure` |
| `variables.tf` | All inputs: region, instance type, admin IP, CIDR ranges, disk size, swap size | Nothing hardcoded – size or region can change without editing the code |
| `terraform.tfvars` | The actual values (admin IP range, `m7i-flex.large`) | Personal values, kept out of Git |
| `main.tf` | Looks up the latest Amazon Linux 2023 AMI and an Availability Zone that offers the instance type | Avoids hardcoding an AMI ID that changes over time |
| `network.tf` | **VPC**, **public subnet**, **internet gateway**, **route table** and **route table association** | VPC isolates the resources; the IGW is the door to the internet; the route `0.0.0.0/0 → IGW` is what makes the subnet *public* |
| `security_groups.tf` | **Security group** with 3 rules: 8080 from anywhere, 22 only from the admin IP range, all outbound | The firewall. Only the gateway is public; Eureka, services and database have **no** inbound rule |
| `iam.tf` | **IAM role + instance profile** with `AmazonSSMManagedInstanceCore` | Browser shell (Session Manager) if SSH fails; no AWS access keys on the server |
| `ec2.tf` | **Key pair** (SSH public key), **EC2 instance** (encrypted 30 GB gp3 disk, IMDSv2), **Elastic IP** | The server that runs everything; the Elastic IP keeps the URL stable across stop/start |
| `user_data.sh.tftpl` | First-boot script | Installs Docker, Compose, Buildx, Git; creates a 4 GB swap file; configures Docker log rotation |
| `outputs.tf` | Prints public IP, URL, instance ID, VPC ID, subnet ID, security group ID, SSH command | No searching in the console |

### 3.2 The 15 resources

VPC · public subnet · internet gateway · route table · route table association · security group ·
3 security group rules (8080, 22, egress) · IAM role · IAM policy attachment · instance profile ·
key pair · EC2 instance · Elastic IP.

### 3.3 Commands

| Command | Meaning |
|---|---|
| `terraform init` | Downloads the AWS provider plugin |
| `terraform validate` | Checks the configuration is syntactically valid |
| `terraform plan` | Shows what *would* change without changing anything (first run: "15 to add") |
| `terraform apply` | Creates/updates the resources in AWS |
| `terraform output` | Shows the IP, URL and resource IDs |
| `terraform destroy` | Deletes everything (after the review) |
| `terraform.tfstate` | Terraform's record of what it created – how it knows "no changes" on the next plan |

---

## 4. Layer 2 – Docker (containerisation)

> "Each microservice is packaged as a Docker image, so it runs identically on my laptop and on AWS."

### 4.1 Dockerfile (one per service) – multi-stage

1. **Build stage** – `maven:3.9-eclipse-temurin-21` compiles the code into a `.jar`.
2. **Runtime stage** – `eclipse-temurin:21-jre` receives only the `.jar` (no Maven, no source code →
   smaller and safer image).
3. Runs as a **non-root user** and declares a **HEALTHCHECK** on `/actuator/health`.

### 4.2 `docker-compose.yml` – how the 7 containers work together

| Feature | What it does |
|---|---|
| `services:` | 7 containers: postgres, eureka-server, auth-service, student-service, attendance-service, result-service, api-gateway |
| `networks: edupulse-net` | Private Docker network; containers reach each other **by name** (`postgres:5432`, `eureka-server:8761`), never `localhost` |
| `depends_on` + `condition: service_healthy` | Start order: postgres → eureka → auth/student → attendance → result → gateway, each waiting until the previous one is *healthy* |
| `healthcheck` | Docker probes every service every 15 s – shown as "(healthy)" in `docker compose ps` |
| `volumes: postgres-data` | Database files live in a named volume on the EC2 disk → data **survives restarts and re-deploys** |
| `restart: unless-stopped` | Crashed containers, or all containers after a reboot, start again automatically |
| `SPRING_PROFILES_ACTIVE=docker` | Loads `application-docker.properties`, switching the DB from `localhost:5433` (laptop) to `postgres:5432` (container) and Eureka to `eureka-server:8761` |

### 4.3 `docker-compose.prod.yml` – production override (AWS only)

| Change | Why |
|---|---|
| PostgreSQL and Eureka bound to `127.0.0.1` | Reachable only from the server itself (or an SSH tunnel), never from the internet |
| Gateway published on `0.0.0.0:8080` | The single public entry point |
| `${JWT_SECRET:?...}`, `${DB_PASSWORD:?...}` | The stack **refuses to start** without real secrets – no fallback to weak development defaults |
| `mem_limit` + JVM flags (`MaxRAMPercentage=65`, SerialGC) | Seven JVMs share 8 GB safely; none can starve the others |

Started with: `docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d`.
The local `docker-compose.yml` and `application.properties` remain unchanged for development.

### 4.4 Host port vs container port

Inside Docker PostgreSQL listens on **5432**. `5433:5432` means *host port 5433 forwards to container
port 5432*. Services use `postgres:5432` over the Docker network; only tools outside Docker use 5433.
In production 5433 is bound to `127.0.0.1`, so it is not reachable from the internet.

---

## 5. Layer 3 – Secrets and deployment scripts

| File | Runs on | What it does |
|---|---|---|
| `.env.prod.example` | GitHub | Template listing the required variables – no real values |
| `deploy/generate-env.sh` | EC2 | Creates `.env` with a **random 24-char DB password and 64-char JWT secret**, permission 600. Never in GitHub, Terraform or EC2 user data |
| `deploy/deploy.sh` | EC2 | Pre-flight checks → builds the 6 images one at a time → `docker compose up -d` → waits for a healthy gateway → prints the URL |
| `deploy/verify.sh` | EC2 | 17 automated checks: containers healthy, DB tables, Eureka registrations, gateway health, JWT enforcement, listening ports |
| `deploy/windows/check-tools.ps1` | Windows PC | Verifies Git, Terraform, AWS CLI, SSH, Postman and the SSH key are installed |

Deployment sequence on EC2:
```bash
git clone https://github.com/KhagendraSai/SOA-Project.git /opt/edupulse/app
cd /opt/edupulse/app
bash deploy/generate-env.sh
bash deploy/deploy.sh
bash deploy/verify.sh
```

---

## 6. How one request flows through the system

Example: `GET http://65.2.52.61:8080/api/dashboard/student/21CS001` with `Authorization: Bearer <JWT>`

1. **Internet → AWS** – the Elastic IP belongs to the EC2 instance; traffic enters the VPC through the
   **internet gateway** following the subnet's **route table**.
2. **Security group** – port 8080 is allowed, so the packet reaches the server.
3. **Docker** – host port 8080 forwards to the **api-gateway** container.
4. **Authentication** – the gateway's `JwtGatewayFilter` verifies the token signature with the shared
   `JWT_SECRET` and checks expiry. Missing, invalid or expired token → **401** here.
5. **Routing** – `/api/dashboard/**` → `lb://RESULT-SERVICE`.
6. **Service discovery** – the gateway asks **Eureka** where RESULT-SERVICE is and gets the container
   address (e.g. `172.18.0.7:8084`).
7. **Authorisation** – result-service checks the role (ADMIN / FACULTY); not allowed → **403**.
8. **Inter-service communication** – result-service calls **student-service** and **attendance-service**
   through **OpenFeign** (also resolved via Eureka), forwarding the JWT.
9. **Database** – each service reads only its **own schema** in PostgreSQL: `auth_schema`,
   `student_schema`, `attendance_schema`, `result_schema`.
10. The combined dashboard JSON travels back the same way.

Why Eureka instead of fixed addresses: container IPs change on every restart; services register by
**name**, so no one needs to know an IP address.

| Route (gateway) | Target service | Port (internal) |
|---|---|---|
| `/api/auth/**` | AUTH-SERVICE | 8083 |
| `/api/students/**` | STUDENT-SERVICE | 8081 |
| `/api/attendance/**` | ATTENDANCE-SERVICE | 8082 |
| `/api/results/**` | RESULT-SERVICE | 8084 |
| `/api/dashboard/**` | RESULT-SERVICE | 8084 |

---

## 7. Live demo script (≈ 10 minutes)

### 7.1 Preparation (30 minutes before)

| # | Where | Action | Expected |
|---|---|---|---|
| 1 | PC | `aws ec2 start-instances --instance-ids i-0b2c2db172a915274 --profile edupulse --region ap-south-1` | `"Name": "pending"` |
| 2 | Browser | After ~4 min: http://65.2.52.61:8080/actuator/health | `{"status":"UP"}` |
| 3 | PC | `ssh -i "$env:USERPROFILE\.ssh\edupulse-key" ec2-user@65.2.52.61` | EC2 prompt |
| 4 | EC2 | `cd /opt/edupulse/app && git pull && bash deploy/verify.sh` | `17 passed, 0 failed` |
| 5 | PC, 2nd terminal | `ssh -i "$env:USERPROFILE\.ssh\edupulse-key" -N -L 8761:127.0.0.1:8761 ec2-user@65.2.52.61` | http://localhost:8761 shows 5 services |
| 6 | Postman | Environment *EduPulse AWS*; send **Login Admin** and **Login Faculty** | 200, fresh tokens |
| 7 | AWS console | Region Mumbai; open VPC, EC2, Security Groups in tabs | Ready |

If SSH times out, the PC's public IP changed: update `admin_cidr` in `terraform.tfvars` and run
`terraform plan` / `terraform apply`, or use EC2 → Connect → Session Manager.
If a container is unhealthy in step 4, run `bash deploy/deploy.sh` (reuses images, ~3 minutes).

### 7.2 Demonstration

| # | Show | Action | What to say |
|---|---|---|---|
| 1 | Architecture | Open `docs/AWS-ARCHITECTURE.md` (Ctrl+Shift+V renders the diagram) | Opening summary (section 1) |
| 2 | Terraform code | `network.tf` → `security_groups.tf` → `ec2.tf` | "VPC, subnet, IGW, route table; the security group only opens 8080 and SSH from my IP" |
| 3 | Terraform state | In `terraform/`: `terraform plan`, then `terraform output` | "**No changes** – the real AWS infrastructure matches my code exactly" |
| 4 | AWS console | VPC → Subnets → Route tables (`0.0.0.0/0 → igw-…`) → EC2 (Running, 65.2.52.61) → Security group inbound rules | "All created by Terraform – see the `ManagedBy = Terraform` tag" |
| 5 | Docker on EC2 | `bash deploy/verify.sh` | "7 healthy containers, 4 schemas, 5 registered services, JWT enforced, only 8080 public" |
| 6 | Eureka | Browser: http://localhost:8761 | "Every service registers itself; the gateway finds them here by name" |
| 7 | Business flow | Postman: Login Admin (show token) → Create Student → Mark Attendance → Attendance Percentage → Add Result → Transcript → Dashboard | "Every request goes to 65.2.52.61:8080 – the gateway – never directly to a service" |
| 8 | Security | No token → **401**; invalid token → **401**; expired token → **401**; faculty deletes student → **403** | "Authentication at the gateway, authorisation in each service" |
| 9 | Inter-service | Attendance for roll `NOSUCH999` → **404** | "Attendance asked Student through Feign – the student does not exist" |
| 10 | Isolation | Browser: http://65.2.52.61:8761 → does not load | "Internal ports are blocked by the security group and bound to localhost" |
| 11 | Persistence | EC2: `docker compose -f docker-compose.yml -f docker-compose.prod.yml restart student-service`; after 30 s GET the student in Postman | "Data survives – it lives in a Docker volume on the EBS disk" |

Optional – logs:
`docker compose -f docker-compose.yml -f docker-compose.prod.yml logs --tail=20 api-gateway`

### 7.3 Backup evidence
Keep screenshots of: `terraform apply` / `terraform output`, AWS console resources, `verify.sh` output,
Eureka dashboard, Postman runner summary (137/137), `/actuator/health` in a browser.

---

## 8. Likely questions and answers

| Question | Answer |
|---|---|
| Why Terraform instead of the console? | Reproducible, version-controlled, reviewable with `plan`, removable with `destroy`; the infrastructure is documented as code |
| Why one EC2 and not Kubernetes/ECS? | Cost and simplicity for a college project. Compose on one host still demonstrates containerisation, discovery and gateway routing; Kubernetes would add cost and complexity without benefit at this scale |
| Why PostgreSQL in Docker instead of RDS? | RDS costs extra and needs a DB subnet group across 2 AZs. The Docker volume on encrypted EBS persists data. In real production RDS is better (automated backups, Multi-AZ) |
| How is data persisted? | Named volume `edupulse-postgres-data` on the EBS disk – survives container restarts, re-deploys and instance stop/start |
| How do containers find each other? | Docker network DNS for infrastructure (`postgres`, `eureka-server`); Eureka service names for microservices (`lb://STUDENT-SERVICE`) |
| Why is the IP fixed? | Elastic IP – a normal public IP changes on every stop/start |
| Where are the secrets? | Only in `.env` on the server (permission 600), randomly generated there. Not in GitHub, Terraform or user data. AWS keys stay in the local CLI profile; the server uses an IAM role |
| Why only port 8080 open? | Single entry point – every request passes JWT validation; internal services cannot be reached directly |
| What is in the security group? | Inbound 8080 from `0.0.0.0/0`, 22 from the admin's ISP range; outbound all (updates, image builds) |
| What if a service crashes? | Healthcheck marks it unhealthy, `restart: unless-stopped` restarts it, Eureka removes it from the registry within ~30 s until it returns |
| Why HTTP, not HTTPS? | No domain name; Let's Encrypt needs one. With a domain: Nginx + Certbot on 443 in front of the gateway |
| How is the JWT secret shared? | One `JWT_SECRET` in `.env`, passed by Compose to auth-service (signs tokens), the gateway and all business services (validate tokens) – HS256 |
| How much does it cost? | ≈ $0.10/hour from free-plan credits; the instance is stopped when not in use; `terraform destroy` removes everything |
| How was it tested? | `mvn clean verify` (171 tests), `deploy/verify.sh` on EC2 (17 checks), Postman collection through the public URL (137/137 tests) |

---

## 9. After the review

```powershell
# Stop between sessions (keeps data and IP)
aws ec2 stop-instances --instance-ids i-0b2c2db172a915274 --profile edupulse --region ap-south-1

# Remove everything when the project is graded (deletes the database too)
cd terraform
terraform destroy
```
