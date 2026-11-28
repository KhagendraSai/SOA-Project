#!/usr/bin/env bash
# =============================================================================
# Run ON THE EC2 SERVER:   bash deploy/deploy.sh            (build + start)
#                          bash deploy/deploy.sh --pull     (git pull first)
#
# Builds the six images ONE AT A TIME (parallel Maven builds can exhaust RAM on
# a small instance), starts the stack with the production override and waits
# until the API Gateway is healthy.
# =============================================================================
set -euo pipefail
cd "$(dirname "$0")/.."

COMPOSE="docker compose -f docker-compose.yml -f docker-compose.prod.yml"
SERVICES="eureka-server auth-service student-service attendance-service result-service api-gateway"

say() { printf '\n\033[1;36m==> %s\033[0m\n' "$*"; }
die() { printf '\n\033[1;31mERROR: %s\033[0m\n' "$*" >&2; exit 1; }

# ---- 1. Pre-flight checks --------------------------------------------------
say "Pre-flight checks"
command -v docker >/dev/null        || die "Docker is not installed (did the EC2 bootstrap finish? see /var/log/edupulse-bootstrap.log)"
docker info >/dev/null 2>&1         || die "Cannot talk to Docker. Log out and SSH in again (docker group), or run: sudo systemctl start docker"
docker compose version >/dev/null   || die "Docker Compose plugin missing"
[ -f .env ]                         || die ".env not found. Create it with: bash deploy/generate-env.sh"
grep -q 'CHANGE_ME' .env            && die ".env still contains CHANGE_ME placeholders"
JWT_LEN=$(grep -E '^JWT_SECRET=' .env | cut -d= -f2- | tr -d '\r' | wc -c)
[ "$JWT_LEN" -gt 32 ]               || die "JWT_SECRET in .env must be at least 32 characters"
grep -q $'\r' .env                  && die ".env has Windows (CRLF) line endings. Fix with: sed -i 's/\r\$//' .env"
$COMPOSE config --quiet             || die "docker compose config is invalid"
echo "OK"

# ---- 2. Optional git pull ---------------------------------------------------
if [ "${1:-}" = "--pull" ]; then
  say "Pulling latest code from GitHub"
  git pull --ff-only
fi

# ---- 3. Build images one by one --------------------------------------------
for s in $SERVICES; do
  say "Building image: $s   (first build downloads Maven dependencies, 2-6 min each)"
  $COMPOSE build "$s"
done

# ---- 4. Start the stack ------------------------------------------------------
say "Starting containers"
$COMPOSE up -d --remove-orphans

# ---- 5. Wait for the API Gateway (it starts last, after all health checks) --
say "Waiting for the API Gateway to become healthy (up to 15 minutes on a small instance)"
for i in $(seq 1 90); do
  status=$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}starting{{end}}' edupulse-gateway 2>/dev/null || echo "not-created")
  printf '  [%02d] gateway: %s\n' "$i" "$status"
  [ "$status" = "healthy" ] && break
  sleep 10
done

$COMPOSE ps

if [ "$status" != "healthy" ]; then
  die "Gateway not healthy yet. Check: $COMPOSE ps   and   $COMPOSE logs --tail=100 <service>"
fi

# ---- 6. Print the public URL (IMDSv2) ---------------------------------------
TOKEN=$(curl -s -X PUT http://169.254.169.254/latest/api/token -H 'X-aws-ec2-metadata-token-ttl-seconds: 60' || true)
PUBLIC_IP=$(curl -s -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/public-ipv4 || true)

say "DEPLOYMENT SUCCESSFUL"
echo "Public API Gateway URL : http://${PUBLIC_IP:-<elastic-ip>}:8080"
echo "Next: bash deploy/verify.sh"
