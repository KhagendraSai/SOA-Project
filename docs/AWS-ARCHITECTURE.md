# EduPulse Academy (PS031) – AWS Architecture

## 1. Overview

The whole platform (six Spring Boot microservices + PostgreSQL) runs as Docker containers, managed by
Docker Compose, on **one EC2 instance** inside a **custom VPC** that is provisioned with **Terraform**.
Only the **API Gateway (port 8080)** is reachable from the internet.

```mermaid
flowchart TB
    U[Postman / Browser] -->|"HTTP :8080"| EIP[Elastic IP]
    ADM[Administrator PC] -->|"SSH :22 (admin IP only)"| EIP

    subgraph AWS["AWS Region ap-south-1"]
      subgraph VPC["VPC 10.20.0.0/16"]
        IGW[Internet Gateway]
        subgraph SUB["Public subnet 10.20.1.0/24  (route 0.0.0.0/0 → IGW)"]
          subgraph SG["Security group: 8080 ← 0.0.0.0/0 · 22 ← admin /32"]
            subgraph EC2["EC2 · Amazon Linux 2023 · Docker Compose"]
              subgraph NET["Docker bridge network: edupulse-net"]
                GW["api-gateway :8080<br/>JWT filter · routing"]
                EU["eureka-server :8761"]
                AU["auth-service :8083"]
                ST["student-service :8081"]
                AT["attendance-service :8082"]
                RS["result-service :8084"]
                PG[("postgres :5432")]
              end
              VOL[("Docker volume<br/>edupulse-postgres-data<br/>on encrypted EBS gp3")]
            end
          end
        end
      end
      IAM["IAM role: AmazonSSMManagedInstanceCore"] -.-> EC2
    end

    EIP --> IGW --> GW
    GW -->|"lb://AUTH-SERVICE"| AU
    GW -->|"lb://STUDENT-SERVICE"| ST
    GW -->|"lb://ATTENDANCE-SERVICE"| AT
    GW -->|"lb://RESULT-SERVICE"| RS
    AT -->|Feign| ST
    RS -->|Feign| ST
    RS -->|Feign| AT
    GW & AU & ST & AT & RS -.->|register / discover| EU
    AU & ST & AT & RS --> PG
    PG --- VOL
```

## 2. AWS resources (all created by Terraform)

| Resource | Terraform file | Purpose |
|---|---|---|
| VPC `10.20.0.0/16` | `network.tf` | Isolated private network for the project |
| Public subnet `10.20.1.0/24` | `network.tf` | Subnet with auto-assigned public IPs |
| Internet Gateway | `network.tf` | Connects the VPC to the internet |
| Route table + association | `network.tf` | `0.0.0.0/0 → IGW` makes the subnet public |
| Security group | `security_groups.tf` | 8080 open to the world, 22 only from your IP, everything else closed |
| IAM role + instance profile | `iam.tf` | Session Manager access (browser shell), no keys on the server |
| Key pair | `ec2.tf` | Your SSH public key |
| EC2 instance (Amazon Linux 2023) | `ec2.tf` | Docker host; bootstrap installs Docker, Compose, Buildx, Git, swap |
| Encrypted gp3 EBS root volume (30 GB) | `ec2.tf` | OS, images and the PostgreSQL volume |
| Elastic IP | `ec2.tf` | Stable public address → stable demo URL |

## 3. Request flow (example: `GET /api/dashboard/student/21CS001`)

1. Postman sends `GET http://<ELASTIC_IP>:8080/api/dashboard/student/21CS001` with `Authorization: Bearer <JWT>`.
2. The Elastic IP maps to the instance; the request enters the VPC through the **Internet Gateway** and the
   subnet's **route table**.
3. The **security group** allows TCP 8080 → the packet reaches the EC2 host.
4. Docker forwards host port 8080 to the **api-gateway** container (port 8080).
5. The gateway's **JwtGatewayFilter** validates the token signature/expiry with the shared `JWT_SECRET`
   (401 if missing/invalid).
6. Route `/api/dashboard/**` → `lb://RESULT-SERVICE`. Spring Cloud LoadBalancer asks **Eureka** for the
   RESULT-SERVICE instances and gets the container IP on `edupulse-net`, e.g. `172.18.0.7:8084`.
7. **result-service** checks the role, then calls **student-service** and **attendance-service** through
   **OpenFeign** (also resolved through Eureka), forwarding the JWT.
8. Each service reads its own schema in **PostgreSQL** (`postgres:5432`) and the dashboard JSON travels
   back the same way.

## 4. Design decisions

### PostgreSQL in Docker on EC2 vs Amazon RDS

| Criterion | PostgreSQL container on EC2 (**chosen**) | Amazon RDS |
|---|---|---|
| Cost | $0 extra – uses the same instance and disk | Extra instance-hours + storage (≈ $15/month after free tier) |
| Complexity | Same Compose file as local development | DB subnet group across 2 AZs, extra SG, parameter group, endpoint wiring |
| Persistence | Named Docker volume on encrypted EBS – survives container restarts, re-deploys and instance stop/start | Managed storage |
| Backups / HA | Manual (`pg_dump`) | Automated backups, Multi-AZ option |
| Fit for a college demo | ✔ | Over-engineered for this scope |

For production with real users, RDS would be the better choice (managed backups, patching, Multi-AZ).

### Instance size
Seven JVMs + PostgreSQL need about 3–4 GB RAM at steady state.

| Type | RAM | Notes |
|---|---|---|
| `m7i-flex.large` (default) | 8 GB | Comfortable; free-plan eligible in most regions |
| `c7i-flex.large` | 4 GB | Works |
| `t3.small` | 2 GB | Works only with the 4 GB swap file; slow first start |

Per-container memory limits (`docker-compose.prod.yml`) plus `-XX:MaxRAMPercentage=65`,
`-XX:+UseSerialGC`, `-XX:TieredStopAtLevel=1` keep each JVM at ~250–400 MB.

### Why no Kubernetes / ECS / load balancer
One host with Compose demonstrates containerisation, service discovery, gateway routing and IaC with the
lowest cost and fewest moving parts. An Application Load Balancer alone would cost more than the instance.

### HTTPS
No domain is owned, so the deployment uses `http://<ELASTIC_IP>:8080`. Let's Encrypt does not issue
certificates for bare IP addresses in the classic flow. With a domain, Nginx + Certbot on port 443 would
terminate TLS in front of the gateway (and port 443 would be added to the security group).

## 5. Security controls

* Only port 8080 is public; SSH (22) is restricted to the administrator's `/32`.
* Eureka (8761) and PostgreSQL (5433) are bound to `127.0.0.1` on the host → reachable only via SSH tunnel.
* Business services (8081–8084) are not published at all – only reachable inside `edupulse-net`.
* JWT secret and DB password live only in `/opt/edupulse/.env` on the server (mode 600); they are not in
  Git, Terraform variables, Terraform state or EC2 user data.
* AWS credentials stay in the local AWS CLI profile; the instance uses an IAM role, not access keys.
* IMDSv2 enforced; EBS encrypted; containers run as a non-root user; Docker logs are rotated.
* The gateway's public health endpoint reports only `UP`/`DOWN`.
