#!/usr/bin/env bash
set -euo pipefail
hook_dir=$(cd "$(dirname "$0")" && pwd)
root=$(mktemp -d)
trap 'rm -rf "$root"' EXIT
repo=$root/repo
fakebin=$root/fakebin
mkdir -p "$repo" "$fakebin"
git -C "$repo" init -q
mkdir -p "$repo/.claude/hooks/lib"
cp "$hook_dir/java-commit-gate.sh" "$repo/.claude/hooks/java-commit-gate.sh"
cp "$hook_dir/lib/shell_segments.py" "$repo/.claude/hooks/lib/shell_segments.py"
gate=$repo/.claude/hooks/java-commit-gate.sh
git -C "$repo" config user.name Test
git -C "$repo" config user.email test@example.invalid
cat >"$fakebin/docker" <<'SH'
#!/usr/bin/env bash
exit 0
SH
chmod +x "$fakebin/docker"

marker=$root/marker
run_gate() {
  local command_text=$1 path=$2
  jq -nc --arg command "$command_text" '{tool_input:{command:$command}}' |
    (cd "$repo" && PATH="$path" GATE_MARKER="$marker" bash "$gate")
}
clear_marker() { rm -f "$marker"; }
expect_count() {
  local expected=$1 text=${2:-} count=0
  if [[ -f $marker ]]; then
    count=$(wc -l <"$marker")
    if [[ -n $text ]] && ! grep -Fxq -- "$text" "$marker"; then
      printf 'expected marker text %s, got %s\n' "$text" "$(cat "$marker")"; exit 1
    fi
  fi
  [[ $count -eq $expected ]] || { printf 'expected %s test runs, got %s\n' "$expected" "$count"; exit 1; }
}
expect_allow() {
  local result
  result=$(run_gate "$1" "$fakebin:$PATH")
  [[ $result == '{}' ]] || { printf 'expected allow for %s, got %s\n' "$1" "$result"; exit 1; }
  expect_count "$2" "${3:-}"
}
expect_deny() {
  local command_text=$1 path=$2 expected=$3 result
  result=$(run_gate "$command_text" "$path")
  [[ $result == *'"permissionDecision":"deny"'* && $result == *"$expected"* ]] || {
    printf 'expected deny for %s containing %s, got %s\n' "$command_text" "$expected" "$result"; exit 1;
  }
}
stage_file() {
  mkdir -p "$repo/$(dirname "$1")"
  printf '%s\n' "$2" >"$repo/$1"
  git -C "$repo" add -- "$1"
}
clear_index() { git -C "$repo" rm -rf --cached -q . 2>/dev/null || true; }

stage_file scripts/test.sh 'printf "%s\\n" staged-ok >> "$GATE_MARKER"'
stage_file src/Main.java 'class Main {}'
clear_marker; expect_allow 'git commit' 1 staged-ok
printf '%s\n' '  ok staged Java test passes'

stage_file scripts/test.sh 'printf "%s\\n" staged-fail >> "$GATE_MARKER"; echo staged failure; exit 1'
clear_marker; expect_deny 'git commit' "$fakebin:$PATH" 'staged failure'; expect_count 1 staged-fail
printf '%s\n' '  ok staged test failure denies'

clear_index
stage_file README.md 'docs'
clear_marker; expect_allow 'git commit' 0
printf '%s\n' '  ok non-Java commit skips tests'

clear_index
stage_file scripts/test.sh 'printf "%s\\n" pom-only >> "$GATE_MARKER"'
stage_file pom.xml '<project/>'
clear_marker; expect_allow 'git commit' 1 pom-only
printf '%s\n' '  ok pom.xml alone triggers tests'

clear_index
stage_file scripts/test.sh 'printf "%s\\n" index-ok >> "$GATE_MARKER"'
stage_file src/Main.java 'class Main {}'
printf '%s\n' 'broken working tree' >"$repo/scripts/test.sh"
clear_marker; expect_allow 'git commit' 1 index-ok
printf '%s\n' '  ok working tree is ignored'

stage_file scripts/test.sh 'printf "%s\\n" index-fail >> "$GATE_MARKER"; echo staged index is broken; exit 1'
printf '%s\n' 'echo healthy worktree' >"$repo/scripts/test.sh"
clear_marker; expect_deny 'git commit' "$fakebin:$PATH" 'staged index is broken'; expect_count 1 index-fail
printf '%s\n' '  ok broken index denies despite healthy working tree'

clear_index
stage_file src/Main.java 'class Main {}'
clear_marker; expect_deny 'git commit' "$fakebin:$PATH" 'scripts/test.sh'; expect_count 0
printf '%s\n' '  ok missing staged test script denies'

