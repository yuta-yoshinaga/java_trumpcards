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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * Compares the answers of BettingGame with those of go_trumpcards 033453975 to the same decks and commands.
 * The property goBlackjack names a larger recording to replay instead.
 */
class BettingGameTest {
	private static final Map<String, Object> RECORDING = read(System.getProperty("goBlackjack", "test/fixtures/go-blackjack.json"));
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

	/** The cards of a recorded deck, two letters each, such as "sA" and "hT". */
	private static List<Card> deck(Object text) {
		List<String> names = new ArrayList<>();
		for (int at = 0; at < text.toString().length(); at += 2) {
			names.add(text.toString().charAt(at) + "" + " A23456789TJQK".indexOf(text.toString().charAt(at + 1)));
		}
		return cards(names);
	}

	private static List<Object> describe(List<Card> cards) {
		return cards.stream().<Object>map(card -> List.of(card.getType(), card.getValue(), card.getDrowFlag())).toList();
	}

	/** A game whose every new deck is the same unmodifiable list. Deal order with one hand: player, dealer, player, dealer. */
	private BettingGame game(int chips, List<Card> deck) {
		IntFunction<List<Card>> newDeck = count -> {
			newDecks.add(count);
			return deck;
		};
		return new BettingGame(chips, 1, newDeck);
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

	private static Map<String, Object> exec(BettingGame game, String command, Map<String, ?> options) {
		return map(JSON.decode(game.exec(command, options)));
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

	/** The answer after a reset in a game where only the chips and the surrender rule have changed. */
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
			List<List<Card>> decks = list(recorded.get("decks")).stream().map(BettingGameTest::deck).toList();
			newDecks.clear();
			BettingGame game = new BettingGame(number(recorded.get("chips")), number(recorded.get("deckCount")), count -> {
				newDecks.add(count);
				List<Card> deck = decks.get(newDecks.size() - 1);
				// Only the first deck of a recorded game may be cut short.
				if (newDecks.size() > 1) assertEquals(52 * count, deck.size());
				return deck;
			});
			Map<String, Object> expected = new HashMap<>(BASE);
			int at = 0;
			for (Object value : list(recorded.get("steps"))) {
				Map<String, Object> step = map(value);
				String command = (String) step.get("command");
				Map<String, Object> out = map(step.get("out"));
				Map<String, Object> options = new HashMap<>();
				if (step.containsKey("amount")) options.put("amount", number(step.get("amount")));
				if (step.containsKey("options")) {
					map(step.get("options")).forEach((name, option) ->
							options.put(name, option instanceof BigDecimal ? (Object) number(option) : option));
				}
				Object answer = JSON.decode(game.exec(command, options));
				String message = "step " + at++ + ": " + command + " " + options;
				if (command.equals("log")) {
					assertEquals(out, answer, message);
					continue;
				}
				// A step holds only what changed; null marks a field that is gone.
				out.forEach((name, field) -> {
					if (field == null) expected.remove(name);
					else expected.put(name, field);
				});
				assertEquals(expected, answer, message);
			}
			assertEquals(decks.size(), newDecks.size());
		}));
	}

	@TestFactory
	Stream<DynamicTest> advisesAsGoDoesForEveryKindOfHand() {
		return map(RECORDING.get("strategy")).entrySet().stream().map(rule -> DynamicTest.dynamicTest(rule.getKey(), () -> {
			assertTrue(map(rule.getValue()).size() > 35);
			map(rule.getValue()).forEach((name, row) -> {
				BettingHand hand = new BettingHand(cards(Stream.of(name.split(" ")).map(value -> "s" + value).toList()), 10, false);
				StringBuilder advice = new StringBuilder();
				for (int up : new int[] { 2, 3, 4, 5, 6, 7, 8, 9, 10, 1 }) {
					advice.append(BettingStrategy.advise(hand, cards(List.of("h" + up)).getFirst(), rule.getKey().equals("H17")));
				}
				assertEquals(row, advice.toString(), name);
			});
		}));
	}

	@ParameterizedTest
	@ValueSource(ints = { 11, 12, 13 })
	void advisesAgainstAFaceCardAsAgainstATen(int value) {
		BettingHand hand = new BettingHand(cards(List.of("s10", "s6")), 10, false);
		assertEquals(5, BettingStrategy.advise(hand, cards(List.of("h" + value)).getFirst(), false));
	}

	@ParameterizedTest
	@CsvSource({ "s7 h8, 0, '', 0", "s12 s13, 0, '', 0", "s7 h7, 1, Mixed Pair, 6", "c13 d13, 1, Mixed Pair, 6",
			"s7 c7, 2, Colored Pair, 12", "h1 d1, 2, Colored Pair, 12", "h7 h7, 3, Perfect Pair, 25" })
	void findsPerfectPairs(String names, int type, String label, int odds) {
		List<Card> cards = cards(List.of(names.split(" ")));
		assertOutcome(type, label, odds, BettingSideBet.perfectPairs(cards.get(0), cards.get(1)));
	}

	@ParameterizedTest
	@CsvSource({ "s7 h8 s10, 0, '', 0", "s13 h1 s2, 0, '', 0", "s7 h7 s8, 0, '', 0", "s2 s9 s13, 1, Flush, 5",
			"s13 s1 s2, 1, Flush, 5", "h3 s1 s2, 2, Straight, 10", "s1 h12 s13, 2, Straight, 10",
			"s13 h11 s12, 2, Straight, 10", "s7 h7 s7, 3, Three of a Kind, 30", "s9 s7 s8, 4, Straight Flush, 40",
			"d12 d1 d13, 4, Straight Flush, 40", "s7 s7 s7, 5, Suited Trips, 100" })
	void findsPokerHandsOfThreeCards(String names, int type, String label, int odds) {
		List<Card> cards = cards(List.of(names.split(" ")));
		assertOutcome(type, label, odds, BettingSideBet.twentyOnePlus3(cards.get(0), cards.get(1), cards.get(2)));
	}

	private static void assertOutcome(int type, String label, int odds, BettingSideBet outcome) {
		assertEquals(List.of(type, label, odds), List.of(outcome.type(), outcome.label(), outcome.odds()));
	}

	/** You 10 9 and A K, dealer 9 8: the natural is paid without a move. */
	@Test
	void aNaturalAmongSeveralHandsStandsByItself() {
		BettingGame game = game("s10", "s1", "h9", "d9", "s13", "h8");
		Map<String, Object> dealt = exec(game, "bet", Map.of("amount", 10, "handCount", 2));
		assertEquals(4, number(dealt.get("phase")));
		assertEquals(List.of(false, true), List.of(hand(dealt, 0).get("stood"), hand(dealt, 1).get("stood")));
		Map<String, Object> end = exec(game, "stand");
		assertEquals(5, number(end.get("phase")));
		assertEquals(List.of(10, 15), List.of(number(hand(end, 0).get("netChange")), number(hand(end, 1).get("netChange"))));
	}

	@Test
	void splitsUpToEightHandsWhenTheRoundBeganWithSeveral() {
		BettingGame game = game(1000, cards(Collections.nCopies(20, "s8")));
		exec(game, "bet", Map.of("amount", 10, "handCount", 2));
		for (int hands = 3; hands <= 8; hands++) assertEquals(hands, list(exec(game, "split").get("hands")).size());
		Map<String, Object> refused = exec(game, "split");
		assertEquals("Maximum number of hands reached.", refused.get("message"));
		assertEquals(8, list(refused.get("hands")).size());
	}

	@Test
	void theNextHandPlaysAfterAcesAreSplit() {
		BettingGame game = game("s1", "s13", "h10", "h1", "h12", "d9", "d9", "d2", "h2");
		exec(game, "bet", Map.of("amount", 10, "handCount", 2));
		assertEquals(2, number(exec(game, "split").get("currentHandIdx")));
		assertEquals(5, number(exec(game, "stand").get("phase")));
	}

	@Test
	void aSplitThatRunsOutOfCardsLeavesAHandFromASplit() {
		BettingGame game = game("s8", "h10", "c8", "h7", "d8", "d5");
		exec(game, "toggledas");
		exec(game, "bet", 10);
		assertEquals(3, number(exec(game, "split").get("doubleDownBlock")));
		Map<String, Object> refused = exec(game, "split");
		assertEquals("deck exhausted", refused.get("message"));
		assertEquals(3, number(refused.get("doubleDownBlock")));
	}

	@Test
	void hintsOutliveAReset() {
		BettingGame game = game("s10", "h10", "s6", "h8");
		assertEquals(0, number(exec(game, "togglehint").get("suggestedAction")));
		assertEquals(5, number(exec(game, "bet", 10).get("suggestedAction")));
		exec(game, "surrender");
		assertEquals(true, exec(game, "reset").get("hintEnabled"));
		assertEquals(false, exec(game, "togglehint").get("hintEnabled"));
		assertEquals(0, number(exec(game, "bet", 10).get("suggestedAction")));
	}

	/** A hand of three cards cannot surrender, so the advice is to hit on 16. */
	@Test
	void doesNotSuggestASurrenderThatIsNotAllowed() {
		BettingGame game = game("s10", "h10", "c2", "h7", "c4");
		exec(game, "togglehint");
		exec(game, "bet", 10);
		assertEquals(1, number(exec(game, "hit").get("suggestedAction")));
	}

	@Test
	void anotherNumberOfDecksBringsANewDeckAtTheNextReset() {
		BettingGame game = game("s10", "h10", "s6", "h8");
		assertEquals(6, number(exec(game, "setdeckcount", 6).get("deckCount")));
		assertEquals(List.of(1), newDecks);
		exec(game, "reset");
		exec(game, "reset");
		assertEquals(List.of(1, 6), newDecks);
	}

	/** A misspelt option must not be lost without a word. */
	@Test
	void refusesOptionsThatItDoesNotKnowOrOfAnotherType() {
		BettingGame game = game("s5", "h9", "s6", "h8");
		assertThrows(IllegalArgumentException.class, () -> game.exec("reset", Map.of("surrenderRule", 1, "nothing", true)));
		assertThrows(IllegalArgumentException.class, () -> game.exec("reset", Map.of("dealerHitsSoft17", 1)));
		assertThrows(IllegalArgumentException.class, () -> game.exec("bet", Map.of("amount", 10, "handCount", "2")));
		Map<String, Object> answer = exec(game, "hit");
		assertEquals(0, number(answer.get("surrenderRule")));
		assertEquals(1, number(answer.get("phase")));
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

	/** Three rounds use 12 cards. With 75 % of the deck to use, a reset with 25 % left keeps it. */
	@ParameterizedTest
	@CsvSource({ "75, 17, 1", "75, 16, 1", "75, 15, 2", "50, 25, 1", "50, 24, 1", "50, 23, 2" })
	void makesANewDeckWhenThePenetrationIsPassed(int penetration, int size, int made) {
		BettingGame game = game(1000, cards(IntStream.range(0, size).mapToObj(i -> i % 2 == 0 ? "s10" : "h10").toList()));
		exec(game, "setpenetration", penetration);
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

	@ParameterizedTest
	@ValueSource(ints = { 1, 6 })
	void theStandardDeckHoldsEachOf52CardsOncePerDeck(int count) {
		List<Card> deck = BettingGame.standardDeck(count);
		Map<Object, Integer> copies = new HashMap<>();
		for (Object card : describe(deck)) copies.merge(card, 1, Integer::sum);
		assertEquals(52, copies.size());
		assertEquals(Set.of(count), new HashSet<>(copies.values()));
		assertTrue(deck.stream().noneMatch(card -> card.getType() == Card.DEF_CARD_TYPE_JOKER));
		assertEquals(52 * count, deck.size());
	}

	/** Decks that are shuffled one by one would hold 52 different cards at the top. */
	@Test
	void severalDecksAreShuffledTogether() {
		List<Object> top = describe(BettingGame.standardDeck(6)).subList(0, 52);
		assertTrue(new HashSet<>(top).size() < 52);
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
	@ValueSource(strings = { "nothing", "toString", "toggleCounting" })
	void refusesCommandsThatItDoesNotKnow(String command) {
		BettingGame game = game("s5", "h9", "s6", "h8");
		assertThrows(IllegalArgumentException.class, () -> game.exec(command, Map.of()));
	}

	/** The values are those of ace, 2, 3 and so on to king. */
	@ParameterizedTest
	@CsvSource({ "0, -1 1 1 1 1 1 0 0 0 -1 -1 -1 -1, true", "1, -1 1 1 1 1 1 1 0 0 -1 -1 -1 -1, false",
			"2, -1 1 1 2 2 2 1 0 -1 -2 -2 -2 -2, true", "3, 0 1 1 2 2 2 1 0 -1 -2 -2 -2 -2, true" })
	void countsEachCard(int system, String values, boolean balanced) {
		List<Card> suit = cards(IntStream.rangeClosed(1, 13).mapToObj(value -> "s" + value).toList());
		List<String> counted = suit.stream().map(card -> String.valueOf(BettingCounting.value(card, system))).toList();
		assertEquals(values, String.join(" ", counted));
		assertEquals(balanced, BettingCounting.isBalanced(system));
	}

	@ParameterizedTest
	@CsvSource({ "-3, 1000, 50", "1.99, 1000, 50", "2, 1000, 100", "2.99, 1000, 100", "3, 1000, 200", "4, 1000, 400",
			"4.99, 1000, 400", "5, 1000, 800", "20, 1000, 800", "5, 335, 330", "0, 45, 40", "0, 9, 0" })
	void aComputerPlayerBetsByTheCount(double count, int chips, int bet) {
		assertEquals(bet, BettingCpuSeat.countingBet(count, chips));
	}

	private static Map<String, Object> cpu(Map<String, Object> answer) {
		return map(list(answer.get("cpuPlayers")).get(0));
	}

	/** You 10 9, dealer 10 7, the computer player 10 10: it stands and wins 50. */
	@Test
	void computerPlayersSitDownAtTheNextResetAndKeepTheirChips() {
		BettingGame game = game("s10", "h10", "s9", "h7", "c10", "d10");
		assertEquals(false, exec(game, "setcpucount", 1).containsKey("cpuPlayers"));
		assertEquals(1000, number(cpu(exec(game, "reset")).get("chips")));
		Map<String, Object> dealt = cpu(exec(game, "bet", 10));
		assertEquals(List.of(950, 50, 20), List.of(number(dealt.get("chips")), number(hand(dealt, 0).get("bet")),
				number(hand(dealt, 0).get("score"))));
		assertEquals(1050, number(cpu(exec(game, "stand")).get("chips")));
		Map<String, Object> next = cpu(exec(game, "reset"));
		assertEquals(1050, number(next.get("chips")));
		assertEquals(1, list(next.get("hands")).size());
		assertEquals(List.of(), hand(next, 0).get("cards"));
		assertEquals(0, number(hand(next, 0).get("bet")));
		assertEquals(1, list(exec(game, "setcpucount", 0).get("cpuPlayers")).size());
		assertEquals(false, exec(game, "reset").containsKey("cpuPlayers"));
	}

	/** You 10 9, dealer 10 and a hidden 5, then a 6. */
	@Test
	void countsTheHiddenCardOnlyWhenTheDealerShowsIt() {
		BettingGame game = game("s10", "h10", "s9", "h5", "c6");
		exec(game, "togglecounting");
		assertEquals(-2, number(exec(game, "bet", 10).get("runningCount")));
		assertEquals(0, number(exec(game, "stand").get("runningCount")));
	}

	@Test
	void countsTheHiddenCardWhenYouAreBust() {
		BettingGame game = game("s10", "h10", "s9", "h5", "c8");
		exec(game, "togglecounting");
		exec(game, "bet", 10);
		assertEquals(-1, number(exec(game, "hit").get("runningCount")));
	}

	@Test
	void theCountStartsAgainWithAnotherSystemButNotWhenItIsSwitchedOff() {
		List<String> names = new ArrayList<>(List.of("s10", "h10", "s9", "h7"));
		names.addAll(Collections.nCopies(20, "c5"));
		BettingGame game = game(1000, cards(names));
		exec(game, "togglecounting");
		exec(game, "bet", 10);
		exec(game, "stand");
		assertEquals(-2, number(exec(game, "reset").get("runningCount")));
		assertEquals(-2, number(exec(game, "togglecounting").get("runningCount")));
		assertEquals(0, number(exec(game, "setcountingsystem", 2).get("runningCount")));
	}

	@Test
	void koHasNoTrueCount() {
		BettingGame game = game("s10", "h10", "s9", "h7", "c5");
		exec(game, "togglecounting");
		exec(game, "setcountingsystem", 1);
		Map<String, Object> dealt = exec(game, "bet", 10);
		assertEquals(List.of(-2, 0), List.of(number(dealt.get("runningCount")), number(dealt.get("trueCount"))));
	}

	@Test
	void aSplitThatRunsOutOfCardsLeavesTheCount() {
		BettingGame game = game("s8", "h10", "c8", "h7", "d5");
		exec(game, "togglecounting");
		assertEquals(-1, number(exec(game, "bet", 10).get("runningCount")));
		Map<String, Object> refused = exec(game, "split");
		assertEquals("deck exhausted", refused.get("message"));
		assertEquals(-1, number(refused.get("runningCount")));
	}

	/** The computer player has the fifth and sixth card. You stand on 19. */
	private Map<String, Object> cpuAfterYouStand(boolean doubleAfterSplit, List<String> names) {
		BettingGame game = game(1000, cards(names));
		exec(game, "reset", Map.of("cpuPlayerCount", 1, "doubleAfterSplit", doubleAfterSplit));
		exec(game, "bet", 10);
		return cpu(exec(game, "stand"));
	}

	@Test
	void aComputerPlayerSplitsUpToFourHands() {
		List<String> names = new ArrayList<>(List.of("s10", "d6", "s9", "h10", "s8", "h8"));
		names.addAll(Collections.nCopies(20, "c8"));
		Map<String, Object> seat = cpuAfterYouStand(true, names);
		assertEquals(4, list(seat.get("hands")).size());
		assertEquals(800, number(seat.get("chips")));
	}

	/** Two eights become 8 3 and 8 10. */
	@ParameterizedTest
	@CsvSource({ "true, 100", "false, 50" })
	void aComputerPlayerDoublesAfterASplitOnlyWhenAllowed(boolean doubleAfterSplit, int bet) {
		Map<String, Object> seat = cpuAfterYouStand(doubleAfterSplit,
				List.of("s10", "d6", "s9", "h10", "s8", "h8", "c3", "c10", "d10", "d5"));
		assertEquals(List.of(21, 18), List.of(number(hand(seat, 0).get("score")), number(hand(seat, 1).get("score"))));
		assertEquals(List.of(bet, 50), List.of(number(hand(seat, 0).get("bet")), number(hand(seat, 1).get("bet"))));
	}

	/** With a dealer that hits soft 17, the advice for 17 against an ace is to surrender, which three cards cannot. */
	@Test
	void aComputerPlayerThatCannotSurrenderStandsOn17() {
		BettingGame game = game("s10", "h1", "s9", "h8", "c10", "c2", "d5", "d2");
		exec(game, "reset", Map.of("cpuPlayerCount", 1, "dealerHitsSoft17", true));
		exec(game, "bet", 10);
		exec(game, "declineinsurance");
		Map<String, Object> seat = cpu(exec(game, "stand"));
		assertEquals(17, number(hand(seat, 0).get("score")));
		assertEquals(true, hand(seat, 0).get("stood"));
	}

	/** The computer player has 10 6 against a ten: it would surrender, and hits when nobody can. */
	@ParameterizedTest
	@CsvSource({ "0, 2, true, 975", "2, 3, false, 1050" })
	void aComputerPlayerSurrendersOnlyWhenAllowed(int rule, int cards, boolean surrendered, int chips) {
		BettingGame game = game("s10", "h10", "s9", "h8", "c10", "c6", "d5");
		exec(game, "reset", Map.of("cpuPlayerCount", 1, "surrenderRule", rule));
		exec(game, "bet", 10);
		Map<String, Object> seat = cpu(exec(game, "stand"));
		assertEquals(cards, list(hand(seat, 0).get("cards")).size());
		assertEquals(surrendered, hand(seat, 0).get("surrendered"));
		assertEquals(chips, number(seat.get("chips")));
	}

	/** The aces become 21 and 13 against 18. The 21 wins no more than the bet. */
	@Test
	void aComputerPlayerStandsAfterItSplitsAces() {
		Map<String, Object> seat = cpuAfterYouStand(true,
				List.of("s10", "h10", "s9", "h8", "s1", "h1", "c10", "c2", "d5"));
		assertEquals(List.of(21, 13), List.of(number(hand(seat, 0).get("score")), number(hand(seat, 1).get("score"))));
		assertEquals(List.of(true, true), List.of(hand(seat, 0).get("stood"), hand(seat, 1).get("stood")));
		assertEquals(1000, number(seat.get("chips")));
	}

	/** After a round with a count of 7 in KO, the computer player bets 800 of its 950 chips. */
	private BettingGame gameWithAHighCount(String... nextRound) {
		List<String> names = new ArrayList<>(List.of("s6", "h6", "s7", "h5", "c7", "c5", "d6"));
		names.addAll(List.of(nextRound));
		BettingGame game = game(1000, cards(names));
		exec(game, "reset", Map.of("cpuPlayerCount", 1, "countingEnabled", true, "countingSystem", 1));
		exec(game, "bet", 10);
		assertEquals(7, number(exec(game, "stand").get("runningCount")));
		exec(game, "reset");
		return game;
	}

	@Test
	void aComputerPlayerWithTooFewChipsTakesNoInsurance() {
		Map<String, Object> dealt = exec(gameWithAHighCount("s9", "h1", "c9", "h8", "d10", "c10"), "bet", 10);
		assertEquals(4, number(dealt.get("runningCount")));
		assertEquals(0, number(cpu(dealt).get("insuranceBet")));
		assertEquals(150, number(cpu(dealt).get("chips")));
	}

	/** Eights against a six: it hits instead, and the dealer goes bust. */
	@Test
	void aComputerPlayerWithTooFewChipsDoesNotSplit() {
		BettingGame game = gameWithAHighCount("s9", "h6", "c9", "h10", "d8", "c8", "d5", "d10");
		exec(game, "bet", 10);
		Map<String, Object> seat = cpu(exec(game, "stand"));
		assertEquals(1, list(seat.get("hands")).size());
		assertEquals(21, number(hand(seat, 0).get("score")));
		assertEquals(1750, number(seat.get("chips")));
	}

	@Test
	void namesTheFirstWrongSettingInTheOrderOfGo() {
		BettingGame game = game("s5", "h9", "s6", "h8");
		Map<String, Object> wrong = new HashMap<>(
				Map.of("deckPenetration", 60, "surrenderRule", 3, "countingSystem", 4, "cpuPlayerCount", 4));
		assertEquals("CPU player count must be 0-3, got 4", exec(game, "reset", wrong).get("message"));
		wrong.remove("cpuPlayerCount");
		assertEquals("counting system must be 0-3, got 4", exec(game, "reset", wrong).get("message"));
		wrong.remove("countingSystem");
		assertEquals("surrender rule must be 0-2, got 3", exec(game, "reset", wrong).get("message"));
		wrong.remove("surrenderRule");
		assertEquals("deck penetration must be 50 or 75, got 60", exec(game, "reset", wrong).get("message"));
	}
}
