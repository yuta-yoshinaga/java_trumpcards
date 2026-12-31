package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import net.arnx.jsonic.JSON;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Fixes the reply that the page relies on, and that the hidden card never leaves the server early. */
class FrontControllerTest {
	private static final String KEY = "blackJack";

	private final Map<String, Object> session = new HashMap<>();
	private final HttpSession httpSession = fake(HttpSession.class, (proxy, method, args) -> {
		if (method.getName().equals("getAttribute")) return session.get(args[0]);
		if (method.getName().equals("setAttribute")) session.put((String) args[0], args[1]);
		return null;
	});
	private int status;
	private int cookies;
	private String type;
	private String body;

	@BeforeEach
	void clearReply() {
		status = 200;
		cookies = 0;
	}

	@SuppressWarnings("unchecked")
	private static <T> T fake(Class<T> type, InvocationHandler handler) {
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler);
	}

	private static Player hand(int... values) {
		ArrayList<Card> cards = new ArrayList<>();
		for (int value : values) {
			Card card = new Card();
			card.setType(Card.DEF_CARD_TYPE_HEART);
			card.setValue(value);
			cards.add(card);
		}
		Player player = new Player();
		player.setCards(cards);
		player.setCardsCnt(cards.size());
		return player;
	}

	/** Puts a game in the session. The next cards to be drawn are the ones in {@code deck}. */
	private BlackJack given(Player player, Player dealer, int... deck) {
		BlackJack game = new BlackJack();
		game.setPlayer(player);
		game.setDealer(dealer);
		TrumpCards cards = new TrumpCards(0);
		cards.setDeck(hand(deck).getCards());
		cards.setDeckCnt(deck.length);
		cards.setDeckDrowCnt(0);
		game.setTrumpCards(cards);
		game.setGameEndFlag(false);
		session.put(KEY, game);
		return game;
	}

	private Map<String, Object> post(String func) throws Exception {
		StringWriter out = new StringWriter();
		PrintWriter writer = new PrintWriter(out, true);
		HttpServletRequest request = fake(HttpServletRequest.class, (proxy, method, args) -> {
			if (method.getName().equals("getSession")) return httpSession;
			if (method.getName().equals("getParameter")) return "func".equals(args[0]) ? func : null;
			return null;
		});
		HttpServletResponse response = fake(HttpServletResponse.class, (proxy, method, args) -> {
			switch (method.getName()) {
				case "getWriter": return writer;
				case "setStatus": case "sendError": status = (Integer) args[0]; return null;
				case "setContentType": type = (String) args[0]; return null;
				case "addCookie": cookies++; return null;
				default: return null;
			}
		});
		new FrontController().doPost(request, response);
		writer.flush();
		body = out.toString();
		return status == 200 ? JSON.decode(body) : null;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> side(Map<String, Object> reply, String name) {
		return (Map<String, Object>) reply.get(name);
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> cards(Map<String, Object> reply, String name) {
		return (List<Map<String, Object>>) side(reply, name).get("cards");
	}

	private static String values(Map<String, Object> reply, String name) {
		List<String> values = new ArrayList<>();
		for (Map<String, Object> card : cards(reply, name)) values.add(card.get("value").toString());
		return String.join(" ", values);
	}

	private static String number(Object value) {
		return value == null ? null : value.toString();
	}

	private static void assertOnlyKnownKeys(Map<String, Object> reply) {
		assertEquals(Set.of("newGame", "gameEnd", "result", "dealer", "player"), reply.keySet());
		for (String name : List.of("dealer", "player")) {
			assertEquals(Set.of("cards", "score"), side(reply, name).keySet());
			for (Map<String, Object> card : cards(reply, name)) assertEquals(Set.of("type", "value"), card.keySet());
		}
	}

	@Test
	void hidesTheSecondDealerCardUntilTheEnd() throws Exception {
		given(hand(10, 5), hand(9, 8));
		Map<String, Object> reply = post("state");
		assertOnlyKnownKeys(reply);
		assertEquals(false, reply.get("newGame"));
		assertEquals(false, reply.get("gameEnd"));
		assertNull(reply.get("result"));
		assertEquals("9", values(reply, "dealer"));
		assertNull(side(reply, "dealer").get("score"));
		assertEquals("10 5", values(reply, "player"));
		assertEquals("15", number(side(reply, "player").get("score")));
		assertEquals("3", number(cards(reply, "player").get(0).get("type")));
		assertEquals(0, cookies);
		assertEquals("application/json", type.split(";")[0]);
	}

	@Test
	void hitAddsOneCardAndStillHidesTheDealer() throws Exception {
		given(hand(10, 5), hand(9, 8), 2);
		Map<String, Object> reply = post("hit");
		assertOnlyKnownKeys(reply);
		assertEquals(false, reply.get("gameEnd"));
		assertEquals("10 5 2", values(reply, "player"));
		assertEquals("17", number(side(reply, "player").get("score")));
		assertEquals("9", values(reply, "dealer"));
		assertNull(side(reply, "dealer").get("score"));
		assertNull(reply.get("result"));
	}

	@Test
	void hitOverTwentyOneEndsTheGame() throws Exception {
		given(hand(10, 5), hand(9, 8), 13);
		Map<String, Object> reply = post("hit");
		assertEquals(true, reply.get("gameEnd"));
		assertEquals("-1", number(reply.get("result")));
		assertEquals("25", number(side(reply, "player").get("score")));
		assertEquals("9 8", values(reply, "dealer"));
	}

	@ParameterizedTest
	@CsvSource({ "20, 1", "17, 0", "16, -1" })
	void standShowsEverythingAndTheResult(int playerScore, String result) throws Exception {
		given(hand(10, playerScore - 10), hand(9, 8));
		Map<String, Object> reply = post("stand");
		assertOnlyKnownKeys(reply);
		assertEquals(true, reply.get("gameEnd"));
		assertEquals(result, number(reply.get("result")));
		assertEquals("9 8", values(reply, "dealer"));
		assertEquals("17", number(side(reply, "dealer").get("score")));
	}

	@Test
	void standLetsTheDealerDraw() throws Exception {
		given(hand(10, 9), hand(9, 3), 4, 2);
		Map<String, Object> reply = post("stand");
		assertEquals("9 3 4 2", values(reply, "dealer"));
		assertEquals("18", number(side(reply, "dealer").get("score")));
		assertEquals("1", number(reply.get("result")));
	}

	@Test
	void aFinishedGameDoesNotChange() throws Exception {
		given(hand(10, 9), hand(9, 8), 2);
		post("stand");
		String end = body;
		for (String func : List.of("hit", "stand", "state")) {
			post(func);
			assertEquals(end, body, func);
		}
	}

	@Test
	void resetDealsAgainInTheSameGame() throws Exception {
		BlackJack game = given(hand(10, 9), hand(9, 8));
		game.setTrumpCards(new TrumpCards(0));
		post("stand");
		Map<String, Object> reply = post("reset");
		assertOnlyKnownKeys(reply);
		assertSame(game, session.get(KEY));
		assertEquals(false, reply.get("newGame"));
		assertEquals(false, reply.get("gameEnd"));
		assertEquals(2, cards(reply, "player").size());
		assertEquals(1, cards(reply, "dealer").size());
	}

	@ParameterizedTest
	@ValueSource(strings = { "state", "reset", "hit", "stand" })
	void dealsANewGameWhenTheSessionHasNone(String func) throws Exception {
		Map<String, Object> reply = post(func);
		assertOnlyKnownKeys(reply);
		assertEquals(true, reply.get("newGame"));
		assertEquals(false, reply.get("gameEnd"));
		assertEquals(2, cards(reply, "player").size());
		assertEquals(1, cards(reply, "dealer").size());
		assertNotNull(session.get(KEY));
		assertEquals(false, post("state").get("newGame"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "HIT", "gameInit" })
	void refusesAnUnknownFunc(String func) throws Exception {
		post(func);
		assertEquals(400, status);
		assertEquals(Map.of(), session);
		clearReply();
		post(null);
		assertEquals(400, status);
	}
}
