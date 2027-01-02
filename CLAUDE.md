# Java TrumpCards

## Overview

A Java 25 Blackjack game with a command-line version and a browser version. The host needs Docker, `jq`, and Python 3; Java and Maven are not required. Maven dependencies are cached under `~/.cache/java_trumpcards` (set `XDG_CACHE_HOME` to change the cache root).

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
docker build -t java_trumpcards . && scripts/smoke-image.sh java_trumpcards
docker run --rm -p 8080:8080 java_trumpcards
docker run --rm -it -v "$PWD/target/classes:/app:ro" eclipse-temurin:25-jdk java -cp /app jp.gr.java_conf.yuta_yoshinaga.java_trumpcards.BlackJackMain
```

Compile before starting the command-line game with Docker. `docker run -p 8080:8080` serves the browser version at http://localhost:8080/. `scripts/test.sh` runs all tests when no selector is given.

## Architecture

- `Card` stores a card's suit, value, and draw state.
- `Player` stores a player's hand and its card count.
- `TrumpCards` creates and manages the deck, shuffles it with `Collections.shuffle`, and deals cards.
- `BlackJack` owns the player, dealer, and deck; it initializes rounds, handles hit and stand, scores hands, and judges results.
- `BlackJackMain` is the command-line entry point. It reads hit, stand, reset, and quit commands and displays game status.
- `FrontController` keeps a `BettingGame` in the session and accepts only `state`, `reset`, `bet`, `hit`, `stand`, `doubledown`, `split`, `surrender`, `insurance`, and `declineinsurance`. Unknown funcs and bets without an integer amount return 400. A missing game starts a new game without carrying out the command and sets `gameLost` when the browser had a session or asked for anything other than state. Reset during a round changes nothing.
- `BettingGame` returns its engine reply inside the servlet envelope. The reply leaves out the dealer's second card and score until the round ends, so never turn `BettingBlackJack` or cards into JSON directly, never pass on a func that is not in the list, and never put a game in a cookie. The Betting classes are used by the page, not by the command-line game. The page does not offer table settings, side bets, several starting hands, hints, counting, or computer players yet.
- `BlackJack`, `Player`, and `TrumpCards` belong to the command-line game.
- The image runs the WAR on the official `tomcat` image. The `Dockerfile` edits its `server.xml`: the port comes from `PORT`, as Render requires. A new Tomcat line also changes `jakarta.servlet-api` in `pom.xml`, so Renovate does not open major Tomcat updates.
- `CrossSiteFilter`, `NoCacheFilter`, `SecureHeadersFilter`, and `SessionCookieListener` protect requests and set headers.
- `WebContent/` is the page. `js/func.js` only draws replies; rules stay in Java. jQuery, Bootstrap, and Bootswatch are WebJars; their versions are set in `pom.xml` properties and substituted into `index.html` during the Maven build, so opening the source file directly does not work. Card images are CC0 copies from `go_trumpcards`; record the source and license of any image in `WebContent/images/README.md`.

## Testing

- Put tests under `test/`, in the same package as the production class, and name them `*Test.java`.
- Avoid depending on shuffle order. Set hands and decks directly with `setCards`, `setDeck`, and related count setters; `BlackJackTest.game()` is an example.
- `e2e/` holds the browser tests of the page (Playwright, Chromium and WebKit at phone width). They need a running server at `BASE_URL`, by default http://127.0.0.1:8080/: run `npm ci`, `npx playwright install chromium webkit`, and `npm test` in `e2e/`. Check what a visitor sees, not the class names of a library.
- Aim for at least 80% line coverage for each changed class. `BlackJackMain` is excluded because it uses `Scanner` and `System.exit`.
- Existing tests record current behavior. Change their expected values only when the behavior is meant to change.
- At 21 each, a natural (21 with two cards) beats a 21 with more cards, for the player and for the dealer. Two naturals tie. This matches `go_trumpcards`.
- `test/fixtures/go-blackjack.json` records Go replies, is regenerated with `record-go-blackjack.go` beside it, and must not be edited by hand.

## File care

- Java files in `src/` use CRLF line endings and tabs. Preserve both. New files use LF.
- Do not commit generated files. Maven writes to `target/` and Doxygen to `Doxygen/html/`; both are ignored.
- `.github/workflows/api-docs.yml` generates the API documentation from `Doxygen/Doxyfile.doxy` and publishes it to https://yuta-yoshinaga.github.io/java_trumpcards/ on every push to `develop`. Pull requests to `develop` only check that it can be generated. Missing class, member, parameter, or return descriptions make generation fail.
- Render runs the root `Dockerfile` in the free service `java_trumpcards` at https://java-trumpcards.onrender.com/ and deploys `master`. There is no development site, so try a change locally with `docker run` before a release.
- The Render service has these Build Filters: `Dockerfile`, `.dockerignore`, `pom.xml`, `src/**`, and `WebContent/**`. A push that changes none of these does not deploy. `render services update` drops Build Filters that the command does not name, so always pass all of them and `--health-check-path /`.
- Files in the shared-hooks manifest are copies from `repo-standards`. Fix them in the source repository, then run `scripts/shared-hooks.sh sync <sha>`.
- Keep new classes directly in the existing package: `coverage-gate` does not look into subpackages.
- Keep Java-specific checks in `.claude/hooks/java-commit-gate.sh`.

## Git workflow

- `develop` is the default branch and pull request target.
- `java-commit-gate.sh` checks the staged index when a command runs `git commit` by itself. If staged Java files or `pom.xml` are present, it copies the staged index to a temporary directory and runs `scripts/test.sh` there; Docker is required. Compound commit commands are blocked when Java changes are staged or unstaged, so stage changes and run the commit command by itself.
- `dele-receipt` does not check Java changes and still reports `ok`. Run `scripts/check.sh` after a delegated change.
- Renovate opens pull requests against `develop` every Monday from 00:00 to 09:00 Asia/Tokyo, waits 7 days after release, and never automerges. It looks up Maven versions in the mirror that Google runs, because Maven Central limits its requests; the build itself still downloads from Maven Central. JDK versions in `scripts/mvn.sh` (`jdk`), `pom.xml` (`release`), `Dockerfile`, and `CLAUDE.md` must be changed together by hand; Renovate does not check them. Updates to `release-tag.yml` and `api-docs.yml` come in a separate pull request because pull request checks do not run the release or the deployment.
- Version Watch (`version-watch.yml`) checks every Monday what Renovate does not: a new Java LTS line, the end of support of the Java and Tomcat lines within a year, and a Doxygen release that is at least 7 days old. It keeps one issue, `版の更新確認`, and closes it when nothing is left. It opens no pull requests, because required checks do not start on pull requests made with the workflow token.
- `develop` and `master` are protected by a GitHub ruleset: no deletion or force push, and changes need a pull request that passes `Hook Tests`, `Java Tests`, `Deploy Image`, `Browser Tests`, `Analyze (java-kotlin, none)`, `Analyze (javascript-typescript, none)`, and `CodeQL`. `develop` also requires `Build API Docs`, which does not run on pull requests to `master`.
- Every push to `master` creates a `v`-prefixed version tag and a GitHub release (`release-tag.yml`, kept identical to `reversinodejs`). Tags without `v` are ignored, so keep `v1.0.4` as the starting point (on the same commit as `1.0.4`). Commit types decide the version: `feat` raises the minor version, a `BREAKING CHANGE:` footer the major version, and anything else the patch version.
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
