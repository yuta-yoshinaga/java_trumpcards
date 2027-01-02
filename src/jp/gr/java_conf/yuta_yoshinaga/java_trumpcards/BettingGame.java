package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import net.arnx.jsonic.JSON;

/// @class BettingGame
/// @brief Go互換ブラックジャックのコマンド窓口と応答変換
public class BettingGame {
	private static final Map<String, Class<?>> BET_OPTIONS = Map.of(
		"amount", Integer.class,
		"perfectPairsBet", Integer.class,
		"twentyOnePlus3Bet", Integer.class,
		"handCount", Integer.class
	); //!< ベットのオプション名と型
	private static final Map<String, Class<?>> RULE_OPTIONS = Map.of(
		"cpuPlayerCount", Integer.class,
		"countingSystem", Integer.class,
		"countingEnabled", Boolean.class,
		"surrenderRule", Integer.class,
		"deckPenetration", Integer.class,
		"dealerHitsSoft17", Boolean.class,
		"doubleAfterSplit", Boolean.class
	); //!< ルール設定名と型
	private final BettingBlackJack game; //!< ブラックジャック状態

	/// @brief シャッフルした標準山札でゲームを作る
	/// @fn BettingGame()
	public BettingGame() {
		this(BettingBlackJack.DEFAULT_CHIPS, 1, BettingGame::standardDeck);
	}

	/// @brief シャッフルした標準山札を返す
	/// @fn static List<Card> standardDeck(int deckCount)
	/// @param[in] deckCount デッキ数
	/// @return 全デッキをまとめてシャッフルした山札
	static List<Card> standardDeck(int deckCount) {
		List<Card> cards = new ArrayList<>();
		for (int deck = 0; deck < deckCount; deck++) {
			for (int suit = Card.DEF_CARD_TYPE_SPADE; suit <= Card.DEF_CARD_TYPE_DIAMOND; suit++) {
				for (int value = 1; value <= 13; value++) {
					Card card = new Card();
					card.setType(suit);
					card.setValue(value);
					cards.add(card);
				}
			}
		}
		Collections.shuffle(cards);
		return cards;
	}

	/// @brief チップと山札生成関数を指定してゲームを作る
	/// @fn BettingGame(int chips, int deckCount, IntFunction<List<Card>> newDeck)
	/// @param[in] chips 初期チップ
	/// @param[in] deckCount 使用するデッキ数
	/// @param[in] newDeck デッキ数を受けて山札を返す関数
	public BettingGame(int chips, int deckCount, IntFunction<List<Card>> newDeck) {
		game = new BettingBlackJack(chips, deckCount, newDeck);
	}

	/// @brief コマンドを実行せず現在状態を返す
	/// @fn public synchronized String state()
	/// @return 現在状態のJSON
	public synchronized String state() {
		return JSON.encode(view(null));
	}

	/// @brief ベット以外の操作を受け付けるラウンド中か返す
	/// @fn public synchronized boolean inRound()
	/// @return ベット段階と終了段階以外ならtrue
	public synchronized boolean inRound() {
		return game.phase() != BettingBlackJack.PHASE_BET && game.phase() != BettingBlackJack.PHASE_END;
	}

	/// @brief コマンドを実行してJSON応答を返す
	/// @fn synchronized String exec(String command, Map<String, ?> options)
	/// @param[in] command 実行するコマンド
	/// @param[in] options コマンドの値
	/// @return ゲーム状態またはログのJSON
	public synchronized String exec(String command, Map<String, ?> options) {
		Map<String, Object> values = validateOptions(options);
		if (command.equals("log")) {
			return JSON.encode(logView());
		}
		String refusal = null;
		try {
			run(command, values);
		} catch (BettingRuleException exception) {
			refusal = exception.getMessage();
		}
		return JSON.encode(view(refusal));
	}

