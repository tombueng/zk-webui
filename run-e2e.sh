#!/usr/bin/env bash
#
# End-to-end test runner. Builds the app, starts the full stack (ZooKeeper + mock Entra ID OIDC
# provider + app + Selenium) with docker compose, then runs the Selenium journey against it.
#
set -euo pipefail
cd "$(dirname "$0")"

DOCKER="${DOCKER:-docker}"
COMPOSE="$DOCKER compose"
# Host on which the published container ports are reachable from this script.
# localhost for a normal/Docker-on-host runner; "docker" for GitLab docker-in-docker.
HOST="${HOST:-localhost}"

log()  { printf '\n\033[1;34m==>\033[0m %s\n' "$*"; }
fail() { printf '\n\033[1;31mE2E FAILED:\033[0m %s\n' "$*" >&2; }

cleanup() {
  log "Tearing down stack"
  $COMPOSE logs app > /tmp/zkui-app.log 2>&1 || true
  $COMPOSE kill >/dev/null 2>&1 || true
  $COMPOSE down -v --remove-orphans --timeout 10 >/dev/null 2>&1 || true
}
trap cleanup EXIT

wait_for() {
  local name="$1" url="$2" needle="${3:-}" tries="${4:-60}"
  log "Waiting for $name ($url)"
  for i in $(seq 1 "$tries"); do
    if body=$(curl -fsS "$url" 2>/dev/null); then
      if [[ -z "$needle" || "$body" == *"$needle"* ]]; then
        echo "    $name is ready"
        return 0
      fi
    fi
    sleep 2
  done
  fail "$name did not become ready in time"
  return 1
}

log "Building application jar"
./mvnw -B -q clean package -DskipTests

log "Building app image"
$COMPOSE build app

log "Starting ZooKeeper and mock OIDC provider"
$COMPOSE up -d zookeeper mock-oauth2
wait_for "mock OIDC discovery" \
  "http://${HOST}:8888/entra/.well-known/openid-configuration" "issuer" 60

log "Starting app"
$COMPOSE up -d app
wait_for "app health" "http://${HOST}:9090/actuator/health" "UP" 90

log "Starting Selenium"
$COMPOSE up -d selenium
wait_for "selenium" "http://${HOST}:4444/wd/hub/status" "ready" 60

log "Running Selenium end-to-end test"
SELENIUM_URL="http://${HOST}:4444" APP_BASE_URL="http://app:9090" \
  ./mvnw -B -Pe2e test

log "E2E PASSED"
