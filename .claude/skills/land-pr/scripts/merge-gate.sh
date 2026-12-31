#!/usr/bin/env bash
set -uo pipefail
pr=${1:?usage: merge-gate.sh <pr-number> [expected-head-sha]}
expected=${2:-$(git rev-parse HEAD 2>/dev/null)}
fail=0
say() { printf '  %-6s %s\n' "$1" "$2"; }
echo "merge gate: PR #$pr"
if ! head=$(gh pr view "$pr" --json headRefOid --jq .headRefOid 2>/dev/null); then say FAIL 'cannot read PR head (gh command failed)'; exit 1; fi
if [ -n "$head" ] && [ "$head" = "$expected" ]; then say ok "head matches ($head)"; else say FAIL "PR head '$head' != expected '$expected'"; fail=1; fi
if ! checks=$(gh pr checks "$pr" --json bucket,name 2>/dev/null); then say FAIL 'cannot read checks (gh command failed)'; echo 'VERDICT: BLOCKED'; exit 1; fi
if ! parsed=$(printf '%s' "$checks" | python3 -I -c 'import json,sys
# Renovate holds this check until an update is old enough; it only affects Renovate merges.
c=[x for x in json.load(sys.stdin) if not (x.get("name")=="renovate/stability-days" and x.get("bucket")=="pending")]
pending=sum(x.get("bucket")=="pending" for x in c)
failing=", ".join(x.get("name","") for x in c if x.get("bucket") not in ("pass","skipping","pending"))
missing=[n for n in ("Hook Tests","Java Tests","Deploy Image","Browser Tests") if not any(x.get("name")==n and x.get("bucket")=="pass" for x in c)]
print(pending); print(failing); print(", ".join(missing))' 2>/dev/null); then say FAIL 'cannot parse checks returned by gh'; echo 'VERDICT: BLOCKED'; exit 1; fi
pending=$(printf '%s\n' "$parsed" | sed -n '1p'); failing=$(printf '%s\n' "$parsed" | sed -n '2p'); missing=$(printf '%s\n' "$parsed" | sed -n '3p')
if [ "$pending" = 0 ]; then say ok 'no pending checks'; else say FAIL "$pending check(s) pending -- wait for them to finish"; fail=1; fi
if [ -z "$failing" ]; then say ok 'no failing, cancelled, or unknown checks'; else say FAIL "failing/cancelled/unknown: $failing"; fail=1; fi
if [ -z "$missing" ]; then say ok 'required checks passed: Hook Tests, Java Tests, Deploy Image, Browser Tests'; else say FAIL "required check(s) missing or not passing: $missing"; fail=1; fi
if ! comments=$(gh pr view "$pr" --json comments --jq '[.comments[]]|length' 2>/dev/null); then say FAIL 'cannot retrieve review comments'; fail=1; else say note "$comments review comment(s) -- read them all"; fi
if ! reviews=$(gh pr view "$pr" --json reviews --jq '[.reviews[]]|length' 2>/dev/null); then say FAIL 'cannot retrieve PR reviews'; fail=1; else say note "$reviews PR review(s) -- read their bodies"; fi
if ! gh api "repos/{owner}/{repo}/pulls/$pr/comments" --jq '.[]|"  inline: \(.path):\(.line // "outdated") \(.user.login)"' 2>/dev/null; then say FAIL 'cannot retrieve inline review comments'; fail=1; fi
if [ "$fail" -ne 0 ]; then echo 'VERDICT: BLOCKED'; exit 1; fi
echo 'VERDICT: gate passed -- report result; merge only on explicit current-session instruction'
