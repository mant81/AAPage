#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/cloud-env.sh
exec java -Dloader.main=com.dimpage.BackupMaintenance -cp build/libs/DIMPage-0.1.0.jar org.springframework.boot.loader.launch.PropertiesLauncher "$@"
