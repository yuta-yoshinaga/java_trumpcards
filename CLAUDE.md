# Java TrumpCards

## Overview

A Java 25 command-line Blackjack game. The host needs Docker, `jq`, and Python 3; Java and Maven are not required. Maven dependencies are cached under `~/.cache/java_trumpcards` (set `XDG_CACHE_HOME` to change the cache root).

## Requirements

- Docker runs Maven in `maven:3-eclipse-temurin-25` and provides the Java 25 runtime for the game.
- `jq` and Python 3 are used by repository hooks and shared-hook checks.

## Commands

```sh
scripts/test.sh [Class | Class#method]
scripts/mvn.sh <Maven arguments>
scripts/hooks-test.sh
scripts/check.sh
scripts/shared-hooks.sh sync <sha> | check
scripts/mvn.sh compile
docker run --rm -it -v "$PWD/target/classes:/app:ro" eclipse-temurin:25-jdk java -cp /app jp.gr.java_conf.yuta_yoshinaga.java_trumpcards.BlackJackMain
```

Compile before starting the game with Docker. `scripts/test.sh` runs all tests when no selector is given.

## Architecture

- `Card` stores a card's suit, value, and draw state.
- `Player` stores a player's hand and its card count.
- `TrumpCards` creates and manages the deck, shuffles it with `Collections.shuffle`, and deals cards.
- `BlackJack` owns the player, dealer, and deck; it initializes rounds, handles hit and stand, scores hands, and judges results.
- `BlackJackMain` is the command-line entry point. It reads hit, stand, reset, and quit commands and displays game status.

## Testing

- Put tests under `test/`, in the same package as the production class, and name them `*Test.java`.
- This location keeps tests outside `src/jp/gr/java_conf/yuta_yoshinaga/java_trumpcards/`, which `deploy.yml` counts as a major version change when files are added or changed.
- Avoid depending on shuffle order. Set hands and decks directly with `setCards`, `setDeck`, and related count setters; `BlackJackTest.game()` is an example.
- Aim for at least 80% line coverage for each changed class. `BlackJackMain` is excluded because it uses `Scanner` and `System.exit`.
- Existing tests record current behavior. Change their expected values only when the behavior is meant to change.
- `judgesTheGame` records that a player-only natural 21 wins, while a dealer-only natural 21 ties when the player has a 3-or-more-card 21. Whether this behavior is intended is unconfirmed.

## File care

- Java files in `src/` use CRLF line endings and tabs. Preserve both. New files use LF.
- `docs/` is generated Doxygen HTML published by GitHub Pages from `master`. `docs/`, `Doxygen/`, and `bin/` contain generated files; do not edit them by hand. Maven output goes to `target/`; `bin/` is not used.
- Files in the shared-hooks manifest are copies from `go_trumpcards`. Fix them in the source repository, then run `scripts/shared-hooks.sh sync <sha>`.
- Keep Java-specific checks in `.claude/hooks/java-commit-gate.sh`.

## Git workflow

- `develop` is the default branch and pull request target.
- `java-commit-gate.sh` checks the staged index when a command runs `git commit` by itself. If staged Java files or `pom.xml` are present, it copies the staged index to a temporary directory and runs `scripts/test.sh` there; Docker is required. Compound commit commands are blocked when Java changes are staged or unstaged, so stage changes and run the commit command by itself.
- `dele-receipt` does not check Java changes and still reports `ok`. Run `scripts/check.sh` after a delegated change.
- Renovate opens pull requests against `develop` every Monday from 00:00 to 09:00 Asia/Tokyo, waits 7 days after release, and never automerges. JDK versions in `scripts/mvn.sh` (`jdk`), `pom.xml` (`release`), and `CLAUDE.md` must be changed together by hand; Renovate does not check them. Updates to `deploy.yml` and `codeql-analysis.yml` cannot be tested by CI, so Renovate opens a separate pull request for them.
- `develop` and `master` are protected by GitHub rulesets; they cannot be deleted, force-pushed, or changed without a pull request.
- Pushes, pull request creation, and merges require the user's explicit instruction in the current session.

## Commit message format

Use Conventional Commits: `<type>[optional scope]: <description>`. Keep the description short, lowercase, imperative, and without a period. Common types include `feat`, `fix`, `docs`, `refactor`, `test`, and `chore`.

## Core principles

- Keep changes focused and investigate the cause of a bug.
- Add or update unit tests alongside implementation changes.
- Keep tests deterministic and compare expected values directly.
- Use Java 25 syntax and APIs.

## Skill routing

- Coverage work: `coverage-gate` skill.
- Preparing or landing a pull request: `land-pr` skill.
- Proving a test catches a regression: `mutation-proof` skill.
- Reviewing tests for assertions that do not check behavior: `vacuous-test-hunter` agent.
- Java-specific rules: `.claude/rules/java.md`.
