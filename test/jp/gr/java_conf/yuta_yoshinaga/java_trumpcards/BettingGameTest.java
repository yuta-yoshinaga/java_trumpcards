package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import net.arnx.jsonic.JSON;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Compares the answers of BettingGame with those of go_trumpcards 033453975 to the same deck and commands.
 * The property goBlackjack names a larger recording to replay instead.
 */
class BettingGameTest {
	private static final Map<String, Object> RECORDING = read(System.getProperty("goBlackjack", "test/fixtures/go-blackjack-basic.json"));
	private static final Map<String, Object> BASE = map(RECORDING.get("base"));

	private final List<Integer> newDecks = new ArrayList<>();

	private static Map<String, Object> read(String file) {
		try {
			return map(JSON.decode(Files.readString(Path.of(file))));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> map(Object value) {
		return (Map<String, Object>) value;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> list(Object value) {
		return (List<Object>) value;
	}

	/** Cards by name, such as "s1" or "h13". */
	private static List<Card> cards(List<?> names) {
		return names.stream().map(name -> {
			Card card = new Card();
			card.setType(" schd".indexOf(name.toString().charAt(0)));
			card.setValue(Integer.parseInt(name.toString().substring(1)));
			return card;
		}).toList();
	}

	private static List<Object> describe(List<Card> cards) {
		return cards.stream().<Object>map(card -> List.of(card.getType(), card.getValue(), card.getDrowFlag())).toList();
	}

	/** A game whose every new deck is the same unmodifiable list. Deal order: player, dealer, player, dealer. */
	private BettingGame game(int chips, List<Card> deck) {
		IntFunction<List<Card>> newDeck = count -> {
			newDecks.add(count);
			return deck;
		};
		return new BettingGame(chips, newDeck);
	}

	private BettingGame game(String... names) {
		return game(1000, cards(List.of(names)));
	}

	private static Map<String, Object> exec(BettingGame game, String command) {
		return map(JSON.decode(game.exec(command, Map.of())));
	}

	private static Map<String, Object> exec(BettingGame game, String command, int amount) {
		return map(JSON.decode(game.exec(command, Map.of("amount", amount))));
	}

	private static Map<String, Object> hand(Map<String, Object> answer, int index) {
		return map(list(answer.get("hands")).get(index));
	}

	private static int number(Object value) {
		return ((BigDecimal) value).intValueExact();
	}

	private static int chips(Map<String, Object> answer) {
		return number(map(answer.get("player")).get("chips"));
	}

	private static Map<String, Object> dealer(int score, Object... cards) {
		Map<String, Object> dealer = new HashMap<>();
		dealer.put("score", BigDecimal.valueOf(score));
		dealer.put("cards", List.of(cards));
		dealer.put("chips", BigDecimal.valueOf(1000));
		return dealer;
	}

	private static Map<String, Object> heart(int value) {
		return Map.of("design", "HEART", "value", BigDecimal.valueOf(value));
	}

	/** The answer after a reset: only the chips and the surrender rule outlive a round. */
	private static Map<String, Object> cleared(int chips, int surrenderRule) {
		Map<String, Object> expected = new HashMap<>(BASE);
		Map<String, Object> player = new HashMap<>(map(BASE.get("player")));
		player.put("chips", BigDecimal.valueOf(chips));
		expected.put("player", player);
		expected.put("surrenderRule", BigDecimal.valueOf(surrenderRule));
		return expected;
	}

	@Test
	void theRecordingHoldsGames() {
		assertTrue(list(RECORDING.get("games")).size() >= 40);
	}

	@TestFactory
	Stream<DynamicTest> answersAsGoDoes() {
		List<Object> games = list(RECORDING.get("games"));
		return IntStream.range(0, games.size()).mapToObj(index -> DynamicTest.dynamicTest("game " + index, () -> {
			Map<String, Object> recorded = map(games.get(index));
			newDecks.clear();
			BettingGame game = game(number(recorded.get("chips")), cards(list(recorded.get("deck"))));
			int at = 0;
			for (Object value : list(recorded.get("steps"))) {
				Map<String, Object> step = new HashMap<>(map(value));
				String command = (String) step.remove("command");
				Map<String, Object> out = map(step.remove("out"));
				Map<String, Object> expected = new HashMap<>();
				if (!command.equals("log")) expected.putAll(BASE);
				expected.putAll(out);
				Map<String, Object> options = new HashMap<>();
				step.forEach((name, number) -> options.put(name, number(number)));
				assertEquals(expected, JSON.decode(game.exec(command, options)), "step " + at++ + ": " + command + " " + options);
			}
			assertEquals(List.of(1), newDecks);
		}));
	}

	@Test
	void paysANaturalThreeToTwo() {
		Map<String, Object> end = exec(game("s1", "h9", "s13", "h8"), "bet", 30);
		assertEquals(5, number(end.get("phase")));
		assertEquals(45, number(hand(end, 0).get("netChange")));
		assertEquals(1045, chips(end));
	}

	@Test
	void paysEvenMoneyFor21OnASplitHand() {
		BettingGame game = game("s1", "h9", "h1", "h8", "s13", "h5");
		exec(game, "bet", 100);
		Map<String, Object> end = exec(game, "split");
		assertEquals(21, number(hand(end, 0).get("score")));
		assertEquals(100, number(hand(end, 0).get("netChange")));
		assertEquals(16, number(hand(end, 1).get("score")));
		assertEquals(-100, number(hand(end, 1).get("netChange")));
		assertEquals(1000, chips(end));
	}

	@Test
	void hidesTheSecondDealerCardUntilTheEnd() {
		BettingGame game = game("s5", "h9", "s6", "h8", "d2", "d3");
		assertEquals(dealer(0, heart(9)), exec(game, "bet", 10).get("dealer"));
		assertEquals(dealer(17, heart(9), heart(8)), exec(game, "stand").get("dealer"));
	}

	@Test
	void splitHandsDoNotShareCards() {
		BettingGame game = game("s8", "h9", "d8", "h8", "s2", "d3", "s5", "c10");
		exec(game, "bet", 10);
		exec(game, "split");
		Map<String, Object> answer = exec(game, "hit");
		assertEquals(3, list(hand(answer, 0).get("cards")).size());
		assertEquals(2, list(hand(answer, 1).get("cards")).size());
	}

	/** 75 % of the deck may be used, so a reset with 25 % left keeps it. */
	@ParameterizedTest
	@CsvSource({ "17, 1", "16, 1", "15, 2" })
	void makesANewDeckWhenLessThanAQuarterIsLeft(int size, int made) {
		BettingGame game = game(1000, cards(IntStream.range(0, size).mapToObj(i -> i % 2 == 0 ? "s10" : "h10").toList()));
		for (int round = 0; round < 3; round++) {
			exec(game, "reset");
			exec(game, "bet", 10);
			exec(game, "stand");
		}
		assertEquals(List.of(1), newDecks);
		exec(game, "reset");
		assertEquals(made, newDecks.size());
	}

	@Test
	void dealsAgainFromTheTopOfANewDeckAfterRunningOut() {
		List<Card> deck = cards(List.of("s5", "h9", "s6", "h8", "d2"));
		List<Object> before = describe(deck);
		BettingGame game = game(1000, deck);
		exec(game, "bet", 10);
		exec(game, "hit");
		assertEquals("deck exhausted", exec(game, "hit").get("message"));
		exec(game, "stand");
		exec(game, "reset");
		assertEquals(List.of(1, 1), newDecks);
		assertEquals(11, number(hand(exec(game, "bet", 10), 0).get("score")));
		assertEquals(before, describe(deck));
	}

	/** Go gives nothing back for a round that a reset cuts short. */
	@Test
	void resetWhileInsuranceIsOfferedForfeitsTheBet() {
		BettingGame game = game("s5", "h1", "s6", "h8", "d2", "d3", "d4", "d5");
		assertEquals(3, number(exec(game, "bet", 100).get("phase")));
		assertEquals(cleared(900, 0), exec(game, "reset"));
	}

	@Test
	void resetDuringTheActionForfeitsTheBetAndInsurance() {
		BettingGame game = game("s5", "h1", "s6", "h8", "d2", "d3", "d4", "d5");
		exec(game, "bet", 100);
		assertEquals(4, number(exec(game, "insurance").get("phase")));
		assertEquals(cleared(850, 0), exec(game, "reset"));
	}

	@Test
	void resetDuringEarlySurrenderForfeitsTheBet() {
		BettingGame game = game("s5", "h9", "s6", "h8", "d2", "d3", "d4", "d5");
		exec(game, "setsurrenderrule", 1);
		assertEquals(6, number(exec(game, "bet", 100).get("phase")));
		assertEquals(cleared(900, 1), exec(game, "reset"));
	}

	@Test
	void theLogOfANewRoundStartsEmpty() {
		BettingGame game = game("s10", "h9", "s9", "h8", "d10", "d9", "c10", "c8", "s2", "s3", "s4", "s5");
		exec(game, "bet", 10);
		exec(game, "stand");
		List<Object> first = list(exec(game, "log").get("entries"));
		exec(game, "reset");
		assertEquals(List.of(), exec(game, "log").get("entries"));
		exec(game, "bet", 10);
		exec(game, "stand");
		assertEquals(first.size(), list(exec(game, "log").get("entries")).size());
	}

	@Test
	void dealsDifferentCardsInANewOrderByDefault() {
		List<Object> first = dealThreeRounds();
		assertEquals(first.size(), new HashSet<>(first).size());
		assertNotEquals(first, dealThreeRounds());
	}

	/** Three rounds use fewer than 39 cards, so the deck stays the same. */
	private static List<Object> dealThreeRounds() {
		BettingGame game = new BettingGame();
		List<Object> seen = new ArrayList<>();
		for (int round = 0; round < 3; round++) {
			exec(game, "reset");
			Map<String, Object> answer = exec(game, "bet", 10);
			if (number(answer.get("phase")) == 3) answer = exec(game, "declineinsurance");
			if (number(answer.get("phase")) == 4) answer = exec(game, "stand");
			assertEquals(5, number(answer.get("phase")));
			seen.addAll(list(map(answer.get("dealer")).get("cards")));
			seen.addAll(list(hand(answer, 0).get("cards")));
		}
		return seen;
	}

	@Test
	void theStandardDeckIs52DifferentCardsWithoutAJoker() {
		List<Card> deck = BettingGame.standardDeck(1);
		assertEquals(52, deck.size());
		assertEquals(52, new HashSet<>(describe(deck)).size());
		assertTrue(deck.stream().noneMatch(card -> card.getType() == Card.DEF_CARD_TYPE_JOKER));
	}

	/** The phase tells whether the bet was taken. */
	@ParameterizedTest
	@CsvSource({ "0, 1, Invalid bet amount.", "10, 4, ''", "15, 1, Invalid bet amount.", "10000, 4, ''",
			"10010, 1, Invalid bet amount." })
	void takesBetsFrom10To10000InSteps(int amount, int phase, String message) {
		Map<String, Object> answer = exec(game(20000, cards(List.of("s5", "h9", "s6", "h8"))), "bet", amount);
		assertEquals(message, answer.get("message"));
		assertEquals(phase, number(answer.get("phase")));
	}

	@ParameterizedTest
	@CsvSource({ "-1, 0, 'surrender rule must be 0-2, got -1'", "2, 2, ''", "3, 0, 'surrender rule must be 0-2, got 3'" })
	void takesSurrenderRulesFrom0To2(int rule, int set, String message) {
		Map<String, Object> answer = exec(game("s5", "h9", "s6", "h8"), "setsurrenderrule", rule);
		assertEquals(message, answer.get("message"));
		assertEquals(set, number(answer.get("surrenderRule")));
	}

	@Test
	void refusesAnAmountThatIsNotAnInteger() {
		BettingGame game = game("s5", "h9", "s6", "h8");
		assertThrows(IllegalArgumentException.class, () -> game.exec("bet", Map.of("amount", "10")));
		assertThrows(IllegalArgumentException.class, () -> game.exec("bet", Map.of("amount", BigDecimal.TEN)));
		assertEquals("Invalid bet amount.", exec(game, "bet").get("message"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "togglehint", "setdeckcount", "nothing" })
	void refusesCommandsThatAreNotThereYet(String command) {
		BettingGame game = game("s5", "h9", "s6", "h8");
		assertThrows(IllegalArgumentException.class, () -> game.exec(command, Map.of()));
	}
}