	/// @fn private static Map<String, Object> validateOptions(Map<String, ?> options)
	/// @brief オプション名と値の型を全て検証する
	/// @param[in] options コマンド引数
	/// @return 検証済み値
	private static Map<String, Object> validateOptions(Map<String, ?> options) {
		Map<String, Object> values = new HashMap<>();
		for (Map.Entry<String, ?> entry : options.entrySet()) {
			Class<?> type = BET_OPTIONS.get(entry.getKey());
			if (type == null) {
				type = RULE_OPTIONS.get(entry.getKey());
			}
			if (type == null) {
				throw new IllegalArgumentException("Unknown option: " + entry.getKey());
			}
			if (!type.isInstance(entry.getValue())) {
				String expected = type == Integer.class ? "integer" : "boolean";
				throw new IllegalArgumentException(entry.getKey() + " must be a " + expected + ": " + entry.getValue());
			}
			values.put(entry.getKey(), entry.getValue());
		}
		return values;
	}

	/// @brief 指定されたルールをGoの検証順で標準設定に適用する
	/// @param[in] options 検証済みオプション
	/// @return 検証済みルール設定
	private static BettingRules settings(Map<String, Object> options) {
		BettingRules defaults = BettingRules.DEFAULT;
		return defaults
			.withCpuPlayerCount((int) options.getOrDefault("cpuPlayerCount", defaults.cpuPlayerCount()))
			.withCountingSystem((int) options.getOrDefault("countingSystem", defaults.countingSystem()))
			.withCountingEnabled((boolean) options.getOrDefault("countingEnabled", defaults.countingEnabled()))
			.withSurrenderRule((int) options.getOrDefault("surrenderRule", defaults.surrenderRule()))
			.withDeckPenetration((int) options.getOrDefault("deckPenetration", defaults.deckPenetration()))
			.withDealerHitsSoft17((boolean) options.getOrDefault("dealerHitsSoft17", defaults.dealerHitsSoft17()))
			.withDoubleAfterSplit((boolean) options.getOrDefault("doubleAfterSplit", defaults.doubleAfterSplit()));
	}

	/// @brief コマンドをルール状態に適用する
	/// @fn private void run(String command, Map<String, Object> options)
	/// @param[in] command 実行するコマンド
	/// @param[in] options 検証済みオプション
	private void run(String command, Map<String, Object> options) {
		int amount = (int) options.getOrDefault("amount", 0);
		int pp = (int) options.getOrDefault("perfectPairsBet", 0);
		int t3 = (int) options.getOrDefault("twentyOnePlus3Bet", 0);
		int count = (int) options.getOrDefault("handCount", 0);
		switch (command) {
			case "reset" -> {
				game.reset();
				if (options.keySet().stream().anyMatch(RULE_OPTIONS::containsKey)) {
					game.changeRules(ignored -> settings(options));
					game.reset();
				}
			}
			case "bet" -> game.bet(amount, pp, t3, count);
			case "hit" -> game.hit();
			case "stand" -> game.stand();
			case "doubledown" -> game.doubleDown();
			case "split" -> game.split();
			case "insurance" -> game.insurance();
			case "declineinsurance" -> game.declineInsurance();
			case "surrender" -> game.surrender();
			case "earlysurrender" -> game.earlySurrender();
			case "declineearlysurrender" -> game.declineEarlySurrender();
			case "setsurrenderrule" -> game.changeRules(rules -> rules.withSurrenderRule(amount));
			case "togglehint" -> game.toggleHint();
			case "togglesoft17" -> game.changeRules(rules -> rules.withDealerHitsSoft17(!rules.dealerHitsSoft17()));
			case "toggledas" -> game.changeRules(rules -> rules.withDoubleAfterSplit(!rules.doubleAfterSplit()));
			case "setpenetration" -> game.changeRules(rules -> rules.withDeckPenetration(amount));
			case "togglecounting" -> game.changeRules(rules -> rules.withCountingEnabled(!rules.countingEnabled()));
			case "setcountingsystem" -> game.changeRules(rules -> rules.withCountingSystem(amount));
			case "setcpucount" -> game.changeRules(rules -> rules.withCpuPlayerCount(amount));
			case "setdeckcount" -> game.setDeckCount(amount);
			default -> throw new IllegalArgumentException("Unknown command: " + command);
		}
	}

