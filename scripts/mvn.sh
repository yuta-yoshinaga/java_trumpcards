#!/usr/bin/env bash
set -euo pipefail
jdk=25
if ! command -v docker >/dev/null 2>&1; then echo 'scripts/mvn.sh requires Docker to run Maven' >&2; exit 2; fi
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
cache_root=${XDG_CACHE_HOME:-$HOME/.cache}
mkdir -p "$cache_root/java_trumpcards/m2-jdk$jdk"
args=(-B -ntp -Duser.home=/tmp)
exec docker run --init --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -e MAVEN_CONFIG=/tmp/.m2 -v "$root:/work" -v "$cache_root/java_trumpcards/m2-jdk$jdk:/tmp/.m2" -w /work "maven:3-eclipse-temurin-$jdk" mvn "${args[@]}" "$@"
