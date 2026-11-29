# EduPulse Academy – AWS Deployment Guide (Docker + Terraform + EC2)

Where to run each command:

| Label | Meaning |
|---|---|
| **[PC]** | VS Code → Terminal → New Terminal (PowerShell), in the project folder |
| **[TF]** | VS Code PowerShell, inside the `terraform` folder |
| **[EC2]** | SSH session on the server (`[ec2-user@ip-10-20-1-x ~]$`) |

---

## 0. Pre-flight on your PC

```powershell
# [PC] build every service and run all tests - must end with BUILD SUCCESS
mvn clean verify
```
If you see `PKIX path building failed`, your antivirus inspects HTTPS. Run first:
`$env:MAVEN_OPTS='-Djavax.net.ssl.trustStoreType=Windows-ROOT'`

## 1. Install tools (Windows 11)

| Tool | Official download | Verify |
|---|---|---|
| Terraform | https://developer.hashicorp.com/terraform/install (or `winget install Hashicorp.Terraform`) | `terraform -version` |
| AWS CLI v2 | https://awscli.amazonaws.com/AWSCLIV2.msi (or `winget install Amazon.AWSCLI`) | `aws --version` |
| Git | https://git-scm.com/download/win | `git --version` |
| Postman | https://www.postman.com/downloads/ | open the app |
| OpenSSH client | built into Windows 11 | `ssh -V` |

Docker Desktop is **not required**: Docker runs on EC2. After installing, **close and reopen VS Code**
so the new PATH is picked up, then:

```powershell
# [PC]
powershell -ExecutionPolicy Bypass -File deploy\windows\check-tools.ps1
```

Create the SSH key pair (private key stays on your PC):
```powershell
# [PC]  press Enter twice for no passphrase (or set one)
ssh-keygen -t ed25519 -f "$env:USERPROFILE\.ssh\edupulse-key" -C "edupulse-ec2"
```

## 2. AWS account

1. **Root account**: enable MFA – Console → account name (top right) → *Security credentials* → *Assign MFA device* → Authenticator app.
2. **Budget**: Billing and Cost Management → *Budgets* → *Create budget* → *Use a template* → **Zero spend budget** (or *Monthly cost budget* with $5) → your e-mail.
3. **Free plan credits**: Billing → *Credits* shows remaining credits and expiry.
4. **IAM user for the CLI** (never use root keys):
   IAM → Users → *Create user* `edupulse-admin` → *Attach policies directly* → `AdministratorAccess` → Create.
   Open the user → *Security credentials* → *Create access key* → *Command Line Interface (CLI)* → download the `.csv`.
   Keep the CSV private; **never paste keys into chat, Git or Terraform files**.
5. **Configure the CLI** (it asks for the keys interactively and stores them in `%USERPROFILE%\.aws\credentials`):
   ```powershell
   # [PC]
   aws configure --profile edupulse
   #   AWS Access Key ID:      <from csv>
   #   AWS Secret Access Key:  <from csv>
   #   Default region name:    ap-south-1
   #   Default output format:  json
   aws sts get-caller-identity --profile edupulse     # shows Account and arn:...:user/edupulse-admin
   ```
6. **Which instance types may I launch?**
   ```powershell
   # [PC]
   aws ec2 describe-instance-types --profile edupulse --region ap-south-1 `
     --filters Name=free-tier-eligible,Values=true `
     --query "InstanceTypes[].[InstanceType,MemoryInfo.SizeInMiB]" --output table
   ```
   Pick `m7i-flex.large` if listed, otherwise `c7i-flex.large`, otherwise `t3.small`.

## 3. Terraform

```powershell
# [PC]
cd terraform
Copy-Item terraform.tfvars.example terraform.tfvars
(Invoke-RestMethod https://checkip.amazonaws.com).Trim()     # your public IP -> admin_cidr = "x.x.x.x/32"
code terraform.tfvars                                        # edit admin_cidr, instance_type

terraform init        # downloads the AWS provider            -> "Terraform has been successfully initialized!"
terraform fmt         # formats the files
terraform validate    # syntax/consistency check              -> "Success! The configuration is valid."
terraform plan        # preview                               -> "Plan: 15 to add, 0 to change, 0 to destroy."
terraform apply       # type: yes                             -> "Apply complete! Resources: 15 added"
terraform output      # public_ip, api_gateway_url, instance_id, vpc_id, security_group_id, ...
terraform output -raw public_ip
```

Console checks: **VPC** → Your VPCs / Subnets / Route tables / Internet gateways (filter tag `Project = edupulse`);
**EC2** → Instances (state *Running*, status checks *3/3 passed*), Security Groups, Elastic IPs.

## 4. Deploy on EC2

