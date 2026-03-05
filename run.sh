#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR="$SCRIPT_DIR/target/judi-1.0-SNAPSHOT.jar"

if [[ ! -f "$JAR" ]]; then
    echo "JAR not found. Run: mvn clean package" >&2
    exit 1
fi

exec java \
    --add-modules jdk.jdi \
    -jar "$JAR" \
    "$@"
