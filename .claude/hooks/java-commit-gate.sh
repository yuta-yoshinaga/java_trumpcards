#!/usr/bin/env bash
# Check Java commits using the staged index.
set -uo pipefail
for tool in jq python3; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    printf 'java-commit-gate: %s is required\n' "$tool" >&2
    exit 2
  fi
done
hook_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
repo_root=$(cd "$hook_dir/../.." && pwd)
common_dir=$(git -C "$repo_root" -c core.fsmonitor=false rev-parse --path-format=absolute --git-common-dir 2>/dev/null) || exit 2
payload=$(cat)
cmd=$(printf '%s' "$payload" | jq -r '.tool_input.command // ""')
parsed=$(python3 -I -B - "$cmd" "$hook_dir/lib/shell_segments.py" "$repo_root" "$common_dir" <<'PY'
import importlib.util, os, re, subprocess, sys
command, parser_path, root, own_common = sys.argv[1:]
own_common = os.path.realpath(own_common)
start = os.getcwd()
try:
    spec = importlib.util.spec_from_file_location('shell_segments', parser_path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    calls = module.commands(command, start)
except Exception:
    print('parse-error' if 'git' in command and 'commit' in command else 'none')
    raise SystemExit

def common(directory, opts):
    try:
        p = subprocess.run(['git', *opts, '-c', 'core.fsmonitor=false', 'rev-parse', '--path-format=absolute', '--git-common-dir'], cwd=directory, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
        return os.path.realpath(p.stdout.strip()) if p.returncode == 0 else None
    except OSError: return None

# These neither stage nor change a file, so they may stand beside a single commit.
harmless = {'cat', 'date', 'echo', 'grep', 'head', 'printf', 'tail'}
harmless_git = {'diff', 'log', 'ls-files', 'rev-parse', 'show', 'status'}

def is_harmless(name, args, cwd):
    return name in harmless or name == 'git' and module.git_call(args, cwd)[1] in harmless_git

# commit-sanity.sh refuses -a and paths, which would commit more than the index.
leading = re.match(r'(\s|#[^\n]*\n)*git\s', command)
commits = []
for position, (name, args, cwd) in enumerate(calls):
    if name != 'git': continue
    directory, subcommand, _ = module.git_call(args, cwd)
    if subcommand != 'commit': continue
    opts, only_directory, i = [], True, 0
    while i < len(args) and args[i].startswith('-'):
        if args[i] == '-C': i += 2; continue
        only_directory = False
        if args[i] in ('--git-dir', '--work-tree') and i + 1 < len(args): opts += args[i:i + 2]
        elif args[i].startswith(('--git-dir=', '--work-tree=')): opts.append(args[i])
        i += 2 if args[i] in ('-c', '--git-dir', '--work-tree', '--namespace', '--exec-path') else 1
    target = common(directory, opts)
    if target is not None and target != own_common: continue
    commits.append((position, directory, only_directory, target))
if not commits:
    print('none')
elif (len(commits) == 1 and commits[0][0] == 0 and commits[0][2] and commits[0][3] is not None
      and leading and all(is_harmless(*call) for call in calls[1:])):
    # The source starts with this commit, so no wrapper, cd or git add runs before it.
    print('single\t' + commits[0][1])
else:
    print('compound')
    candidates = []
    for _, directory, _, target in commits: candidates += [directory] if target else [root, start]
    for directory in dict.fromkeys(candidates): print(directory)
PY
)
if [[ $parsed == parse-error || -z $parsed ]]; then
  jq -nc '{hookSpecificOutput:{hookEventName:"PreToolUse",permissionDecision:"deny",permissionDecisionReason:"Blocked: could not safely parse a command containing git and commit."}}'
  exit 0
fi
first_line=${parsed%%$'\n'*}
mode=${first_line%%$'\t'*}
if [[ $mode != none && $mode != compound && $mode != single ]]; then
  jq -nc '{hookSpecificOutput:{hookEventName:"PreToolUse",permissionDecision:"deny",permissionDecisionReason:"Blocked: could not safely parse a command containing git and commit."}}'
  exit 0
fi
[[ $parsed == none ]] && { echo '{}'; exit 0; }
if [[ $mode == compound ]]; then
  changed=''
  while IFS= read -r target; do
    [[ -n $target ]] || continue
    if git -C "$target" rev-parse --show-toplevel >/dev/null 2>&1; then
      changed+=$(git -C "$target" -c core.fsmonitor=false diff --name-only; git -C "$target" -c core.fsmonitor=false diff --cached --name-only; git -C "$target" -c core.fsmonitor=false ls-files --others --exclude-standard)
      changed+=$'\n'
    fi
  done < <(printf '%s\n' "$parsed" | tail -n +2)
  # No pipe into grep -q: it leaves at the first match, and pipefail turns the writer's broken pipe into "no match".
  if grep -qE '(^|/)([^/]+\.java|pom\.xml)$' <<<"$changed"; then
    jq -nc '{hookSpecificOutput:{hookEventName:"PreToolUse",permissionDecision:"deny",permissionDecisionReason:"Blocked: Java changes require staging first. Run git add first, then run git commit by itself."}}'
  else echo '{}'; fi
  exit 0
fi
IFS=$'\t' read -r _ target <<<"$parsed"
staged=$(git -C "$target" -c core.fsmonitor=false diff --cached --name-only)
if ! grep -qE '(^|/)([^/]+\.java|pom\.xml)$' <<<"$staged"; then echo '{}'; exit 0; fi

deny() { jq -nc --arg reason "$1" '{hookSpecificOutput:{hookEventName:"PreToolUse",permissionDecision:"deny",permissionDecisionReason:$reason}}'; }
if ! command -v docker >/dev/null 2>&1; then deny 'Blocked: docker is required to run the staged Java tests.'; exit 0; fi
if ! git -C "$target" -c core.fsmonitor=false cat-file -e :scripts/test.sh 2>/dev/null; then deny 'Blocked: the staged index must include scripts/test.sh so its tests can run.'; exit 0; fi
tmp_dir=$(mktemp -d) || { deny 'Blocked: could not create a temporary staged workspace.'; exit 0; }
test_out=$(mktemp) || { rm -rf "$tmp_dir"; deny 'Blocked: could not capture staged test output.'; exit 0; }
trap 'rm -rf "$tmp_dir"; rm -f "$test_out"' EXIT
if ! git -C "$target" checkout-index -a --prefix="$tmp_dir/"; then deny 'Blocked: could not write the staged index to a temporary workspace.'; exit 0; fi
(cd "$tmp_dir" && timeout --kill-after=10 "${JAVA_GATE_TIMEOUT:-240}" bash scripts/test.sh) >"$test_out" 2>&1
test_rc=$?
if [[ $test_rc -eq 124 || $test_rc -eq 137 ]]; then deny 'Blocked: staged Java tests timed out. Run scripts/test.sh once first to download dependencies.'
elif [[ $test_rc -ne 0 ]]; then tail_text=$(tail -n 30 "$test_out"); deny "Staged scripts/test.sh failed (exit ${test_rc}):"$'\n'"${tail_text}"
else echo '{}'; fi