clear_index
stage_file scripts/test.sh 'printf "%s\\n" staged-ok >> "$GATE_MARKER"'
stage_file src/Main.java 'class Main {}'
path_no_docker=$root/no-docker
mkdir -p "$path_no_docker"
for tool in bash git jq python3 grep mktemp tail dirname cat; do
  target=$(command -v "$tool")
  ln -s "$target" "$path_no_docker/$tool"
done
clear_marker; expect_deny 'git commit' "$path_no_docker" 'docker is required'; expect_count 0
printf '%s\n' '  ok missing docker denies'

# Both successful and failed runs must remove their temporary files.
for outcome in success failure; do
  tmp_check=$root/tmp-$outcome
  mkdir -p "$tmp_check"
  clear_index
  if [[ $outcome == success ]]; then
    stage_file scripts/test.sh 'exit 0'
  else
    stage_file scripts/test.sh 'exit 1'
  fi
  stage_file src/Tmp.java 'class Tmp {}'
  printf '{"tool_input":{"command":"git commit"}}' |
    (cd "$repo" && PATH="$fakebin:$PATH" TMPDIR="$tmp_check" GATE_MARKER="$marker" bash "$gate") >/dev/null
  [[ -z $(find "$tmp_check" -mindepth 1 -print -quit) ]] || { printf 'TMPDIR not empty after %s run\n' "$outcome"; exit 1; }
done

git -C "$repo" add scripts/test.sh src/Main.java
tree=$(git -C "$repo" write-tree)
commit=$(printf '%s\n' 'test base' | git -C "$repo" commit-tree "$tree")
git -C "$repo" branch gate-base "$commit"
worktree=$root/worktree
git -C "$repo" worktree add -q -b gate-worktree "$worktree" gate-base
printf '%s\n' 'printf "%s\\n" worktree >> "$GATE_MARKER"' >"$worktree/scripts/test.sh"
printf '%s\n' 'class Linked {}' >"$worktree/src/Linked.java"
git -C "$worktree" add scripts/test.sh src/Linked.java
clear_marker
result=$(printf '{"tool_input":{"command":"git -C %s commit"}}' "$worktree" |
  (cd "$repo" && PATH="$fakebin:$PATH" GATE_MARKER="$marker" bash "$gate"))
[[ $result == '{}' ]] || { printf 'expected linked worktree allow, got %s\n' "$result"; exit 1; }; expect_count 1 worktree
printf '%s\n' '  ok git -C worktree commit target is checked'
rm -f "$worktree/src/Linked.java"
git -C "$worktree" rm --cached -q src/Linked.java
printf '%s\n' 'class X {}' >"$worktree/X.java"
clear_marker
result=$(printf '{"tool_input":{"command":"cd %s && git add X.java && git commit -m x"}}' "$worktree" |
  (cd "$repo" && PATH="$fakebin:$PATH" GATE_MARKER="$marker" bash "$gate"))
[[ $result == *'"permissionDecision":"deny"'* ]] || { printf 'expected worktree untracked Java deny, got %s\n' "$result"; exit 1; }
expect_count 0
rm -f "$worktree/X.java"
printf '%s\n' '  ok compound cd commit checks target worktree untracked Java'
printf '%s\n' 'class MainOnly {}' >"$repo/MainOnly.java"
printf '%s\n' docs >"$worktree/README.md"
git -C "$worktree" add README.md
clear_marker
result=$(printf '{"tool_input":{"command":"cd %s && git add README.md && git commit -m x"}}' "$worktree" |
  (cd "$repo" && PATH="$fakebin:$PATH" GATE_MARKER="$marker" bash "$gate"))
[[ $result == '{}' ]] || { printf 'expected target worktree allow despite main Java, got %s\n' "$result"; exit 1; }
expect_count 0
rm -f "$repo/MainOnly.java" "$worktree/README.md"
git -C "$worktree" rm --cached -q README.md
printf '%s\n' '  ok compound cd commit ignores Java changes in the main worktree'
printf '%s\n' 'class MainParen {}' >"$repo/MainParen.java"
printf '%s\n' docs >"$worktree/README.md"
git -C "$worktree" add README.md
clear_marker
result=$(printf '{"tool_input":{"command":"(cd %s && git add README.md && git commit -m x)"}}' "$worktree" |
  (cd "$repo" && PATH="$fakebin:$PATH" GATE_MARKER="$marker" bash "$gate"))
[[ $result == '{}' ]] || { printf 'expected parenthesized worktree allow, got %s\n' "$result"; exit 1; }
expect_count 0
rm -f "$repo/MainParen.java" "$worktree/README.md"
git -C "$worktree" rm --cached -q README.md
printf '%s\n' '  ok parenthesized cd is scoped to its subshell'
printf '%s\n' 'class AfterParen {}' >"$repo/AfterParen.java"
clear_marker
result=$(printf '{"tool_input":{"command":"(cd %s && git status); git commit -m x"}}' "$worktree" |
  (cd "$repo" && PATH="$fakebin:$PATH" GATE_MARKER="$marker" bash "$gate"))