```powershell
# [PC] wait ~3 minutes after apply for the bootstrap, then:
ssh -i "$env:USERPROFILE\.ssh\edupulse-key" ec2-user@<PUBLIC_IP>
```
```bash
# [EC2]
test -f /opt/edupulse-bootstrap.done && echo BOOTSTRAP-DONE || sudo tail -f /var/log/edupulse-bootstrap.log
docker --version && docker compose version && git --version
free -h                                            # shows Swap: 4.0Gi

git clone https://github.com/KhagendraSai/SOA-Project.git /opt/edupulse/app
cd /opt/edupulse/app
bash deploy/generate-env.sh                        # creates .env with random secrets
bash deploy/deploy.sh                              # builds 6 images, starts 7 containers (10-25 min first time)
bash deploy/verify.sh                              # PASS/FAIL report
```

Useful commands (in `/opt/edupulse/app`):
```bash
alias dc='docker compose -f docker-compose.yml -f docker-compose.prod.yml'
dc ps                              # status of every container
dc logs -f api-gateway             # follow one service's logs (Ctrl+C to stop)
dc logs --tail=200 auth-service
dc restart student-service
docker stats --no-stream           # memory/CPU per container
dc down                            # stop (data kept)     |  dc down -v  -> deletes DB data!
bash deploy/deploy.sh --pull       # redeploy after pushing new code to GitHub
```

## 5. Public URL

```
http://<ELASTIC_IP>:8080
```
Test from your PC: `curl.exe http://<ELASTIC_IP>:8080/actuator/health` → `{"status":"UP"}`.

**Immediately register your ADMIN account** (the first ADMIN can be registered without a token).

Eureka dashboard (private, via SSH tunnel):
```powershell
# [PC] keep this window open, then browse http://localhost:8761
ssh -i "$env:USERPROFILE\.ssh\edupulse-key" -N -L 8761:127.0.0.1:8761 ec2-user@<PUBLIC_IP>
```

## 6. Postman

1. Import `postman/EduPulse-PS031.postman_collection.json` and `postman/EduPulse-AWS.postman_environment.json`.
2. Environment **EduPulse AWS** → set `baseUrl` = `http://<ELASTIC_IP>:8080`, set `adminPassword` and
   `facultyPassword` (≥ 8 chars, your own) → Save → select it (top-right).
3. Run *01 Authentication → Register Admin*, *Register Faculty*, *Login Admin*, *Login Faculty*.
4. Run the whole collection (Collection Runner). The Eureka request in folder 00 needs the SSH tunnel.

## 7. Cost control

* **Stop** the instance when not in use: EC2 → Instances → *Instance state → Stop* (or
  `aws ec2 stop-instances --instance-ids <id> --profile edupulse`). The Elastic IP and data are kept;
  containers restart automatically on start (`restart: unless-stopped`).
* After Review 3: `terraform destroy` removes everything (including the database).

## 8. Troubleshooting

| Symptom | Cause / Fix |
|---|---|
| `terraform apply`: *not eligible for Free Tier* / *InvalidParameterCombination* | Instance type not allowed on your plan → change `instance_type` |
| `terraform`: *No valid credential sources found* | `aws configure --profile edupulse`; `aws_profile` in tfvars must match |
| SSH: *Connection timed out* | Your IP changed → update `admin_cidr`, `terraform apply`; or use EC2 → Connect → Session Manager |
| SSH: *UNPROTECTED PRIVATE KEY FILE* | `icacls "$env:USERPROFILE\.ssh\edupulse-key" /inheritance:r /grant:r "$($env:USERNAME):R"` |
| `permission denied ... docker.sock` | Log out and SSH in again (docker group) |
| `$'\r': command not found` | CRLF line endings: `sed -i 's/\r$//' deploy/*.sh .env` |
| Container `unhealthy` / restarting | `dc logs --tail=200 <service>`; `docker stats` for memory; exit code 137 = out of memory |
| `password authentication failed for user "postgres"` | DB volume created with an older password → restore the old `.env` or `dc down -v` (wipes data) |
| Postman: request hangs / timeout | Security group/port: use `:8080`, `http` not `https`; check `dc ps` |
| 503 from gateway | Target service not yet registered in Eureka – wait 30–60 s after start |
| 401 on everything | Token expired or created before `.env` changed → log in again |
| Postman *Expired JWT* test fails: `expected 'Invalid JWT token' to deeply equal 'JWT token has expired'` | The collection's `expiredToken` was signed with the local dev secret. Generate an expired token with the production secret on EC2 (`openssl dgst -sha256 -hmac "$JWT_SECRET"` over header.payload with `exp` in the past) and set it as `expiredToken` in the AWS environment |
