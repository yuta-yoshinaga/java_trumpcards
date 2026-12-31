#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
cd "$root"
if [[ $# == 0 ]]; then exec scripts/mvn.sh clean test; fi
if [[ $# != 1 ]]; then echo 'Usage: scripts/test.sh [BlackJackTest | BlackJackTest#judgesTheGame]' >&2; exit 2; fi
exec scripts/mvn.sh clean test "-Dtest=$1"
