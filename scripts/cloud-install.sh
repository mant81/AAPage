#!/usr/bin/env bash
set -euo pipefail
cd /workspace/AAPage
mkdir -p /workspace/.tooling
if ! compgen -G '/workspace/.tooling/jdk-25*/bin/java' >/dev/null; then
  dimpage_temp=$(mktemp -d /tmp/dimpage-java.XXXXXX)
  trap 'rm -rf "$dimpage_temp"' EXIT
  curl --fail --location https://download.oracle.com/java/25/latest/jdk-25_linux-x64_bin.tar.gz -o "$dimpage_temp/jdk.tar.gz"
  curl --fail --location https://download.oracle.com/java/25/latest/jdk-25_linux-x64_bin.tar.gz.sha256 -o "$dimpage_temp/jdk.sha256"
  python3 - "$dimpage_temp" <<'PY'
import hashlib, pathlib, sys
directory = pathlib.Path(sys.argv[1])
actual = hashlib.sha256((directory / "jdk.tar.gz").read_bytes()).hexdigest()
expected = (directory / "jdk.sha256").read_text().split()[0]
if actual != expected:
    raise SystemExit("JDK checksum verification failed")
PY
  tar -xzf "$dimpage_temp/jdk.tar.gz" -C /workspace/.tooling
fi
source scripts/cloud-env.sh
npm ci
npm run build:editor
npm run check
npm run test:crypto
./gradlew test bootJar --no-daemon --max-workers=2
