package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import net.arnx.jsonic.JSON;

/// @class BettingGame
/// @brief Go互換ブラックジャックのコマンド窓口と応答変換
public class BettingGame {
	private final BettingBlackJack game; //!< ブラックジャック状態

	/// @brief シャッフルした標準山札でゲームを作る
	/// @fn BettingGame()
	public BettingGame() {
		this(BettingBlackJack.DEFAULT_CHIPS, BettingGame::standardDeck);
	}

	/// @brief シャッフルした標準山札を返す
	/// @fn static List<Card> standardDeck(int deckCount)
	/// @param[in] deckCount デッキ数（現段階では常に1デッキのため未使用）
	/// @return シャッフルした52枚の山札
	static List<Card> standardDeck(int deckCount) {
		TrumpCards cards = new TrumpCards(0);
		cards.shuffle();
		return cards.getDeck();
	}

	/// @brief チップと山札生成関数を指定してゲームを作る
	/// @fn BettingGame(int chips, IntFunction<List<Card>> newDeck)
	/// @param[in] chips 初期チップ
	/// @param[in] newDeck デッキ数を受けて山札を返す関数
	public BettingGame(int chips, IntFunction<List<Card>> newDeck) {
		game = new BettingBlackJack(chips, newDeck);
	}

	/// @brief コマンドを実行してJSON応答を返す
	/// @fn synchronized String exec(String command, Map<String, ?> options)
	/// @param[in] command 実行するコマンド
	/// @param[in] options コマンドの値
	/// @return ゲーム状態またはログのJSON
	public synchronized String exec(String command, Map<String, ?> options) {
		int amount = amount(options);
		if (command.equals("log")) return JSON.encode(logView());
		String refusal = null;
		try {
			run(command, amount);
		} catch (BettingRuleException exception) {
			refusal = exception.getMessage();
		}
		return JSON.encode(view(refusal));
	}

	/// @brief amount引数を整数として取り出す
	/// @fn private static int amount(Map<String, ?> options)
	/// @param[in] options コマンド引数
	/// @return amount。nullならゼロ
	private static int amount(Map<String, ?> options) {
		Object value = options.get("amount");
		if (value == null) return 0;
		if (value instanceof Integer integer) return integer;
		throw new IllegalArgumentException("amount must be an integer: " + value);
	}

	/// @brief コマンドをルール状態に適用する
	/// @fn private void run(String command, int amount)
	/// @param[in] command 実行するコマンド
	/// @param[in] amount コマンドの整数値
	private void run(String command, int amount) {
		switch (command) {
			case "reset" -> game.reset();
			case "bet" -> game.bet(amount);
			case "hit" -> game.hit();
			case "stand" -> game.stand();
			case "doubledown" -> game.doubleDown();
			case "split" -> game.split();
			case "insurance" -> game.insurance();
			case "declineinsurance" -> game.declineInsurance();
			case "surrender" -> game.surrender();
			case "earlysurrender" -> game.earlySurrender();
			case "declineearlysurrender" -> game.declineEarlySurrender();
			case "setsurrenderrule" -> game.setSurrenderRule(amount);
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
		out.put("hintEnabled", false);
		out.put("suggestedAction", 0);
		out.put("deckCount", 1);
		out.put("multiHandCount", 1);
		out.put("perfectPairsBet", 0);
		out.put("twentyOnePlus3Bet", 0);
		out.put("dealerHitsSoft17", false);
		out.put("doubleAfterSplit", true);
		out.put("deckPenetration", BettingBlackJack.DECK_PENETRATION);
		out.put("countingEnabled", false);
		out.put("countingSystem", 0);
		out.put("cpuPlayerCount", 0);
		out.put("runningCount", 0);
		out.put("trueCount", 0);
		out.put("surrenderRule", game.surrenderRule());
		addMessage(out, refusal, ended);
		return out;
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
		view.put("canSurrender", game.surrenderRule() != BettingBlackJack.SURRENDER_NONE && hand.canSurrender());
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
