#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
PASS=0; FAIL=0
check() { local label=$1 expected=$2; shift 2; local rc=0; "$@" >"$TMP/out" 2>&1 || rc=$?; if [[ $rc == "$expected" ]]; then echo "ok - $label"; PASS=$((PASS+1)); else echo "FAIL - $label expected $expected got $rc"; cat "$TMP/out"; FAIL=$((FAIL+1)); fi; }
verdict() { if grep -Fxq "$1" "$TMP/out"; then echo "ok - $1"; PASS=$((PASS+1)); else echo "FAIL - expected $1"; cat "$TMP/out"; FAIL=$((FAIL+1)); fi; }
mutate=$ROOT/.claude/skills/mutation-proof/scripts/mutate.sh
printf 'OLD\r\nKEEP\r\n' > "$TMP/crlf.java"
cat > "$TMP/case.sh" <<'CASE'
#!/usr/bin/env bash
python3 - "$1" "$2" <<'PY'
from pathlib import Path
import sys
changed=Path(sys.argv[1]).read_bytes().startswith(b'NEW'); mode=sys.argv[2]
if mode == 'proven': print('[ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0'); raise SystemExit(1 if changed else 0)
if mode == 'passing': print('[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0'); raise SystemExit(0)
if mode == 'compile': print('Compilation error' if changed else '[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0'); raise SystemExit(1 if changed else 0)
if mode == 'zero': print('[ERROR] Tests run: 0, Failures: 0, Errors: 0, Skipped: 0' if changed else '[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0'); raise SystemExit(1 if changed else 0)
if mode == 'broken': print('[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0'); raise SystemExit(1)
PY
CASE
chmod +x "$TMP/case.sh"
check 'mutation proven' 0 bash "$mutate" "$TMP/crlf.java" OLD NEW -- "$TMP/case.sh" "$TMP/crlf.java" proven; verdict PROVEN
check 'mutation pass' 1 bash "$mutate" "$TMP/crlf.java" OLD NEW -- "$TMP/case.sh" "$TMP/crlf.java" passing; verdict 'NOT PROVEN'
check 'mutation compile error' 1 bash "$mutate" "$TMP/crlf.java" OLD NEW -- "$TMP/case.sh" "$TMP/crlf.java" compile; verdict INCONCLUSIVE
check 'mutation zero tests' 1 bash "$mutate" "$TMP/crlf.java" OLD NEW -- "$TMP/case.sh" "$TMP/crlf.java" zero; verdict INCONCLUSIVE
check 'mutation broken baseline' 1 bash "$mutate" "$TMP/crlf.java" OLD NEW -- "$TMP/case.sh" "$TMP/crlf.java" broken; verdict 'BROKEN BASELINE'
python3 - "$TMP/crlf.java" <<'PY'
from pathlib import Path
import sys
assert Path(sys.argv[1]).read_bytes()==b'OLD\r\nKEEP\r\n'
PY
echo 'ok - CRLF bytes restored'; PASS=$((PASS+1))
mkdir -p "$TMP/restore-parent"
printf 'OLD\n' > "$TMP/restore-parent/item.java"
check 'mutation restore failure exits 4' 4 bash "$mutate" "$TMP/restore-parent/item.java" OLD NEW -- bash -c 'rm -rf "$1"; printf blocked > "$1"' _ "$TMP/restore-parent"
backup_path=$(sed -n 's/.*backup kept at //p' "$TMP/out" | head -n 1)
[[ -f $backup_path ]] && { echo 'ok - failed restore retains backup'; PASS=$((PASS+1)); } || { echo 'FAIL - restore backup missing'; FAIL=$((FAIL+1)); }
rm -f "$backup_path" "$TMP/restore-parent"
printf 'OLD OLD\r\n' > "$TMP/duplicate.java"
check 'duplicate literal abort' 3 bash "$mutate" "$TMP/duplicate.java" OLD NEW -- true

