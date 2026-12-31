#!/usr/bin/env bash
# Run the quick Java compile receipt or the full repository checks.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
cd "$root"
if [[ ${1:-} == quick ]]; then exec scripts/mvn.sh -q clean test-compile; fi
exec scripts/check.sh
