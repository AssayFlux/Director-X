#!/usr/bin/env bash
set -euo pipefail

if (($# == 0)); then
  echo "Usage: $0 <gradle-task> [<gradle-task> ...]" >&2
  exit 2
fi

log_file="$(mktemp)"
for attempt in 1 2 3; do
  set +e
  bash ./gradlew --no-daemon "$@" 2>&1 | tee "$log_file"
  status=${PIPESTATUS[0]}
  set -e
  if ((status == 0)); then
    exit 0
  fi
  if ! grep -Eiq 'status code 429|Too Many Requests|could not resolve plugin artifact|Could not resolve .*|UnknownHostException|Connection reset|Read timed out|Temporary failure in name resolution|HTTP 5[0-9]{2}' "$log_file"; then
    exit "$status"
  fi
  if ((attempt < 3)); then
    echo "Transient Gradle repository failure; retrying attempt $((attempt + 1))/3." >&2
    sleep "$((attempt * 30))"
  fi
done

echo "Gradle dependency resolution failed after three bounded retries." >&2
exit 1