repo="$TMP/repo"; mkdir -p "$repo/.claude/skills/coverage-gate/scripts" "$repo/scripts" "$repo/src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards" "$TMP/bin"
cp "$ROOT/.claude/skills/coverage-gate/scripts/coverage-gate.sh" "$repo/.claude/skills/coverage-gate/scripts/"
printf 'class Card {}\n' > "$repo/src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/Card.java"
printf 'class BlackJackMain {}\n' > "$repo/src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/BlackJackMain.java"
printf 'interface Shape {}\n' > "$repo/src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/Shape.java"
printf '#!/usr/bin/env bash\n[[ ${TEST_FAIL:-0} == 0 ]] || exit 1\n' > "$repo/scripts/test.sh"; chmod +x "$repo/scripts/test.sh"
cat > "$TMP/bin/git" <<'GIT'
#!/usr/bin/env bash
case "$1" in rev-parse) [[ ${4:-} != 'nowhere^{commit}' ]] ;; diff) case "$*" in *'HEAD...HEAD'*) :;; *) printf '%b\n' "${CHANGED_FILES:-src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/Card.java\nsrc/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/Shape.java}";; esac ;; ls-files) :;; esac
GIT
chmod +x "$TMP/bin/git"
cat > "$TMP/good.csv" <<'CSV'
GROUP,PACKAGE,CLASS,INSTRUCTION_MISSED,INSTRUCTION_COVERED,BRANCH_MISSED,BRANCH_COVERED,LINE_MISSED,LINE_COVERED,COMPLEXITY_MISSED,COMPLEXITY_COVERED,METHOD_MISSED,METHOD_COVERED
x,jp/gr/java_conf/yuta_yoshinaga/java_trumpcards,Card,0,1,0,0,2,8,0,1,0,1
CSV
cov="$repo/.claude/skills/coverage-gate/scripts/coverage-gate.sh"
check 'coverage pass' 0 env PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/good.csv" bash "$cov" HEAD
sed 's/,2,8,/,3,7,/' "$TMP/good.csv" > "$TMP/low.csv"
check 'coverage below 80' 1 env PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/low.csv" bash "$cov" HEAD
check 'coverage at 80' 0 env PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/good.csv" bash "$cov" HEAD
cat > "$TMP/interface.csv" <<'CSV'
GROUP,PACKAGE,CLASS,INSTRUCTION_MISSED,INSTRUCTION_COVERED,BRANCH_MISSED,BRANCH_COVERED,LINE_MISSED,LINE_COVERED,COMPLEXITY_MISSED,COMPLEXITY_COVERED,METHOD_MISSED,METHOD_COVERED
x,jp/gr/java_conf/yuta_yoshinaga/java_trumpcards,Card,0,1,0,0,0,10,0,1,0,1
CSV
check 'coverage interface no statements' 0 env PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/interface.csv" bash "$cov" HEAD
sed 's/,Card,/,OtherClass,/' "$TMP/interface.csv" > "$TMP/missing.csv"
check 'coverage missing class' 1 env PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/missing.csv" bash "$cov" HEAD
check 'coverage excludes BlackJackMain only' 0 env CHANGED_FILES='src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/BlackJackMain.java' PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/good.csv" bash "$cov" HEAD
check 'coverage still checks Card beside BlackJackMain' 1 env CHANGED_FILES='src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/BlackJackMain.java\nsrc/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/Card.java' PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/low.csv" bash "$cov" HEAD
cat > "$TMP/bin/git" <<'GIT'
#!/usr/bin/env bash
case "$1" in rev-parse) [[ ${4:-} != 'nowhere^{commit}' ]] ;; diff|ls-files) : ;; esac
GIT
chmod +x "$TMP/bin/git"
check 'coverage no target changes' 0 env PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/good.csv" bash "$cov" HEAD
check 'coverage missing base' 2 env PATH="$TMP/bin:$PATH" COVERAGE_CSV="$TMP/good.csv" bash "$cov" nowhere
# Without COVERAGE_CSV, the test command runs once and its failure blocks the gate.
cat > "$TMP/bin/git" <<'GIT'
#!/usr/bin/env bash
case "$1" in rev-parse) [[ ${4:-} != 'nowhere^{commit}' ]] ;; diff) case "$*" in *'HEAD...HEAD'*) :;; *) printf '%s\n' "${CHANGED_FILES:-src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/Card.java}";; esac ;; ls-files) :;; esac
GIT
chmod +x "$TMP/bin/git"
mkdir -p "$repo/target/site/jacoco"; cp "$TMP/good.csv" "$repo/target/site/jacoco/jacoco.csv"
echo 0 > "$TMP/count"
cat > "$repo/scripts/test.sh" <<'TEST'
#!/usr/bin/env bash
n=$(cat "$COUNT_FILE"); echo $((n+1)) > "$COUNT_FILE"
[[ ! -e "$REPO_ROOT/target/site/jacoco/jacoco.csv" ]] || { echo 'stale CSV still exists' >&2; exit 1; }
mkdir -p "$REPO_ROOT/target/site/jacoco"
cp "$GOOD_CSV" "$REPO_ROOT/target/site/jacoco/jacoco.csv"
[[ ${TEST_FAIL:-0} == 0 ]] || exit 1
TEST
chmod +x "$repo/scripts/test.sh"
check 'coverage runs tests once' 0 env COUNT_FILE="$TMP/count" REPO_ROOT="$repo" GOOD_CSV="$TMP/good.csv" PATH="$TMP/bin:$PATH" bash "$cov" HEAD
[[ $(cat "$TMP/count") == 1 ]] && { echo 'ok - coverage ran once and replaced stale CSV'; PASS=$((PASS+1)); } || { echo 'FAIL - coverage test count'; FAIL=$((FAIL+1)); }
echo 0 > "$TMP/count"
check 'coverage test failure blocks' 1 env COUNT_FILE="$TMP/count" REPO_ROOT="$repo" GOOD_CSV="$TMP/good.csv" TEST_FAIL=1 PATH="$TMP/bin:$PATH" bash "$cov" HEAD
[[ $(cat "$TMP/count") == 1 ]] && { echo 'ok - failing test command ran once'; PASS=$((PASS+1)); } || { echo 'FAIL - failing test count'; FAIL=$((FAIL+1)); }
cat > "$TMP/bin/gh" <<'GH'
#!/usr/bin/env bash
if [[ $1 == pr && $2 == view ]]; then
  if [[ $* == *headRefOid* ]]; then [[ ${GATE_MODE:-} != head ]] || echo badsha; [[ ${GATE_MODE:-} == head ]] || echo abc123; else echo 0; fi
