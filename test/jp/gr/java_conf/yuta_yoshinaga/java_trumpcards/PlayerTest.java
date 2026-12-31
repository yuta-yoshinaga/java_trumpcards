package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerTest {
	@Test
	void startsWithAnEmptyHand() {
		Player player = new Player();
		assertEquals(List.of(), player.getCards());
		assertEquals(0, player.getCardsCnt());
		assertEquals(0, player.getScore());
	}

	@Test
	void keepsTheScore() {
		Player player = new Player();
		player.setScore(21);
		assertEquals(21, player.getScore());
	}
}
