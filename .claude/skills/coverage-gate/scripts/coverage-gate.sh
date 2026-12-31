#!/usr/bin/env bash
set -uo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)
cd "$root"
base=${1:-develop}
if ! git rev-parse --verify --quiet "${base}^{commit}" >/dev/null; then echo "coverage-gate: base ref does not exist: $base" >&2; exit 2; fi
changed=$({ git diff --name-only "${base}...HEAD"; git diff --name-only; git diff --cached --name-only; git ls-files --others --exclude-standard; } | sort -u)
files=$(printf '%s\n' "$changed" | awk '/^src\/jp\/gr\/java_conf\/yuta_yoshinaga\/java_trumpcards\/[^/]+\.java$/ && $0 !~ /\/BlackJackMain\.java$/')
if [[ -z $files ]]; then echo 'coverage-gate: no changed classes'; exit 0; fi
csv=${COVERAGE_CSV:-$root/target/site/jacoco/jacoco.csv}
if [[ -z ${COVERAGE_CSV:-} ]]; then
  rm -f "$root/target/site/jacoco/jacoco.csv"
  "$root/scripts/test.sh" || { echo 'coverage-gate: tests failed' >&2; exit 1; }
fi
if [[ ! -f $csv ]]; then echo "coverage-gate: JaCoCo CSV not found: $csv" >&2; exit 1; fi
python3 -I - "$files" "$csv" "$root" <<'PY'
import csv, pathlib, re, sys
files, csv_path, root = sys.argv[1:]
rows = {}
try:
    with open(csv_path, newline='', encoding='utf-8') as f:
        for row in csv.DictReader(f): rows[row['CLASS']] = row
except (OSError, KeyError, csv.Error) as e:
    print(f'coverage-gate: invalid JaCoCo CSV: {e}', file=sys.stderr); sys.exit(1)
failed = False
for rel in files.splitlines():
    if not rel: continue
    p = pathlib.Path(root, rel)
    if not p.exists(): continue
    package = p.parent.as_posix().removeprefix(root + '/')
    name = p.stem
    row = rows.get(name)
    if row is None:
        source = p.read_text(encoding='utf-8', errors='replace')
        if re.search(r'\binterface\s+' + re.escape(name) + r'\b', source):
            print(f'{rel}: no statements'); continue
        print(f'{rel}: missing from JaCoCo CSV'); failed = True; continue
    covered, missed = int(row['LINE_COVERED']), int(row['LINE_MISSED'])
    total = covered + missed
    if total == 0:
        print(f'{rel}: no statements'); continue
    pct = covered * 100 / total
    print(f'{rel}: {pct:.2f}% ({covered}/{total} lines)')
    if pct < 80: failed = True
sys.exit(1 if failed else 0)
PY