elif [[ $1 == pr && $2 == checks ]]; then
  [[ ${GATE_MODE:-} != ghfail ]] || exit 1
  case ${GATE_MODE:-} in
    pending) echo '[{"bucket":"pending","name":"Hook Tests"},{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Deploy Image"},{"bucket":"pass","name":"Browser Tests"}]' ;;
    stability-pending) echo '[{"bucket":"pending","name":"renovate/stability-days"},{"bucket":"pass","name":"Hook Tests"},{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Deploy Image"},{"bucket":"pass","name":"Browser Tests"}]' ;;
    stability-fail) echo '[{"bucket":"fail","name":"renovate/stability-days"},{"bucket":"pass","name":"Hook Tests"},{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Deploy Image"},{"bucket":"pass","name":"Browser Tests"}]' ;;
    other-pending) echo '[{"bucket":"pending","name":"other/check"},{"bucket":"pass","name":"Hook Tests"},{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Deploy Image"},{"bucket":"pass","name":"Browser Tests"}]' ;;
    fail) echo '[{"bucket":"fail","name":"Hook Tests"},{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Deploy Image"},{"bucket":"pass","name":"Browser Tests"}]' ;;
    missing-hook) echo '[{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Deploy Image"},{"bucket":"pass","name":"Browser Tests"}]' ;;
    missing-java) echo '[{"bucket":"pass","name":"Hook Tests"},{"bucket":"pass","name":"Deploy Image"},{"bucket":"pass","name":"Browser Tests"}]' ;;
    missing-image) echo '[{"bucket":"pass","name":"Hook Tests"},{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Browser Tests"}]' ;;
    missing-browser) echo '[{"bucket":"pass","name":"Hook Tests"},{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Deploy Image"}]' ;;
    *) echo '[{"bucket":"pass","name":"Hook Tests"},{"bucket":"pass","name":"Java Tests"},{"bucket":"pass","name":"Deploy Image"},{"bucket":"pass","name":"Browser Tests"}]' ;;
  esac
