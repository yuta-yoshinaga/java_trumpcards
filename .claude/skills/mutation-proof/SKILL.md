---
name: mutation-proof
description: Check that a focused Java test detects a one-literal mutation and restore the source bytes exactly.
allowed-tools: Read, Grep, Glob, Bash
argument-hint: "<file> <old-literal> <new-literal> -- <test command...>"
---

# Mutation Proof

Use a small change that should break a real assertion. For example, in `src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/BlackJack.java`, change the score threshold from 17 to 16, then run `scripts/test.sh BlackJackTest`:

```bash
bash .claude/skills/mutation-proof/scripts/mutate.sh src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/BlackJack.java 'if (score < 17) {' 'if (score < 16) {' -- scripts/test.sh BlackJackTest
```

The old literal must occur exactly once. The script restores the original bytes, including CRLF, before the baseline run. It reads the final Surefire summary line. `PROVEN` requires a nonzero mutated run with at least one failure or error and a successful restored run. Passing mutation is `NOT PROVEN`; no summary or zero tests is `INCONCLUSIVE`; failed restoration test is `BROKEN BASELINE`. All outcomes except `PROVEN` exit 1. An ambiguous literal exits 3 without editing the file.