	/// @brief 現在のラウンドログを応答形式で返す
	/// @fn private Map<String, Object> logView()
	/// @return ログ応答
	private Map<String, Object> logView() {
		List<Map<String, Object>> entries = new ArrayList<>();
		for (BettingBlackJack.LogEntry entry : game.log()) {
			entries.add(entry.toMap(this::cardViews));
		}
		return Map.of("entries", entries);
	}

	/// @brief 現在状態をGo互換の応答マップにする
	/// @fn private Map<String, Object> view(String refusal)
	/// @param[in] refusal 拒否理由
	/// @return 応答マップ
	private Map<String, Object> view(String refusal) {
		boolean ended = game.phase() == BettingBlackJack.PHASE_END;
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("dealer", dealerView(ended));
		out.put("player", playerView());
		out.put("hands", handViews(ended));
		out.put("currentHandIdx", game.currentHandIdx());
		out.put("phase", game.phase());
		out.put("doubleDownBlock", game.doubleDownBlock());
		out.put("insuranceBet", game.insuranceBet());
		out.put("insuranceAvailable", game.insuranceAvailable());
		out.put("hintEnabled", game.hintEnabled());
		out.put("suggestedAction", game.suggestedAction());
		out.put("deckCount", game.deckCount());
		out.put("multiHandCount", game.multiHandCount());
		out.put("perfectPairsBet", game.perfectPairsBet());
		out.put("twentyOnePlus3Bet", game.twentyOnePlus3Bet());
		out.put("dealerHitsSoft17", game.rules().dealerHitsSoft17());
		out.put("doubleAfterSplit", game.rules().doubleAfterSplit());
		out.put("deckPenetration", game.rules().deckPenetration());
		if (!game.sideBetResults().isEmpty()) {
			List<Map<String, Object>> sideBetResults = new ArrayList<>();
			for (BettingBlackJack.SideBetResult result : game.sideBetResults()) {
				sideBetResults.add(sideBetView(result));
			}
			out.put("sideBetResults", sideBetResults);
		}
		out.put("countingEnabled", game.rules().countingEnabled());
		out.put("countingSystem", game.rules().countingSystem());
		out.put("cpuPlayerCount", game.rules().cpuPlayerCount());
		out.put("runningCount", game.runningCount());
		double trueCount = game.trueCount();
		if (trueCount == Math.rint(trueCount)) {
			out.put("trueCount", (int) trueCount);
		} else {
			out.put("trueCount", trueCount);
		}
		if (!game.seats().isEmpty()) {
			out.put("cpuPlayers", game.seats().stream().map(this::cpuView).toList());
		}
		out.put("surrenderRule", game.rules().surrenderRule());
		addMessage(out, refusal, ended);
		return out;
	}

	/// @brief CPU席を応答マップにする。勝敗と増減は、Goと同じく終了後も含めない
	/// @param[in] seat CPU席
	/// @return CPU席の応答
	private Map<String, Object> cpuView(BettingCpuSeat seat) {
		Map<String, Object> cpu = new LinkedHashMap<>();
		cpu.put("chips", seat.chips());
		cpu.put("hands", seat.hands().stream().map(hand -> handView(hand, false)).toList());
		cpu.put("insuranceBet", seat.insuranceBet());
		return cpu;
	}

	/// @brief サイドベット結果を応答マップにする
	/// @param[in] result 精算済み結果
	/// @return Go互換の結果マップ
	private Map<String, Object> sideBetView(BettingBlackJack.SideBetResult result) {
		Map<String, Object> view = new LinkedHashMap<>();
		view.put("betType", result.betType());
		view.put("resultType", result.resultType());
		view.put("resultName", result.resultName());
		view.put("betAmount", result.betAmount());
		view.put("payout", result.payout());
		return view;
	}

	/// @brief ディーラー情報を伏せ札規則に沿って作る
	/// @fn private Map<String, Object> dealerView(boolean ended)
	/// @param[in] ended ラウンド終了済みか
	/// @return ディーラー情報
	private Map<String, Object> dealerView(boolean ended) {
		List<Card> cards = game.dealer();
		List<Card> visible = ended ? cards : cards.stream().limit(1).toList();
		Map<String, Object> dealer = new LinkedHashMap<>();
		dealer.put("score", ended ? BettingHand.score(cards) : 0);
		dealer.put("cards", cardViews(visible));
		dealer.put("chips", BettingBlackJack.DEFAULT_CHIPS);
		return dealer;
	}

