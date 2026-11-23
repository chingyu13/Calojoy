#!/bin/sh
set -eu

PROJECT_ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"

# Prefer backend/.env (DB + AI keys), then root .env.
if [ -f "$PROJECT_ROOT/backend/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "$PROJECT_ROOT/backend/.env"
  set +a
elif [ -f "$PROJECT_ROOT/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "$PROJECT_ROOT/.env"
  set +a
fi

# Use PostgreSQL when it is available. Otherwise use a file-backed H2 database
# so a new contributor can run the complete account/profile flow immediately.
SPRING_ARGS=""
if [ -z "${PG_HOST:-}" ] || [ -z "${PG_PORT:-}" ] || [ -z "${PG_DATABASE:-}" ] || [ -z "${PG_USER:-}" ] || [ -z "${PG_PASSWORD:-}" ]; then
  SPRING_ARGS="-Dspring-boot.run.profiles=local"
  echo "Calojoy API: PostgreSQL settings are not configured; using the local H2 development database." >&2
elif command -v nc >/dev/null 2>&1 && ! nc -z "$PG_HOST" "$PG_PORT" >/dev/null 2>&1; then
  echo "Calojoy API: PostgreSQL is configured but cannot be reached at $PG_HOST:$PG_PORT." >&2
  exit 1
fi

# spring-boot:run forks its own JVM, so stopping `npm run dev` kills the mvnw
# wrapper but can leave that JVM holding 8080. Say so instead of letting Spring
# fail thirty lines into startup.
if command -v lsof >/dev/null 2>&1; then
  STALE_PID="$(lsof -t -nP -iTCP:8080 -sTCP:LISTEN 2>/dev/null || true)"
  if [ -n "$STALE_PID" ]; then
    echo "Calojoy API: port 8080 is already in use by PID(s): $STALE_PID" >&2
    echo "  Likely a leftover backend from a previous run. Stop it with:" >&2
    echo "    kill $STALE_PID" >&2
    exit 1
  fi
fi

cd "$PROJECT_ROOT/backend"
exec ./mvnw -q -DskipTests $SPRING_ARGS spring-boot:run
