#!/usr/bin/env bash
# Check the page, blackjack game flow, cache and security headers, and shutdown.
# Usage: smoke-image.sh <image>
set -euo pipefail

image=${1:?Usage: smoke-image.sh <image>}
id=''
cookie=''
cleanup() {
  local rc=$?
  if [[ $rc -ne 0 && -n $id ]]; then docker logs "$id" >&2 || true; fi
  if [[ -n $cookie ]]; then rm -f "$cookie"; fi
  if [[ -n $id ]]; then docker rm -f "$id" >/dev/null 2>&1 || true; fi
  exit "$rc"
}
trap cleanup EXIT
fail() { echo "smoke-image: $1" >&2; exit 1; }

id=$(docker run -d --tmpfs /tmp:mode=1777 --memory=512m --cpus=0.5 -p 127.0.0.1::8080 "$image")
base="http://$(docker port "$id" 8080/tcp | head -n 1)"
cookie=$(mktemp)
get_with_retry() { curl -fsS --max-time 10 --retry 10 --retry-delay 1 --retry-all-errors "$@"; }

page=$(get_with_retry -c "$cookie" -b "$cookie" "$base/")
[[ $page == *'./js/func.js'* ]] || fail 'root page contains ./js/func.js'
files=$(printf '%s' "$page" | grep -oE '(href|src)="[^"#]+"' | cut -d'"' -f2)
[[ -n $files ]] || fail 'root page names its files'
while IFS= read -r file; do
  file_status=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "$base/${file#./}")
  [[ $file_status == 200 ]] || fail "$file on the root page returns 200, not $file_status"
done <<< "$files"
script_headers=$(mktemp)
script=$(curl -fsS --max-time 10 -D "$script_headers" "$base/js/func.js")
[[ $script == *FrontController* ]] || fail 'js/func.js contains FrontController'
image_status=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "$base/images/z01.png")
[[ $image_status == 200 ]] || fail 'images/z01.png returns 200'
[[ $(curl -sSI --max-time 10 "$base/" | tr -d '\r' | grep -i '^cache-control:' | tail -n 1) == 'Cache-Control: no-cache' ]] || fail 'root has Cache-Control: no-cache'
grep -qi '^cache-control: no-cache' "$script_headers" || fail 'js/func.js has Cache-Control: no-cache'
last_modified=$(tr -d '\r' < "$script_headers" | awk 'BEGIN{IGNORECASE=1} /^Last-Modified:/ {sub(/^[^:]*: /, ""); print; exit}')
[[ -n $last_modified && $last_modified != *'1980'* ]] || fail 'js/func.js Last-Modified is not 1980'
rm -f "$script_headers"

for request in 'GET /' 'GET /js/func.js' 'POST /FrontController'; do
  read -r method path <<< "$request"
  if [[ $method == POST ]]; then
    headers=$(curl -sS --max-time 10 -D - -o /dev/null -c "$cookie" -b "$cookie" -d 'func=state' "$base$path")
  else
    headers=$(curl -sS --max-time 10 -D - -o /dev/null "$base$path")
  fi
  printf '%s\n' "$headers" | tr -d '\r' | grep -qix 'X-Content-Type-Options: nosniff' || fail "$path has X-Content-Type-Options: nosniff"
  printf '%s\n' "$headers" | tr -d '\r' | grep -qix 'Referrer-Policy: same-origin' || fail "$path has Referrer-Policy: same-origin"
done

bet=$(curl -fsS --max-time 10 -c "$cookie" -b "$cookie" -d 'func=bet&amount=100' "$base/FrontController")
printf '%s' "$bet" | python3 -I -c 'import json,sys
x=json.load(sys.stdin)["game"]
ok=x["phase"] in (3,4,5) and (x["phase"] == 5 or (len(x["dealer"]["cards"]) == 1 and x["dealer"]["score"] == 0))
sys.exit(0 if ok else 1)' || fail 'bet returns a valid round state'
phase=$(printf '%s' "$bet" | python3 -I -c 'import json,sys; print(json.load(sys.stdin)["game"]["phase"])')
if [[ $phase == 3 ]]; then
  reply=$(curl -fsS --max-time 10 -c "$cookie" -b "$cookie" -d 'func=declineinsurance' "$base/FrontController")
  phase=$(printf '%s' "$reply" | python3 -I -c 'import json,sys; print(json.load(sys.stdin)["game"]["phase"])')
