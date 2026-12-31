---
trigger: always_on
---
# Java Rules

- Use Java 25 (`pom.xml` sets the release to `25`).
- Run tests with `scripts/test.sh`; Java and Maven are not required on the host because Docker runs them.
- Follow TDD: write a failing test first, then make the minimal change to pass it.
- Keep tests deterministic. `TrumpCards.java` uses `Collections.shuffle`; set hands and decks directly with methods such as `setCards` and `setDeck`.
- Compare expected values with `assertEquals`.
- Preserve existing CRLF line endings and tab indentation in `src/` Java files. New files use LF.
- Aim for at least 80% line coverage for each changed class, except `BlackJackMain` because it uses `Scanner` and `System.exit`.
- Remove confirmed dead code.
