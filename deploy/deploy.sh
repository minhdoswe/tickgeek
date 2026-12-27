#!/usr/bin/env bash
# Deploy a new backend image to staging.
# GitHub's deploy key can only run this script. GitHub sends one line:
#   staging ghcr.io/minhdoswe/tickgeek-backend@sha256:<digest>
# Exit 0 = deployed, 1 = never healthy, 2 = request rejected.

# Stop on any error, unset variable or failed pipe.
set -euo pipefail
cd /opt/tickgeek

# The port is published by backend-staging in compose.yaml.
readonly HEALTH_URL=http://127.0.0.1:18080/api/health

# Asks the backend for its health.
check_health() {
  curl -sS --max-time 3 "$HEALTH_URL" 2>&1
}

# 1. Read GitHub's line: environment, image, anything extra.
read -r env image extra <<<"${SSH_ORIGINAL_COMMAND:-}"

# Only staging is allowed.
if [[ "$env" != staging ]]; then
  echo "rejected: unknown environment '$env'" >&2; exit 2
fi

# Only our own image, pinned by digest, with nothing extra.
if [[ -n "${extra:-}" ]] || ! [[ "$image" =~ ^ghcr\.io/minhdoswe/tickgeek-backend@sha256:[0-9a-f]{64}$ ]]; then
  echo "rejected: bad image '$image'" >&2; exit 2
fi

# 2. One deploy at a time: wait if another one is running.
exec 9>/opt/tickgeek/.deploy-staging.lock
flock 9

# 3. Download the image first. If this fails, staging is untouched.
echo "pulling $image"
docker pull -q "$image"

# 4. Save the new image in .env (compose.yaml reads STAGING_IMAGE from it).
if grep -q '^STAGING_IMAGE=' .env; then
  sed -i "s|^STAGING_IMAGE=.*|STAGING_IMAGE=${image}|" .env
else
  echo "STAGING_IMAGE=${image}" >> .env
fi

# 5. Restart only backend-staging with the new image.
echo "restarting backend-staging"
docker compose up -d --no-deps backend-staging

# 6. Wait up to 3 minutes for /api/health to say UP.
health=""
for _ in $(seq 1 60); do
  if health=$(check_health) && grep -q '"UP"' <<<"$health"; then
    echo "deployed staging -> $image"
    exit 0
  fi
  sleep 3
done

# 7. Never became healthy: show recent logs and fail the GitHub job.
#    Staging keeps the new version so you can inspect it.
echo "last health check: ${health:-no output}" >&2
echo "FAILED: backend-staging did not become healthy" >&2
docker compose logs --tail 50 backend-staging >&2 || true
exit 1