[[ $result == *'"permissionDecision":"deny"'* ]] || { printf 'expected outside commit to use original cwd, got %s\n' "$result"; exit 1; }
expect_count 0
rm -f "$repo/AfterParen.java"
printf '%s\n' '  ok cd inside parentheses restores the outer cwd'
printf '%s\n' 'class MultiTarget {}' >"$worktree/MultiTarget.java"
printf '%s\n' docs >"$repo/README.md"
git -C "$repo" add README.md
clear_marker
result=$(printf '{"tool_input":{"command":"git -C %s add MultiTarget.java && git -C %s commit -m a; git commit -m b"}}' "$worktree" "$worktree" |
  (cd "$repo" && PATH="$fakebin:$PATH" GATE_MARKER="$marker" bash "$gate"))
[[ $result == *'"permissionDecision":"deny"'* ]] || { printf 'expected multi-commit worktree Java deny, got %s\n' "$result"; exit 1; }
expect_count 0
rm -f "$worktree/MultiTarget.java" "$repo/README.md"
git -C "$repo" rm --cached -q README.md
printf '%s\n' '  ok every commit target is checked'
clear_marker; expect_allow 'git status' 0
clear_marker; expect_allow 'echo \"git commit\"' 0
clear_marker; expect_allow 'git log --grep commit' 0
printf '%s\n' '  ok non-commit command skips gate'

clear_index
stage_file scripts/test.sh 'printf "%s\\n" table >> "$GATE_MARKER"'
stage_file src/Table.java 'class Table {}'
for command_text in 'VAR=x git commit' 'env git commit' 'git -c user.name=x commit' 'git status; git commit'; do
  clear_marker
  expect_deny "$command_text" "$fakebin:$PATH" 'Run git add first, then run git commit by itself.'
  expect_count 0
 done
for command_text in "bash -c 'git commit -m x'" 'timeout 60 git commit -m x' 'out="$(git commit -m x 2>&1)"' 'git commit -m "$(git add src/Table.java)"' 'git commit -m x; git commit -m y'; do
  clear_marker
  expect_deny "$command_text" "$fakebin:$PATH" 'Run git add first, then run git commit by itself.'
  expect_count 0
done
printf '%s\n' '  ok wrapped and nested commits deny Java changes'
for command_text in 'git commit -m x>/dev/null' $'# commit the change\ngit commit -m x' 'git commit --fixup "$(git rev-parse HEAD)"' 'git commit -m x && git status'; do
  clear_marker; expect_allow "$command_text" 1 table
done
clear_marker; expect_allow 'git -C . commit' 1 table
printf '%s\n' '  ok same-repo -C commit checks and compound shapes deny Java changes'
clear_marker; expect_allow 'git commit -m "a; b && c"' 1 table
clear_marker; expect_allow 'git commit -m "$(cat <<'\''EOF'\''
message
EOF
)"' 1 table
clear_marker; expect_allow 'git commit -m x 2>&1 | tail -3' 1 table
printf '%s\n' '  ok commit message syntax and tail pipe count as a single commit'

rm -f "$repo/src/Table.java"
rm -f "$repo/src/Main.java" "$repo/src/Tmp.java" "$repo/pom.xml"
clear_index
stage_file scripts/test.sh 'printf "%s\\n" dirty >> "$GATE_MARKER"'
stage_file README.md 'docs'
printf '%s\n' 'class Dirty {}' >"$repo/src/Dirty.java"
clear_marker; expect_deny 'cd . && git commit' "$fakebin:$PATH" 'Run git add first, then run git commit by itself.'; expect_count 0
rm -f "$repo/src/Dirty.java"
clear_marker; expect_allow 'git add README.md && git commit' 0
printf '%s\n' 'class Control {}' >"$repo/src/Control.java"
for command_text in 'if true; then git commit; fi' 'while false; do git commit; done' '{ git commit; }' '! git commit'; do
  clear_marker
  expect_deny "$command_text" "$fakebin:$PATH" 'Run git add first, then run git commit by itself.'
  expect_count 0
done
rm -f "$repo/src/Control.java"
printf '%s\n' '  ok shell control forms make commit compound'
printf '%s\n' 'class Fallback {}' >"$repo/src/Fallback.java"
for command_text in 'cd ~/x && git commit' 'cd "$DIR" && git commit' 'cd $(pwd) && git commit' 'cd - && git commit' 'cd missing-dir && git commit'; do
  clear_marker
  expect_deny "$command_text" "$fakebin:$PATH" 'Run git add first, then run git commit by itself.'
  expect_count 0
