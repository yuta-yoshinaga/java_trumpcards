package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import net.arnx.jsonic.JSON;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Fixes what the page may ask for, and that the hidden card never leaves the server early. */
class FrontControllerTest {
	private static final String KEY = "bettingGame";

	private final Map<String, Object> session = new HashMap<>();
	private final HttpSession httpSession = fake(HttpSession.class, (proxy, method, args) -> {
		if (method.getName().equals("getAttribute")) return session.get(args[0]);
		if (method.getName().equals("setAttribute")) session.put((String) args[0], args[1]);
		return null;
	});
	private String cookie;
	private int status;
	private int cookies;
	private String type;
	private String body;

	@BeforeEach
	void clearReply() {
		status = 200;
		cookies = 0;
		body = null;
	}

	@SuppressWarnings("unchecked")
	private static <T> T fake(Class<T> type, InvocationHandler handler) {
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler);
	}

	/** Puts a game in the session that deals hearts of these values: you, dealer, you, dealer, and then the draws. */
	private BettingGame given(int... values) {
		List<Card> deck = IntStream.of(values).mapToObj(value -> {
			Card card = new Card();
			card.setType(Card.DEF_CARD_TYPE_HEART);
			card.setValue(value);
			return card;
		}).toList();
		BettingGame game = new BettingGame(1000, 1, count -> deck);
		session.put(KEY, game);
		return game;
	}

	private Map<String, Object> post(String func) throws Exception {
		return post(func, null);
	}

	private Map<String, Object> post(String func, String amount) throws Exception {
		StringWriter out = new StringWriter();
		PrintWriter writer = new PrintWriter(out, true);
		HttpServletRequest request = fake(HttpServletRequest.class, (proxy, method, args) -> {
			if (method.getName().equals("getSession")) return httpSession;
			if (method.getName().equals("getRequestedSessionId")) return cookie;
			if (method.getName().equals("getParameter")) {
				return "func".equals(args[0]) ? func : "amount".equals(args[0]) ? amount : null;
			}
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
		if (status != 200) return null;
		Map<String, Object> reply = JSON.decode(body);
		assertEquals(Set.of("gameLost", "game"), reply.keySet());
		return reply;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> game(Map<String, Object> reply) {
		return (Map<String, Object>) reply.get("game");
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> side(Map<String, Object> reply, String name) {
		return (Map<String, Object>) game(reply).get(name);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> hand(Map<String, Object> reply, int index) {
		return ((List<Map<String, Object>>) game(reply).get("hands")).get(index);
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> cards(Map<String, Object> side) {
		return (List<Map<String, Object>>) side.get("cards");
	}

	private static String values(Map<String, Object> side) {
		return String.join(" ", cards(side).stream().map(card -> card.get("value").toString()).toList());
	}

	private static int number(Object value) {
		return ((BigDecimal) value).intValueExact();
	}

	private static int phase(Map<String, Object> reply) {
		return number(game(reply).get("phase"));
	}

	private static int chips(Map<String, Object> reply) {
		return number(side(reply, "player").get("chips"));
	}

	@Test
	void hidesTheSecondDealerCardUntilTheEnd() throws Exception {
		given(10, 9, 5, 8);
		assertEquals(4, phase(post("bet", "100")));
		Map<String, Object> reply = post("state");
		assertEquals(false, reply.get("gameLost"));
		assertEquals(Map.of("score", BigDecimal.ZERO, "chips", BigDecimal.valueOf(1000),
				"cards", List.of(Map.of("design", "HEART", "value", BigDecimal.valueOf(9)))), side(reply, "dealer"));
		assertEquals("10 5", values(hand(reply, 0)));
		assertEquals(15, number(hand(reply, 0).get("score")));
		assertEquals(900, chips(reply));
		assertEquals(0, cookies);
		assertEquals("application/json", type.split(";")[0]);
		Map<String, Object> end = post("stand");
		assertEquals(5, phase(end));
		assertEquals("9 8", values(side(end, "dealer")));
		assertEquals(17, number(side(end, "dealer").get("score")));
	}

	@Test
	void hitAddsOneCard() throws Exception {
		given(10, 9, 5, 8, 2);
		post("bet", "10");
		Map<String, Object> reply = post("hit");
		assertEquals(4, phase(reply));
		assertEquals("10 5 2", values(hand(reply, 0)));
		assertEquals("9", values(side(reply, "dealer")));
	}

	@Test
	void doubleDownTakesTheBetAgainAndOneCard() throws Exception {
		given(5, 9, 6, 8, 10);
		post("bet", "100");
		Map<String, Object> reply = post("doubledown");
		assertEquals(5, phase(reply));
		assertEquals("5 6 10", values(hand(reply, 0)));
		assertEquals(1200, chips(reply));
	}

	@Test
	void splitMakesTwoHands() throws Exception {
		given(8, 9, 8, 8, 2, 3);
		post("bet", "100");
		Map<String, Object> reply = post("split");
		assertEquals(List.of("8 2", "8 3"), List.of(values(hand(reply, 0)), values(hand(reply, 1))));
		assertEquals(800, chips(reply));
	}

	@Test
	void surrenderGivesHalfOfTheBetBack() throws Exception {
		given(10, 9, 6, 8);
		post("bet", "100");
		Map<String, Object> reply = post("surrender");
		assertEquals(5, phase(reply));
		assertEquals(950, chips(reply));
	}

	@ParameterizedTest
	@CsvSource({ "insurance, 1000", "declineinsurance, 900" })
	void insurancePaysWhenTheDealerHasANatural(String func, int chips) throws Exception {
		given(10, 1, 9, 13);
		Map<String, Object> offered = post("bet", "100");
		assertEquals(3, phase(offered));
		assertEquals("1", values(side(offered, "dealer")));
		Map<String, Object> reply = post(func);
		assertEquals(5, phase(reply));
		assertEquals(chips, chips(reply));
	}

	@Test
	void resetStartsTheNextRoundInTheSameGame() throws Exception {
		BettingGame game = given(10, 9, 9, 8);
		post("bet", "100");
		post("stand");
		Map<String, Object> reply = post("reset");
		assertSame(game, session.get(KEY));
		assertEquals(false, reply.get("gameLost"));
		assertEquals(1, phase(reply));
		assertEquals(1100, chips(reply));
	}

	/** Another tab may still show the button for the next round. It must not take the bet of this one. */
	@ParameterizedTest
	@CsvSource({ "9, 4", "1, 3" })
	void resetDoesNotEndARound(int dealerUp, int phase) throws Exception {
		given(10, dealerUp, 5, 8);
		post("bet", "100");
		String dealt = body;
		Map<String, Object> reply = post("reset");
		assertEquals(dealt, body);
		assertEquals(phase, phase(reply));
		assertEquals(900, chips(reply));
	}

	/** The page reads the state again and again, which must not say that a move was refused. */
	@Test
	void stateChangesNothing() throws Exception {
		given(10, 9, 9, 8);
		post("bet", "100");
		post("stand");
		String end = body;
		post("state");
		assertEquals(end, body);
	}

	@Test
	void passesARefusalOn() throws Exception {
		given(10, 9, 9, 8);
		Map<String, Object> reply = post("bet", "15");
		assertEquals("Invalid bet amount.", game(reply).get("message"));
		assertEquals(1, phase(reply));
		assertEquals("Hit is not allowed now.", game(post("hit")).get("message"));
	}

	/** A bet or a move for a game that is gone is not made in the new one. */
	@ParameterizedTest
	@ValueSource(strings = { "state", "reset", "bet", "hit", "stand", "doubledown", "split", "surrender", "insurance",
			"declineinsurance" })
	void startsANewGameWhenTheSessionHasNone(String func) throws Exception {
		Map<String, Object> reply = post(func, "100");
		assertEquals(!func.equals("state"), reply.get("gameLost"));
		assertEquals(1, phase(reply));
		assertEquals(1000, chips(reply));
		assertEquals("", game(reply).get("message"));
		assertNotNull(session.get(KEY));
		cookie = "known";
		assertEquals(false, post("state").get("gameLost"));
	}

	/** A browser that comes back with the cookie of a session that has ended had a game before. */
	@Test
	void saysThatTheGameOfAnEndedSessionIsLost() throws Exception {
		cookie = "ended";
		assertEquals(true, post("state").get("gameLost"));
	}

	/** The commands of the engine that the page does not offer yet stay closed. */
	@ParameterizedTest
	@ValueSource(strings = { "", "HIT", "gameInit", "log", "setcpucount", "togglehint" })
	void refusesAnUnknownFunc(String func) throws Exception {
		post(func);
		assertEquals(400, status);
		assertEquals(Map.of(), session);
		clearReply();
		post(null);
		assertEquals(400, status);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "ten", "1.5", "99999999999" })
	void refusesABetThatIsNoInteger(String amount) throws Exception {
		given(10, 9, 9, 8);
		post("bet", amount);
		assertEquals(400, status);
		clearReply();
		post("bet", null);
		assertEquals(400, status);
		clearReply();
		assertEquals(1, phase(post("state")));
	}
}
