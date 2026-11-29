#!/usr/bin/env bash
# =============================================================================
# Run ON THE EC2 SERVER:   bash deploy/verify.sh
# Checks containers, PostgreSQL, Eureka registrations, gateway health, gateway
# routing and JWT enforcement. Prints PASS/FAIL for each check.
# =============================================================================
set -uo pipefail
cd "$(dirname "$0")/.."

COMPOSE="docker compose -f docker-compose.yml -f docker-compose.prod.yml"
PASS=0; FAIL=0
ok()   { printf '  \033[32mPASS\033[0m  %s\n' "$*"; PASS=$((PASS+1)); }
bad()  { printf '  \033[31mFAIL\033[0m  %s\n' "$*"; FAIL=$((FAIL+1)); }
head_(){ printf '\n\033[1;36m--- %s\033[0m\n' "$*"; }

head_ "1. Containers"
$COMPOSE ps --format 'table {{.Name}}\t{{.State}}\t{{.Status}}\t{{.Ports}}'
for c in edupulse-postgres edupulse-eureka edupulse-auth edupulse-student edupulse-attendance edupulse-result edupulse-gateway; do
  h=$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$c" 2>/dev/null || echo missing)
  [ "$h" = "healthy" ] && ok "$c is healthy" || bad "$c is $h"
done

head_ "2. PostgreSQL"
if docker exec edupulse-postgres pg_isready -U postgres -d edupulse_db >/dev/null 2>&1; then
  ok "PostgreSQL accepts connections"
else
  bad "PostgreSQL not ready"
fi
echo "  Schemas and tables (created by Hibernate):"
docker exec edupulse-postgres psql -U postgres -d edupulse_db -tAc \
  "select table_schema||'.'||table_name||'  ('||(xpath('/row/c/text()', query_to_xml('select count(*) as c from '||table_schema||'.'||table_name, false, true, '')))[1]::text||' rows)' from information_schema.tables where table_schema in ('auth_schema','student_schema','attendance_schema','result_schema') order by 1" \
  2>/dev/null | sed 's/^/    /'
echo "  Persistent volume:"
docker volume inspect edupulse-postgres-data --format '    {{.Name}} -> {{.Mountpoint}}' 2>/dev/null

head_ "3. Eureka registrations"
APPS=$(curl -s -H 'Accept: application/json' http://127.0.0.1:8761/eureka/apps | jq -r '.applications.application[]? | "\(.name) \(.instance[0].status) \(.instance[0].ipAddr):\(.instance[0].port."$")"' 2>/dev/null)
echo "$APPS" | sed 's/^/    /'
for s in API-GATEWAY AUTH-SERVICE STUDENT-SERVICE ATTENDANCE-SERVICE RESULT-SERVICE; do
  echo "$APPS" | grep -q "^$s UP" && ok "$s registered and UP" || bad "$s not registered/UP"
done

head_ "4. API Gateway"
code=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/actuator/health)
[ "$code" = "200" ] && ok "GET /actuator/health -> 200" || bad "GET /actuator/health -> $code"
code=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/api/students)
[ "$code" = "401" ] && ok "GET /api/students without token -> 401 (JWT enforced)" || bad "GET /api/students without token -> $code (expected 401)"
code=$(curl -s -o /dev/null -w '%{http_code}' -H 'Authorization: Bearer invalid.token.value' http://127.0.0.1:8080/api/results)
[ "$code" = "401" ] && ok "GET /api/results with invalid token -> 401" || bad "invalid token -> $code (expected 401)"
code=$(curl -s -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d '{"username":"nobody","password":"Wrong@12345"}' http://127.0.0.1:8080/api/auth/login)
[ "$code" = "401" ] && ok "POST /api/auth/login (wrong password) routed to auth-service -> 401" || bad "login routing -> $code (expected 401)"

head_ "5. Ports listening on the host"
sudo ss -ltnp 2>/dev/null | awk 'NR==1 || /:8080|:8761|:5433|:808[1-4]/' | sed 's/^/    /'
echo "    Expected: 0.0.0.0:8080 (public), 127.0.0.1:5433 (local only), 8761 on 127.0.0.1 (or 0.0.0.0 if EUREKA_BIND=0.0.0.0)."
echo "    8081-8084 must NOT appear."

head_ "6. Public URL"
TOKEN=$(curl -s -X PUT http://169.254.169.254/latest/api/token -H 'X-aws-ec2-metadata-token-ttl-seconds: 60')
IP=$(curl -s -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/public-ipv4)
echo "    http://$IP:8080"

printf '\nResult: %d passed, %d failed\n' "$PASS" "$FAIL"
[ "$FAIL" -eq 0 ]
