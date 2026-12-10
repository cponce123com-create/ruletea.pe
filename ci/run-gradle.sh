#!/usr/bin/env bash
set -euo pipefail
log="${RUNNER_TEMP:-/tmp}/ruletea-gradle.log"
sources=(gcs central gcs-eu)
for attempt in 1 2 3; do
  export RULETEA_MAVEN_SOURCE="${sources[$((attempt - 1))]}"
  echo "Dependency source: $RULETEA_MAVEN_SOURCE"
  if ./gradlew --no-daemon --stacktrace "$@" 2>&1 | tee "$log"; then
    exit 0
  fi
  if ! grep -Eiq '(status code (429|502|503|504)|Too Many Requests|Read timed out|Connection reset|Connect timed out|HTTP response code: (429|502|503|504))' "$log"; then
    echo "::error::Build failed; no transient network error found."
    exit 1
  fi
  if [ "$attempt" -eq 3 ]; then
    echo "::error::Dependency service unavailable after three attempts."
    exit 1
  fi
  sleep "$((attempt * 90))"
done
exit 1
