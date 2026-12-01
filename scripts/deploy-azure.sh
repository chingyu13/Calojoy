#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────
# Deploy the Calojoy backend to Azure Container Apps
# (Consumption plan, scales to zero) plus the two maintenance jobs.
#
# The image goes to GHCR (free) instead of Azure Container Registry
# (~US$5/month). Logs are not stored (no Log Analytics bill).
#
# Prereqs (one-time):
#   brew install azure-cli && az login
#   gh auth refresh -h github.com -s write:packages
#   cp backend/.env.azure.example backend/.env.azure   # then fill it in
#
# Run from anywhere:  bash scripts/deploy-azure.sh   (re-run to redeploy)
# ─────────────────────────────────────────────────────────────
set -euo pipefail
cd "$(dirname "$0")/.."   # repo root: the Dockerfile builds from here

RG=calojoy-rg
LOCATION=japaneast   # Azure for Students allows only JP/IN/ID regions; Gemini rejects Azure Indonesia egress IPs
ENV_NAME=calojoy-env
APP=calojoy-api
GH_USER=chingyu13
PKG=calojoy-backend
IMAGE=ghcr.io/$GH_USER/$PKG:$(date +%Y%m%d-%H%M%S)

[ -f backend/.env.azure ] || { echo "Missing backend/.env.azure (copy backend/.env.azure.example)"; exit 1; }
set -a; . backend/.env.azure; set +a
for v in PG_HOST PG_PORT PG_DATABASE PG_USER PG_PASSWORD GEMINI_API_KEY ADMIN_PASSWORD APP_CORS_ALLOWED_ORIGIN; do
  [ -n "${!v:-}" ] || { echo "$v is empty in backend/.env.azure"; exit 1; }
done

echo "── 1/5 build + push $IMAGE"
gh auth token | docker login ghcr.io -u "$GH_USER" --password-stdin
docker buildx build --platform linux/amd64 \
  --label org.opencontainers.image.source=https://github.com/$GH_USER/Calojoy \
  -t "$IMAGE" --push .

echo "── 2/5 resource group + Container Apps environment"
az extension add --name containerapp --upgrade --only-show-errors
az provider register --namespace Microsoft.App --wait
az group create -n $RG -l $LOCATION -o none
az containerapp env show -n $ENV_NAME -g $RG -o none 2>/dev/null \
  || az containerapp env create -n $ENV_NAME -g $RG -l $LOCATION --logs-destination none \
       --environment-mode WorkloadProfiles -o none   # the CLI default (Express) cannot run jobs

DB_SECRETS=("pg-password=$PG_PASSWORD")
DB_ENV=(PG_PASSWORD=secretref:pg-password
  "PG_HOST=$PG_HOST" "PG_PORT=$PG_PORT" "PG_DATABASE=$PG_DATABASE" "PG_USER=$PG_USER"
  "PG_SSLMODE=${PG_SSLMODE:-require}")
APP_SECRETS=("${DB_SECRETS[@]}" "gemini-api-key=$GEMINI_API_KEY" "admin-password=$ADMIN_PASSWORD")
APP_ENV=("${DB_ENV[@]}"
  GEMINI_API_KEY=secretref:gemini-api-key ADMIN_PASSWORD=secretref:admin-password
  "GEMINI_MODEL=${GEMINI_MODEL:-gemini-3.1-flash-lite}"
  "APP_CORS_ALLOWED_ORIGIN=$APP_CORS_ALLOWED_ORIGIN"
  SESSION_COOKIE_SECURE=true SESSION_COOKIE_SAME_SITE=lax
  APP_SESSION_JDBC_ENABLED=true            # logins survive scale-to-zero
  APP_MAINTENANCE_SCHEDULING_ENABLED=false # the jobs below do it instead
  APP_DEMO_SEED=off)

if ! az containerapp show -n $APP -g $RG -o none 2>/dev/null; then
  VIS=$(gh api "/users/$GH_USER/packages/container/$PKG" --jq .visibility 2>/dev/null || echo unknown)
  if [ "$VIS" != public ]; then
    echo
    echo "First deploy: the GHCR package is '$VIS', so Azure can't pull it yet."
    echo "Make it public (the image has no secrets; only backend/ sources are copied), then re-run:"
    echo "  https://github.com/users/$GH_USER/packages/container/$PKG/settings"
    exit 1
  fi
fi

echo "── 3/5 container app"
if az containerapp show -n $APP -g $RG -o none 2>/dev/null; then
  az containerapp secret set -n $APP -g $RG --secrets "${APP_SECRETS[@]}" -o none
  az containerapp update -n $APP -g $RG --image "$IMAGE" --set-env-vars "${APP_ENV[@]}" -o none
else
  az containerapp create -n $APP -g $RG --environment $ENV_NAME --image "$IMAGE" \
    --ingress external --target-port 8080 \
    --cpu 1.0 --memory 2.0Gi --min-replicas 0 --max-replicas 1 \
    --secrets "${APP_SECRETS[@]}" --env-vars "${APP_ENV[@]}" -o none
fi

# Cron is UTC. Each job runs in both UTC slots and exits early in the one
# that isn't the intended Sydney hour (MaintenanceJob handles DST).
job() { # name, cron, maintenance-job
  if az containerapp job show -n "$1" -g $RG -o none 2>/dev/null; then
    az containerapp job secret set -n "$1" -g $RG --secrets "${DB_SECRETS[@]}" -o none
    az containerapp job update -n "$1" -g $RG --image "$IMAGE" --set-env-vars "${DB_ENV[@]}" -o none
  else
    az containerapp job create -n "$1" -g $RG --environment $ENV_NAME --image "$IMAGE" \
      --trigger-type Schedule --cron-expression "$2" \
      --replica-timeout 900 --replica-retry-limit 1 --parallelism 1 --replica-completion-count 1 \
      --cpu 0.5 --memory 1.0Gi \
      --secrets "${DB_SECRETS[@]}" --env-vars "${DB_ENV[@]}" \
      "--args=--maintenance-job=$3" -o none
  fi
}
echo "── 4/5 maintenance jobs"
job calojoy-daily-cleanup "0 16,17 * * *"   daily-cleanup   # 03:00 Sydney
job calojoy-weekly-groups "0 13,14 * * SUN" weekly-groups   # Monday 00:00 Sydney

echo "── 5/5 health check (first hit is a cold start)"
FQDN=$(az containerapp show -n $APP -g $RG --query properties.configuration.ingress.fqdn -o tsv)
curl -fsS --retry 5 --retry-delay 10 --retry-all-errors --max-time 120 "https://$FQDN/food/health" && echo
echo "API: https://$FQDN   ← frontend/public/_redirects proxies /api/* here"