done
rm -f "$repo/src/Fallback.java"
printf '%s\n' '  ok unresolved cd commit checks fallback worktrees'
printf '%s\n' 'class Untracked {}' >"$repo/src/Untracked.java"
clear_marker; expect_deny 'git add README.md && git commit' "$fakebin:$PATH" 'Run git add first, then run git commit by itself.'; expect_count 0
rm -f "$repo/src/Untracked.java"
printf '%s\n' 'class WorktreeOnly {}' >"$repo/src/WorktreeOnly.java"
clear_marker; expect_allow 'git commit' 0
rm -f "$repo/src/WorktreeOnly.java"
clear_marker; expect_allow 'git status; git commit' 0

other=$root/other
mkdir -p "$other"
git -C "$other" init -q
mkdir -p "$other/scripts"
printf '#!/bin/sh\nprintf other-run >> "%s"\n' "$marker" >"$other/scripts/test.sh"
chmod +x "$other/scripts/test.sh"
printf '%s\n' 'class Other {}' >"$repo/src/Other.java"
git -C "$repo" add src/Other.java
clear_marker; expect_allow "git -C $other commit" 0
result=$(printf '{"tool_input":{"command":"git commit"}}' | (cd "$other" && PATH="$fakebin:$PATH" GATE_MARKER="$marker" bash "$gate"))
[[ $result == '{}' ]] || { printf 'expected plain other repo skip, got %s\n' "$result"; exit 1; }
[[ ! -e $marker ]] || { printf 'other repository test ran\n'; exit 1; }
clear_marker
result=$(printf '{"tool_input":{"command":"git -C %s commit"}}' "$repo" | (cd "$other" && PATH="$fakebin:$PATH" GATE_MARKER="$marker" bash "$gate"))
[[ $result == '{}' ]] || { printf 'expected own repo target allow, got %s\n' "$result"; exit 1; }
expect_count 1 dirty
printf '%s\n' '  ok other repo is ignored and git -C own repo is checked'

path_no_jq=$root/no-jq
mkdir -p "$path_no_jq"
for tool in bash python3 git; do ln -s "$(command -v "$tool")" "$path_no_jq/$tool"; done
set +e
result=$(printf '{"tool_input":{"command":"git commit"}}' | (cd "$repo" && PATH="$path_no_jq" bash "$gate") 2>"$root/no-jq.err")
rc=$?
set -e
[[ $rc == 2 && $(cat "$root/no-jq.err") == *jq* ]] || { printf 'missing jq did not exit 2: rc=%s\n' "$rc"; exit 1; }
printf '%s\n' '  ok missing jq exits 2'
result=$(jq -nc --arg command 'git commit "unterminated' '{tool_input:{command:$command}}' | (cd "$repo" && PATH="$fakebin:$PATH" bash "$gate"))
[[ $result == *'"permissionDecision":"deny"'* ]] || { printf 'parse error did not deny: %s\n' "$result"; exit 1; }
printf '%s\n' '  ok parser failure denies commit-like command'

printf 'x = 1\n' >"$repo/.claude/hooks/lib/shell_segments.py"
clear_marker; expect_deny 'git commit -m x' "$fakebin:$PATH" 'could not safely parse'; expect_allow 'ls' 0
cp "$hook_dir/lib/shell_segments.py" "$repo/.claude/hooks/lib/shell_segments.py"
printf '%s\n' '  ok a parser without commands() denies instead of allowing'

clear_index
stage_file scripts/test.sh 'sleep 20'
stage_file src/Timeout.java 'class Timeout {}'
clear_marker
result=$(printf '{"tool_input":{"command":"git commit"}}' | (cd "$repo" && PATH="$fakebin:$PATH" JAVA_GATE_TIMEOUT=1 GATE_MARKER="$marker" bash "$gate"))
[[ $result == *'"permissionDecision":"deny"'* && $result == *'Run scripts/test.sh once first'* ]] || { printf 'timeout did not deny with dependency reason: %s\n' "$result"; exit 1; }
printf '%s\n' '  ok test timeout denies'

# A list longer than a pipe holds, with a match in its first line: grep -q would leave before the writer ends.
clear_index
stage_file scripts/test.sh 'printf "%s\\n" long-list >> "$GATE_MARKER"'
mkdir -p "$repo/long"
(cd "$repo/long" && printf 'A%0100d.java\n' $(seq 2000) | xargs touch)
clear_marker; expect_deny 'cd . && git commit' "$fakebin:$PATH" 'Run git add first, then run git commit by itself.'; expect_count 0
git -C "$repo" add long
clear_marker; expect_allow 'git commit' 1 long-list
rm -rf "$repo/long"
printf '%s\n' '  ok a long list of changes does not hide Java files'
