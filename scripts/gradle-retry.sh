#!/usr/bin/env bash
# Runs Gradle with bounded retries when plugin or dependency repositories fail transiently.
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "$0")" && pwd)
repo_root=$(cd -- "$script_dir/.." && pwd)
gradle_cmd="${GRADLE_CMD:-$repo_root/gradlew}"
max_attempts="${GRADLE_RETRY_ATTEMPTS:-3}"
retry_delay="${GRADLE_RETRY_DELAY_SECONDS:-15}"

transient_pattern='was not found in any of the following sources|Could not resolve|Could not GET|Could not HEAD|Could not transfer|Connection reset|Read timed out|Connect timed out|status code (429|50[0-9]|52[0-9])'

log_file=$(mktemp)
trap 'rm -f -- "$log_file"' EXIT

attempt=1
while true; do
  args=("$@")
  if [ "$attempt" -gt 1 ]; then
    has_refresh=0
    for arg in ${args[@]+"${args[@]}"}; do
      if [ "$arg" = "--refresh-dependencies" ]; then
        has_refresh=1
        break
      fi
    done
    if [ "$has_refresh" -eq 0 ]; then
      args=(--refresh-dependencies ${args[@]+"${args[@]}"})
    fi
  fi

  set +e
  bash "$gradle_cmd" ${args[@]+"${args[@]}"} 2>&1 | tee "$log_file"
  status=${PIPESTATUS[0]}
  set -e

  if [ "$status" -eq 0 ]; then
    exit 0
  fi

  if [ "$attempt" -lt "$max_attempts" ] && grep -qiE "$transient_pattern" "$log_file"; then
    echo "Gradle failed on transient repository/network resolution (attempt $attempt/$max_attempts); retrying with --refresh-dependencies in ${retry_delay}s..." >&2
    attempt=$((attempt + 1))
    sleep "$retry_delay"
    continue
  fi

  exit "$status"
done
