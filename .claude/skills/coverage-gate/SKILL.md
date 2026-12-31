---
name: coverage-gate
description: Check JaCoCo line coverage for changed Java classes.
allowed-tools: Read, Grep, Glob, Bash
argument-hint: "[base-ref]"
---

# Coverage Gate

Run `bash .claude/skills/coverage-gate/scripts/coverage-gate.sh [base-ref]`. The default base is `develop`.

Only changed `src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/*.java` classes are checked. `BlackJackMain.java` is excluded because it is the interactive entry point and uses `Scanner` and `System.exit`, which are not suitable for this coverage gate. Changed files include base to HEAD, the worktree, the index, and untracked files. Deleted classes are skipped. Each class needs at least 80% JaCoCo line coverage. Interfaces without executable lines pass as `no statements`; another class missing from the CSV fails.

The gate runs `scripts/test.sh` once, then reads `target/site/jacoco/jacoco.csv`. Set `COVERAGE_CSV` to read a prepared CSV without running tests. A missing base exits 2; failed tests or coverage below 80% exits 1.
