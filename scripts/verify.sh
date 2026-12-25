#!/usr/bin/env bash
# Local verification helper for NewNet-Android.
#
#   scripts/verify.sh               run checks, unit tests, and build github debug APK
#   scripts/verify.sh --no-assemble run checks and unit tests only
set -euo pipefail

cd "$(dirname "$0")/.."

MAX_KOTLIN_LINES=800
assemble=true
for arg in "$@"; do
    case "$arg" in
        --no-assemble) assemble=false ;;
        *)
            echo "Unknown option: $arg" >&2
            exit 1
            ;;
    esac
done

echo "==> Whitespace check (git diff --check)"
git diff --check

echo "==> String resource parity"
python3 scripts/check_strings.py

echo "==> Kotlin file size check (max ${MAX_KOTLIN_LINES} lines)"
oversized=$(find app/src -name '*.kt' -path '*/java/*' -exec wc -l {} + |
    awk -v max="$MAX_KOTLIN_LINES" '$2 != "total" && $1 > max { print "  " $1 " " $2 }')
if [[ -n "$oversized" ]]; then
    echo "Files exceeding ${MAX_KOTLIN_LINES} lines:"
    echo "$oversized"
    exit 1
fi

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
tasks=(test)
if $assemble; then
    tasks+=(assembleGithubDebug assembleStandardDebug)
fi

echo "==> Running Gradle: ${tasks[*]}"
./gradlew "${tasks[@]}" --no-daemon

echo "==> All checks passed."
