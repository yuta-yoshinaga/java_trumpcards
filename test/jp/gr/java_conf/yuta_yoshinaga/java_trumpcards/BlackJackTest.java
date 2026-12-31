package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Records the current rules. Hands are set directly, so no test depends on the shuffle. */
class BlackJackTest {
	private static ArrayList<Card> cards(String values) {
		ArrayList<Card> res = new ArrayList<>();
		if (values == null) return res;
		for (int value : Arrays.stream(values.split(" ")).mapToInt(Integer::parseInt).toArray()) {
			Card card = new Card();
			card.setType(Card.DEF_CARD_TYPE_SPADE);
			card.setValue(value);
			res.add(card);
		}
		return res;
	}

	private static void setHand(Player player, String values) {
		player.setCards(cards(values));
		player.setCardsCnt(player.getCards().size());
	}

	private static BlackJack game(String player, String dealer, String deck) {
		BlackJack res = new BlackJack();
		setHand(res.getPlayer(), player);
		setHand(res.getDealer(), dealer);
		res.getTrumpCards().setDeck(cards(deck));
		res.getTrumpCards().setDeckCnt(res.getTrumpCards().getDeck().size());
		res.getTrumpCards().setDeckDrowCnt(0);
		return res;
	}

	@ParameterizedTest
	@CsvSource({
			", 0",
			"2 3, 5",
			"10 11, 20",
			"12 13, 20",
			"10 10 2, 22",
			"1, 11",
			"1 5, 16",
			"1 13, 21",
			"1 5 10, 16",
			"1 10 10, 21",
			"1 1, 12",
			"1 9 1, 21",
			"1 1 10, 12",
			"1 10 10 1, 22",
	})
	void scoresAHand(String hand, int expected) {
		ArrayList<Card> cards = cards(hand);
		assertEquals(expected, new BlackJack().getScore(cards, cards.size()));
	}

	@Test
	void scoresOnlyTheGivenNumberOfCards() {
		assertEquals(5, new BlackJack().getScore(cards("2 3 10"), 2));
	}

	// The last two rows differ on purpose: only the player's natural beats a drawn 21.
	@ParameterizedTest
	@CsvSource({
			"10 10 2, 10 10 5, -1",
			"10 10 2, 10 10, -1",
			"10 2, 10 6 10, 1",
			"10 10, 10 9, 1",
			"10 8, 10 9, -1",
			"10 10, 11 12, 0",
			"7 7 7, 5 6 10, 0",
			"1 13, 1 12, 0",
			"1 13, 7 7 7, 1",
			"7 7 7, 1 13, 0",
	})
	void judgesTheGame(String player, String dealer, int expected) {
		assertEquals(expected, game(player, dealer, null).gameJudgment());
	}

	@Test
	void startsWithTwoCardsEach() {
		BlackJack game = new BlackJack();
		game.setGameEndFlag(true);
		game.gameInit();
		assertFalse(game.getGameEndFlag());
		assertEquals(2, game.getPlayer().getCardsCnt());
		assertEquals(2, game.getPlayer().getCards().size());
		assertEquals(2, game.getDealer().getCardsCnt());
		assertEquals(2, game.getDealer().getCards().size());
		assertEquals(4, game.getTrumpCards().getDeckDrowCnt());
	}

	@Test
	void hitAddsOneCardAndTheGameGoesOn() {
		BlackJack game = game("2 3", "10 7", "4 5");
		game.playerHit();
		assertEquals(3, game.getPlayer().getCardsCnt());
		assertEquals(4, game.getPlayer().getCards().get(2).getValue());
		assertFalse(game.getGameEndFlag());
	}

	@Test
	void hitTo21DoesNotEndTheGame() {
		BlackJack game = game("10 10", "10 7", "1");
		game.playerHit();
		assertFalse(game.getGameEndFlag());
	}

	@Test
	void bustEndsTheGame() {
		BlackJack game = game("10 10", "10 7", "2");
		game.playerHit();
		assertTrue(game.getGameEndFlag());
		assertEquals(2, game.getDealer().getCardsCnt());
		assertEquals(-1, game.gameJudgment());
	}

	@Test
	void hitAfterTheEndDoesNothing() {
		BlackJack game = game("2 3", "10 7", "4");
		game.playerStand();
		game.playerHit();
		assertEquals(2, game.getPlayer().getCardsCnt());
	}

	@ParameterizedTest
	@CsvSource({
			"10 7, 2",
			"1 6, 2",
			"10 6, 3",
			"2 3, 6",
	})
	void dealerDrawsUntil17(String dealer, int expectedCards) {
		BlackJack game = game("10 10", dealer, "3 4 4 2 2 2");
		game.playerStand();
		assertTrue(game.getGameEndFlag());
		assertEquals(expectedCards, game.getDealer().getCardsCnt());
	}
}
