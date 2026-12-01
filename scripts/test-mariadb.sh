#!/usr/bin/env bash
# Isolated database regression tests on the managed Linux Docker endpoint.
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/cloud-env.sh
docker_local() {
  env -u DOCKER_HOST -u DOCKER_CONTEXT -u DOCKER_TLS -u DOCKER_TLS_VERIFY -u DOCKER_CERT_PATH     docker --host=unix:///var/run/docker.sock "$@"
}
dimpage_container="dimpage-migration-test-${BASHPID}"
cleanup() { docker_local stop "$dimpage_container" >/dev/null 2>&1 || true; }
trap cleanup EXIT
docker_local run --rm -d --name "$dimpage_container" --label com.dimpage.task=migration-tests   -e MARIADB_ROOT_PASSWORD=dimpage-test-fixture -e MARIADB_ROOT_HOST=%   -p 127.0.0.1::3306   mariadb@sha256:a8992b5e5404d11e03c54a31d0c1bdea3fd116d283aa6d1a627551f29045309b >/dev/null
dimpage_ready=false
for dimpage_attempt in {1..60}; do
  if docker_local exec "$dimpage_container" healthcheck.sh --connect --innodb_initialized >/dev/null 2>&1; then
    dimpage_ready=true
    break
  fi
  sleep 1
done
if [[ "$dimpage_ready" != true ]]; then
  echo "Isolated MariaDB did not become ready" >&2
  exit 1
fi
dimpage_port=$(docker_local inspect --format '{{(index (index .NetworkSettings.Ports "3306/tcp") 0).HostPort}}' "$dimpage_container")
export DIMPAGE_TEST_MARIADB_URL="jdbc:mariadb://127.0.0.1:${dimpage_port}/"
export DIMPAGE_TEST_MARIADB_USER=root
export DIMPAGE_TEST_MARIADB_PASSWORD=dimpage-test-fixture
./gradlew test --no-daemon --max-workers=2 "$@"