	/// @brief プレイヤー共通情報を作る
	/// @fn private Map<String, Object> playerView()
	/// @return プレイヤー情報
	private Map<String, Object> playerView() {
		Map<String, Object> player = new LinkedHashMap<>();
		player.put("score", 0);
		player.put("cards", null);
		player.put("chips", game.chips());
		return player;
	}

	/// @brief 各手札の応答を作る
	/// @param[in] ended ラウンド終了済みか
	/// @return 手札の応答一覧
	private List<Map<String, Object>> handViews(boolean ended) {
		List<Map<String, Object>> views = new ArrayList<>();
		for (BettingHand hand : game.hands()) {
			views.add(handView(hand, ended));
		}
		return views;
	}

	/// @brief 一手札の応答を作る
	/// @fn private Map<String, Object> handView(BettingHand hand, boolean ended)
	/// @param[in] hand 応答する手札
	/// @param[in] ended ラウンド終了済みか
	/// @return 手札の応答
	private Map<String, Object> handView(BettingHand hand, boolean ended) {
		Map<String, Object> view = new LinkedHashMap<>();
		List<Card> cards = hand.cards();
		view.put("score", hand.score());
		view.put("cards", cardViews(cards));
		view.put("bet", hand.bet());
		view.put("stood", hand.stood());
		view.put("doubled", hand.doubled());
		view.put("busted", hand.busted());
		view.put("isBlackJack", BettingHand.isBlackJack(cards));
		view.put("canSplit", hand.canSplit());
		view.put("surrendered", hand.surrendered());
		view.put("canSurrender", game.canSurrender(hand));
		if (ended) {
			view.put("result", hand.result());
			view.put("netChange", hand.netChange());
		}
		view.put("bonusKey", "");
		view.put("bonusAmount", 0);
		return view;
	}

	/// @brief 拒否または終了結果のメッセージを加える
	/// @fn private void addMessage(Map<String, Object> out, String refusal, boolean ended)
	/// @param[in] out 応答マップ
	/// @param[in] refusal 拒否理由
	/// @param[in] ended ラウンド終了済みか
	private void addMessage(Map<String, Object> out, String refusal, boolean ended) {
		if (refusal != null) {
			out.put("message", refusal);
			return;
		}
		if (!ended) {
			out.put("message", "");
			return;
		}
		BettingHand first = game.hands().getFirst();
		String message;
		String code;
		if (first.result() == BettingBlackJack.RESULT_WIN) {
			message = "You are the winner.";
			code = "blackjack.result.win";
		} else if (first.result() == BettingBlackJack.RESULT_DRAW) {
			message = "It is a draw.";
			code = "blackjack.result.draw";
		} else {
			message = "It is your loss.";
			code = "blackjack.result.lose";
		}
		out.put("message", message);
		out.put("messageCode", code);
	}

	/// @brief エンジンカードをJSON応答用カードに変換する
	/// @param[in] cards エンジンのカード一覧
	/// @return designとvalueを持つカード一覧
	private List<Map<String, Object>> cardViews(List<Card> cards) {
		List<Map<String, Object>> views = new ArrayList<>();
		for (Card card : cards) {
			Map<String, Object> view = new LinkedHashMap<>();
			view.put("design", design(card));
			view.put("value", card.getValue());
			views.add(view);
		}
		return views;
	}

	/// @brief カードのスート名を返す
	/// @fn private String design(Card card)
	/// @param[in] card 対象カード
	/// @return JSON応答のスート名
	private String design(Card card) {
		return switch (card.getType()) {
			case Card.DEF_CARD_TYPE_SPADE -> "SPADE";
			case Card.DEF_CARD_TYPE_CLOVER -> "CLOVER";
			case Card.DEF_CARD_TYPE_HEART -> "HEART";
			case Card.DEF_CARD_TYPE_DIAMOND -> "DIAMOND";
			default -> throw new IllegalArgumentException("Unsupported card design: " + card.getType());
		};
	}
}