fi
if [[ $phase == 4 ]]; then
  reply=$(curl -fsS --max-time 10 -c "$cookie" -b "$cookie" -d 'func=stand' "$base/FrontController")
else
  reply=${reply:-$bet}
fi
printf '%s' "$reply" | python3 -I -c 'import json,sys
x=json.load(sys.stdin)["game"]
ok=x["phase"] == 5 and len(x["dealer"]["cards"]) >= 2
sys.exit(0 if ok else 1)' || fail 'stand or insurance decline returns a completed game state'
missing_bet_status=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' -c "$cookie" -b "$cookie" -d 'func=bet' "$base/FrontController")
[[ $missing_bet_status == 400 ]] || fail 'bet without amount returns 400'
unknown_status=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' -c "$cookie" -b "$cookie" -d 'func=unknown' "$base/FrontController")
[[ $unknown_status == 400 ]] || fail 'unknown func returns 400'
external_status=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' -c "$cookie" -b "$cookie" -H 'Origin: https://example.com' -d 'func=reset' "$base/FrontController")
[[ $external_status == 403 ]] || fail 'external Origin reset returns 403'
local_status=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' -c "$cookie" -b "$cookie" -H "Origin: $base" -d 'func=reset' "$base/FrontController")
[[ $local_status == 200 ]] || fail 'same Host Origin reset returns 200'
set_cookie=$(tr -d '\r' < "$cookie" | grep '^#HttpOnly_' | tail -n 1 || true)
[[ -n $set_cookie ]] || fail 'session cookie includes HttpOnly'
# Capture response headers to verify cookie attributes on a newly issued session.
cookie_headers=$(mktemp)
fresh_cookie=$(mktemp)
curl -fsS --max-time 10 -D "$cookie_headers" -c "$fresh_cookie" -b "$fresh_cookie" -d 'func=reset' "$base/FrontController" >/dev/null
plain_cookie=$(tr -d '\r' < "$cookie_headers" | grep -i '^Set-Cookie: JSESSIONID=' | head -n 1)
[[ $plain_cookie == *HttpOnly* && $plain_cookie == *SameSite=Lax* && $plain_cookie != *Secure* ]] || fail 'plain session cookie has HttpOnly and SameSite=Lax without Secure'
rm -f "$cookie_headers" "$fresh_cookie"
forwarded_headers=$(mktemp)
forwarded_cookie=$(mktemp)
curl -fsS --max-time 10 -D "$forwarded_headers" -c "$forwarded_cookie" -b "$forwarded_cookie" -H 'X-Forwarded-Proto: https' -d 'func=reset' "$base/FrontController" >/dev/null
forwarded_set_cookie=$(tr -d '\r' < "$forwarded_headers" | grep -i '^Set-Cookie: JSESSIONID=' | head -n 1)
[[ $forwarded_set_cookie == *HttpOnly* && $forwarded_set_cookie == *SameSite=Lax* && $forwarded_set_cookie == *Secure* ]] || fail 'forwarded session cookie has Secure'
rm -f "$forwarded_cookie" "$forwarded_headers"

start_time=$(date +%s)
docker stop --time 10 "$id" >/dev/null
elapsed=$(( $(date +%s) - start_time ))
[[ $elapsed -le 10 ]] || fail 'container stops within 10 seconds'
exit_code=$(docker inspect -f '{{.State.ExitCode}}' "$id")
[[ $exit_code != 137 ]] || fail 'container exits without SIGKILL'
echo "$image passed the image smoke check"
