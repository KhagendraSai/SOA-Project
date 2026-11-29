#!/usr/bin/env bash
# =============================================================================
# Run ON THE EC2 SERVER (once):   bash deploy/generate-env.sh
# Creates .env from .env.prod.example with a random DB password and JWT secret.
# The secrets never leave the server and are never committed to Git.
# =============================================================================
set -euo pipefail
cd "$(dirname "$0")/.."

[ -f .env.prod.example ] || { echo "ERROR: .env.prod.example not found (run git pull)."; exit 1; }
command -v openssl >/dev/null || { echo "ERROR: openssl missing. Run: sudo dnf install -y openssl"; exit 1; }

# An empty .env (left by an earlier failed run) is safe to replace
[ -f .env ] && [ ! -s .env ] && rm -f .env

if [ -f .env ]; then
  echo ".env already exists - not overwriting it."
  echo "Delete it first (rm .env) if you really want new secrets."
  echo "WARNING: a new DB_PASSWORD will NOT match an existing PostgreSQL volume."
  exit 1
fi

DB_PASSWORD="$(openssl rand -base64 32 | tr -d '\n/+=' | cut -c1-24)"
JWT_SECRET="$(openssl rand -base64 64 | tr -d '\n/+=' | cut -c1-64)"

sed -e "s|^DB_PASSWORD=.*|DB_PASSWORD=${DB_PASSWORD}|" \
    -e "s|^JWT_SECRET=.*|JWT_SECRET=${JWT_SECRET}|" \
    .env.prod.example > .env.tmp
chmod 600 .env.tmp
mv .env.tmp .env          # .env only appears once it is complete

echo ".env created with a random DB_PASSWORD (24 chars) and JWT_SECRET (64 chars)."
echo "View it with:  cat .env      (do not paste it anywhere public)"
