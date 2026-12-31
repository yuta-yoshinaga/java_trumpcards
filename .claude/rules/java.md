---
globs: ["**/*.java"]
---
# Java Development Rules

- Use Java 25 syntax and APIs.
- Run tests with `scripts/test.sh`; Java and Maven run through Docker.
- Add a failing test first, then make the smallest change that passes.
- Keep tests deterministic. `TrumpCards` uses `Collections.shuffle`; set hands and decks directly with methods such as `setCards` and `setDeck`.
- Compare expected values with `assertEquals`.
- Preserve CRLF line endings and tab indentation in `src/` Java files. New files use LF.
- Aim for at least 80% line coverage for each changed class, except `BlackJackMain` because it uses `Scanner` and `System.exit`.
- Remove confirmed dead code when you encounter it.
