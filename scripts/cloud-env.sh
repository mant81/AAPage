#!/usr/bin/env bash
# Source this file to activate the toolchain on the managed Cloud machine.
set -e
if [[ -z "${JAVA_HOME:-}" ]]; then
  for dimpage_jdk in /workspace/.tooling/jdk-25*; do
    if [[ -x "$dimpage_jdk/bin/java" ]]; then
      export JAVA_HOME="$dimpage_jdk"
      break
    fi
  done
fi
if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-/workspace/.gradle}"
export npm_config_cache="${npm_config_cache:-/workspace/.npm}"
if [[ -n "${HTTPS_PROXY:-}" ]]; then
  dimpage_proxy_options=$(python3 - <<'PY'
import os
from urllib.parse import urlsplit
proxy = urlsplit(os.environ["HTTPS_PROXY"])
if proxy.hostname and proxy.port:
    print(f"-Dhttps.proxyHost={proxy.hostname} -Dhttps.proxyPort={proxy.port} "
          f"-Dhttp.proxyHost={proxy.hostname} -Dhttp.proxyPort={proxy.port} "
          "-Dhttp.nonProxyHosts=localhost|127.*")
PY
)
  export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} $dimpage_proxy_options"
  if [[ -f /etc/ssl/certs/java/cacerts ]]; then
    export JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts"
  fi
fi