elif [[ $1 == api ]]; then :; fi
GH
chmod +x "$TMP/bin/gh"
gate="$ROOT/.claude/skills/land-pr/scripts/merge-gate.sh"
check 'merge gate required Hook Tests, Java Tests, Deploy Image, and Browser Tests' 0 env PATH="$TMP/bin:$PATH" bash "$gate" 1 abc123
check 'merge gate allows pending stability-days' 0 env GATE_MODE=stability-pending PATH="$TMP/bin:$PATH" bash "$gate" 1 abc123
check 'merge gate blocks failed stability-days' 1 env GATE_MODE=stability-fail PATH="$TMP/bin:$PATH" bash "$gate" 1 abc123
check 'merge gate blocks other pending checks' 1 env GATE_MODE=other-pending PATH="$TMP/bin:$PATH" bash "$gate" 1 abc123
for mode in missing-hook missing-java missing-image missing-browser pending fail head ghfail; do
  check "merge gate blocks $mode" 1 env GATE_MODE="$mode" PATH="$TMP/bin:$PATH" bash "$gate" 1 abc123
done
# Maven must replace the shell and forward Docker signals.
cat > "$TMP/bin/docker" <<'DOCKER'
#!/usr/bin/env bash
printf '%s\n' "$@" > "$DOCKER_ARGS"
exit 0
DOCKER
chmod +x "$TMP/bin/docker"
check 'mvn uses init and exec' 0 env DOCKER_ARGS="$TMP/docker-args" XDG_CACHE_HOME="$TMP/cache" PATH="$TMP/bin:$PATH" bash "$ROOT/scripts/mvn.sh" validate
grep -Fxq run "$TMP/docker-args" && grep -Fxq -- --init "$TMP/docker-args" && grep -Fxq -- --rm "$TMP/docker-args" && grep -Fxq maven:3-eclipse-temurin-25 "$TMP/docker-args" && [[ -d $TMP/cache/java_trumpcards/m2-jdk25 ]] || { echo 'FAIL - Maven did not use the Java 25 image and cache'; FAIL=$((FAIL+1)); }

# Interrupting check.sh must stop every process below it, including one that starts
# while the tree is being stopped. The stand-in for the hook tests keeps starting some.
mkdir -p "$TMP/check/scripts"
cp "$ROOT/scripts/check.sh" "$ROOT/scripts/mvn.sh" "$TMP/check/scripts/"
cat > "$TMP/bin/docker" <<'DOCKER'
#!/usr/bin/env bash
sleep 100 &
printf '%s %s\n' "$$" "$!" >> "$PROCESS_IDS"
wait
DOCKER
chmod +x "$TMP/bin/docker"
cat > "$TMP/check/scripts/hooks-test.sh" <<'HOOKS'
#!/usr/bin/env bash
for _ in {1..100}; do
  sleep 100 &
  printf '%s %s\n' "$$" "$!" >> "$PROCESS_IDS"
  sleep 0.1
done
wait
HOOKS
# Leave time after each listing, so that a process started then is missed every time
# unless its parent is already stopped.
printf '#!/bin/sh\n"%s" "$@"\nsleep 0.3\n' "$(command -v pgrep)" > "$TMP/bin/pgrep"
chmod +x "$TMP/bin/pgrep"
chmod +x "$TMP/check/scripts/hooks-test.sh"
PROCESS_IDS="$TMP/process-ids" XDG_CACHE_HOME="$TMP/cache" PATH="$TMP/bin:$PATH" bash "$TMP/check/scripts/check.sh" >"$TMP/check.log" 2>&1 &
check_pid=$!
for _ in {1..100}; do
  if [[ -f $TMP/process-ids ]] && [[ $(cut -d' ' -f1 "$TMP/process-ids" | sort -u | wc -l) -ge 2 ]]; then break; fi
  sleep 0.05
done
kill -TERM "$check_pid" 2>/dev/null || true
set +e; wait "$check_pid"; check_rc=$?; set -e
if [[ $check_rc == 143 ]]; then
  alive=0
  for pid in $(tr ' ' '\n' <"$TMP/process-ids" | sort -u); do
    state=$(ps -o stat= -p "$pid" 2>/dev/null || true)
    [[ -n $state && $state != Z* ]] && { echo "child $pid state=$state"; kill -KILL "$pid" 2>/dev/null || true; alive=1; }
  done
  if [[ $alive == 0 ]]; then echo 'ok - check.sh stops child processes on TERM'; PASS=$((PASS+1)); else echo 'FAIL - check.sh left child processes'; cat "$TMP/check.log"; FAIL=$((FAIL+1)); fi
else echo "FAIL - check.sh TERM exit was $check_rc"; cat "$TMP/check.log"; FAIL=$((FAIL+1)); fi
[[ $FAIL == 0 ]] || exit 1
echo "$PASS passed, $FAIL failed"
