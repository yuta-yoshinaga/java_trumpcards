package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrumpCardsTest {
	private static List<String> names(TrumpCards cards) {
		return cards.getDeck().stream().map(card -> card.getType() + "-" + card.getValue()).toList();
	}

	private static List<String> expectedNames(int jokers) {
		List<String> res = new ArrayList<>();
		for (int type : new int[] { 1, 2, 3, 4 })
			for (int value = 1; value <= 13; value++) res.add(type + "-" + value);
		for (int value = 1; value <= jokers; value++) res.add("0-" + value);
		return res;
	}

	@Test
	void buildsFourSuitsInOrder() {
		TrumpCards cards = new TrumpCards(0);
		assertEquals(52, cards.getDeckCnt());
		assertEquals(expectedNames(0), names(cards));
	}

	@Test
	void addsJokersAtTheEnd() {
		TrumpCards cards = new TrumpCards(2);
		assertEquals(54, cards.getDeckCnt());
		assertEquals(expectedNames(2), names(cards));
	}

	@Test
	void drawsInDeckOrderUntilTheDeckIsEmpty() {
		TrumpCards cards = new TrumpCards(0);
		for (int i = 0; i < 52; i++) {
			assertFalse(cards.getDeck().get(i).getDrowFlag());
			assertSame(cards.getDeck().get(i), cards.drowCard());
			assertTrue(cards.getDeck().get(i).getDrowFlag());
			assertEquals(i + 1, cards.getDeckDrowCnt());
		}
		assertNull(cards.drowCard());
		assertEquals(52, cards.getDeckDrowCnt());
	}

	@Test
	void shuffleKeepsEveryCardAndResetsTheDraws() {
		TrumpCards cards = new TrumpCards(1);
		cards.drowCard();
		cards.shuffle();
		assertEquals(0, cards.getDeckDrowCnt());
		assertEquals(53, cards.getDeck().size());
		assertEquals(expectedNames(1).stream().sorted().toList(), names(cards).stream().sorted().toList());
		assertTrue(cards.getDeck().stream().noneMatch(Card::getDrowFlag));
	}
}
