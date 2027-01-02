package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntFunction;

/// @class BettingBlackJack
/// @brief Go互換の基本ブラックジャック状態とルール
public class BettingBlackJack {
	static final int PHASE_BET = 1; //!< ベットを受け付ける段階
	static final int PHASE_INSURANCE = 3; //!< インシュランスを選ぶ段階
	static final int PHASE_ACTION = 4; //!< 手札を操作する段階
	static final int PHASE_END = 5; //!< ラウンド終了
	static final int PHASE_EARLY_SURRENDER = 6; //!< アーリーサレンダーを選ぶ段階
	static final int SURRENDER_LATE = 0; //!< レイトサレンダー
	static final int SURRENDER_EARLY = 1; //!< アーリーサレンダー
	static final int SURRENDER_NONE = 2; //!< サレンダーなし
	static final int RESULT_WIN = 1; //!< 勝ち
	static final int RESULT_DRAW = 0; //!< 引き分け
	static final int RESULT_LOSE = -1; //!< 負け
	static final int DOUBLE_BLOCK_NONE = 0; //!< ダブルダウン可能
	static final int DOUBLE_BLOCK_WRONG_PHASE = 1; //!< 操作段階ではない
	static final int DOUBLE_BLOCK_NOT_TWO_CARDS = 2; //!< 手札が二枚ではない
	static final int DOUBLE_BLOCK_INSUFFICIENT_CHIPS = 5; //!< ダブルダウンに使うチップの不足
	static final int DEFAULT_CHIPS = 1000; //!< 初期チップ
	static final int MIN_BET = 10; //!< 最低賭け金
	static final int MAX_BET = 10000; //!< 最高賭け金
	static final int BLACKJACK_SCORE = 21; //!< ブラックジャックの点数
	static final int DEALER_STAND_SCORE = 17; //!< ディーラーが止まる点数
	static final int MAX_HANDS = 4; //!< 一ラウンドの最大手札数
	static final int DECK_PENETRATION = 75; //!< 作り直すまでに使う山札の割合(%)
	private int phase = PHASE_BET; //!< 現在の段階
	private int chips; //!< プレイヤーのチップ
	private List<BettingHand> hands = new ArrayList<>(List.of(new BettingHand(List.of(), 0, false))); //!< プレイヤー手札
	private List<Card> dealer = new ArrayList<>(); //!< ディーラー手札
	private int currentHandIdx; //!< 操作中の手札位置
	private int insuranceBet; //!< インシュランス額
	private boolean insuranceAvailable; //!< このラウンドでインシュランスを選べたか
	private int surrenderRule; //!< サレンダーの方式
	private List<Card> deck; //!< 山札
	private int drawn; //!< 山札から引いた枚数
	private final IntFunction<List<Card>> newDeck; //!< 山札生成関数
	private final List<LogEntry> log = new ArrayList<>(); //!< ラウンドの操作記録

	/// @brief 初期チップと山札生成関数で状態を作る
	/// @fn BettingBlackJack(int chips, IntFunction<List<Card>> newDeck)
	/// @param[in] chips 開始チップ
	/// @param[in] newDeck デッキ数から山札を作る関数
	BettingBlackJack(int chips, IntFunction<List<Card>> newDeck) {
		this.chips = chips;
		this.newDeck = newDeck;
		this.deck = newDeck.apply(1);
	}

	/// @brief 現在の段階を返す
	/// @fn int phase()
	/// @return 段階番号
	int phase() {
		return phase;
	}

	/// @brief 現在のチップを返す
	/// @fn int chips()
	/// @return チップ数
	int chips() {
		return chips;
	}

	/// @brief 変更できない手札一覧を返す
	/// @fn List<BettingHand> hands()
	/// @return 手札一覧
	List<BettingHand> hands() {
		return List.copyOf(hands);
	}

	/// @brief 変更できないディーラーカード一覧を返す
	/// @fn List<Card> dealer()
	/// @return ディーラーカード
	List<Card> dealer() {
		return List.copyOf(dealer);
	}

	/// @brief 操作中の手札位置を返す
	/// @fn int currentHandIdx()
	/// @return 手札位置
	int currentHandIdx() {
		return currentHandIdx;
	}

	/// @brief インシュランス額を返す
	/// @fn int insuranceBet()
	/// @return インシュランス額
	int insuranceBet() {
		return insuranceBet;
	}

	/// @brief このラウンドでインシュランスを選べたか
	/// @fn boolean insuranceAvailable()
	/// @return このラウンドでインシュランスを選べたか
	boolean insuranceAvailable() {
		return insuranceAvailable;
	}

	/// @brief サレンダー方式を返す
	/// @fn int surrenderRule()
	/// @return 方式の番号
	int surrenderRule() {
		return surrenderRule;
	}

	/// @brief 終了したラウンドの変更できないログを返す
	/// @fn List<LogEntry> log()
	/// @return ログ一覧
	List<LogEntry> log() {
		return phase == PHASE_END ? List.copyOf(log) : List.of();
	}

	/// @brief 現在手札でダブルダウンできない理由を返す
	/// @fn int doubleDownBlock()
	/// @return 不可理由コード
	int doubleDownBlock() {
		if (phase != PHASE_ACTION) return DOUBLE_BLOCK_WRONG_PHASE;
		BettingHand hand = current();
		if (hand.cards().size() != 2) return DOUBLE_BLOCK_NOT_TWO_CARDS;
		if (chips < hand.bet()) return DOUBLE_BLOCK_INSUFFICIENT_CHIPS;
		return DOUBLE_BLOCK_NONE;
	}

	/// @brief 次のラウンドの賭け段階に戻す
	/// @fn void reset()
	void reset() {
		phase = PHASE_BET;
		hands = new ArrayList<>(List.of(new BettingHand(List.of(), 0, false)));
		dealer = new ArrayList<>();
		currentHandIdx = 0;
		insuranceBet = 0;
		insuranceAvailable = false;
		log.clear();
		if (chips < MIN_BET) chips = DEFAULT_CHIPS;
		if ((deck.size() - drawn) * 100 < deck.size() * (100 - DECK_PENETRATION)) {
			deck = newDeck.apply(1);
			drawn = 0;
		}
	}

	/// @brief 賭けを受けてカードを配る
	/// @fn void bet(int amount)
	/// @param[in] amount 一手札の賭け金
	void bet(int amount) {
		require(phase == PHASE_BET, "Bet is only allowed during the bet phase.");
		require(amount >= MIN_BET && amount <= MAX_BET && amount % MIN_BET == 0, "Invalid bet amount.");
		require(chips >= amount, "Insufficient chips.");
		List<Card> playerCards = new ArrayList<>();
		List<Card> dealerCards = new ArrayList<>();
		playerCards.add(draw());
		dealerCards.add(draw());
		playerCards.add(draw());
		dealerCards.add(draw());
		chips -= amount;
		hands = new ArrayList<>(List.of(new BettingHand(playerCards, amount, false)));
		dealer = dealerCards;
		append(0, "bet", "bet", Map.of("amount", Integer.toString(amount)), List.of());
		if (dealer.getFirst().getValue() == 1) {
			insuranceAvailable = true;
			phase = PHASE_INSURANCE;
		} else {
			afterInsurance();
		}
	}

	/// @brief インシュランスを購入する
	/// @fn void insurance()
	void insurance() {
		require(phase == PHASE_INSURANCE, "Insurance is not available now.");
		int cost = hands.getFirst().bet() / 2;
		require(chips >= cost, "Insufficient chips for insurance.");
		chips -= cost;
		insuranceBet = cost;
		append(0, "insurance", "insurance");
		afterInsurance();
	}

	/// @brief インシュランスを辞退する
	/// @fn void declineInsurance()
	void declineInsurance() {
		require(phase == PHASE_INSURANCE, "Insurance decline is not available now.");
		append(0, "insurance", "declineInsurance");
		afterInsurance();
	}

	/// @brief 現在の手札に一枚引く
	/// @fn void hit()
	void hit() {
		require(phase == PHASE_ACTION, "Hit is not allowed now.");
		Card card = draw();
		current().addCard(card);
		append(0, "hit", "hit", Map.of(), List.of(card));
		if (current().busted()) advance();
	}

	/// @brief 現在の手札をスタンドする
	/// @fn void stand()
	void stand() {
		require(phase == PHASE_ACTION, "Stand is not allowed now.");
		current().stand();
		append(0, "stand", "stand");
		advance();
	}

	/// @brief 賭け金を倍にして一枚引き、手札を終える
	/// @fn void doubleDown()
	void doubleDown() {
		switch (doubleDownBlock()) {
			case DOUBLE_BLOCK_WRONG_PHASE -> throw new BettingRuleException("Double down is not allowed now.");
			case DOUBLE_BLOCK_NOT_TWO_CARDS -> throw new BettingRuleException("Double down is only allowed with 2 cards.");
			case DOUBLE_BLOCK_INSUFFICIENT_CHIPS -> throw new BettingRuleException("Insufficient chips for double down.");
			default -> { }
		}
		BettingHand hand = current();
		Card card = draw();
		chips -= hand.bet();
		hand.setBet(hand.bet() * 2);
		hand.markDoubled();
		hand.addCard(card);
		if (!hand.busted()) hand.stand();
		append(0, "doubledown", "doubleDown", Map.of(), List.of(card));
		advance();
	}

	/// @brief 同じ値のカードを分けて一枚ずつ配る
	/// @fn void split()
	void split() {
		require(phase == PHASE_ACTION, "Split is not allowed now.");
		require(hands.size() < MAX_HANDS, "Maximum number of hands reached.");
		BettingHand hand = current();
		require(hand.canSplit(), "Split is not allowed for this hand.");
		require(chips >= hand.bet(), "Insufficient chips for split.");
		List<Card> cards = hand.cards();
		Card first = cards.get(0);
		Card second = cards.get(1);
		Card firstDraw = draw();
		Card secondDraw = draw();
		BettingHand left = new BettingHand(List.of(first, firstDraw), hand.bet(), true);
		BettingHand right = new BettingHand(List.of(second, secondDraw), hand.bet(), true);
		chips -= hand.bet();
		hands.set(currentHandIdx, left);
		hands.add(currentHandIdx + 1, right);
		append(0, "split", "split");
		if (first.getValue() == 1) {
			left.stand();
			right.stand();
			advance();
		}
	}

	/// @brief レイトサレンダーを行う
	/// @fn void surrender()
	void surrender() {
		require(phase == PHASE_ACTION, "Surrender is not allowed now.");
		require(surrenderRule != SURRENDER_NONE, "Surrender is disabled.");
		require(current().canSurrender(), "Surrender is not allowed for this hand.");
		surrenderCurrent("surrender");
		advance();
	}

	/// @brief アーリーサレンダーを行う
	/// @fn void earlySurrender()
	void earlySurrender() {
		require(phase == PHASE_EARLY_SURRENDER, "Early surrender is not available now.");
		surrenderCurrent("earlySurrender");
		startAction();
	}

	/// @brief アーリーサレンダーを辞退する
	/// @fn void declineEarlySurrender()
	void declineEarlySurrender() {
		require(phase == PHASE_EARLY_SURRENDER, "Decline early surrender is not available now.");
		startAction();
	}

	/// @brief サレンダー方式を設定する
	/// @fn void setSurrenderRule(int rule)
	/// @param[in] rule サレンダー方式
	void setSurrenderRule(int rule) {
		require(phase == PHASE_BET, "Config can only be changed during the bet phase.");
		require(rule >= SURRENDER_LATE && rule <= SURRENDER_NONE, "surrender rule must be 0-2, got " + rule);
		surrenderRule = rule;
	}

	/// @brief 操作中の手札を返す
	/// @fn private BettingHand current()
	/// @return 操作中の手札
	private BettingHand current() {
		return hands.get(currentHandIdx);
	}

	/// @brief 現在の手札をサレンダー状態にして半額を返す
	/// @fn private void surrenderCurrent(String action)
	/// @param[in] action ログに記録する操作名
	private void surrenderCurrent(String action) {
		BettingHand hand = current();
		chips += hand.bet() / 2;
		hand.surrender();
		append(0, "surrender", action);
	}

	/// @brief 操作の段階へ進み、ナチュラルがあれば操作せずに精算する
	/// @fn private void startAction()
	private void startAction() {
		phase = PHASE_ACTION;
		currentHandIdx = 0;
		if (BettingHand.isBlackJack(dealer) || hands.stream().allMatch(BettingHand::natural)) {
			finish();
			return;
		}
		advance();
	}

	/// @brief インシュランス後にアーリーサレンダーか通常操作へ進む
	/// @fn private void afterInsurance()
	private void afterInsurance() {
		if (surrenderRule == SURRENDER_EARLY) {
			phase = PHASE_EARLY_SURRENDER;
			return;
		}
		startAction();
	}

	/// @brief 次の未完了手札へ進み、全手札が終われば精算する
	/// @fn private void advance()
	private void advance() {
		for (int index = 0; index < hands.size(); index++) {
			if (!hands.get(index).finished()) {
				currentHandIdx = index;
				return;
			}
		}
		dealerPlayIfNeeded();
		finish();
	}

	/// @brief ルールに従ってディーラーを進行させる
	/// @fn private void dealerPlayIfNeeded()
	private void dealerPlayIfNeeded() {
		if (hands.stream().allMatch(hand -> hand.busted() || hand.surrendered())) return;
		while (BettingHand.score(dealer) < DEALER_STAND_SCORE && drawn < deck.size()) {
			Card card = draw();
			dealer.add(card);
			append(-1, "dealerhit", "dealerHit", Map.of(), List.of(card));
		}
		append(-1, "dealerstand", "dealerStand");
	}

	/// @brief インシュランスと各手札を精算してラウンドを終了する
	/// @fn private void finish()
	private void finish() {
		boolean dealerNatural = BettingHand.isBlackJack(dealer);
		if (dealerNatural) chips += insuranceBet * 3;
		for (BettingHand hand : hands) {
			int result = judge(hand, dealerNatural);
			hand.setResult(result);
			if (hand.surrendered()) {
				hand.setNetChange(-(hand.bet() - hand.bet() / 2));
			} else {
				int net = 0;
				if (result == RESULT_LOSE) {
					net = -hand.bet();
				} else if (result == RESULT_WIN && hand.natural()) {
					net = hand.bet() * 3 / 2;
				} else if (result == RESULT_WIN) {
					net = hand.bet();
				}
				hand.setNetChange(net);
				chips += hand.bet() + net;
			}
		}
		phase = PHASE_END;
		int result = hands.getFirst().result();
		String detail;
		if (result == RESULT_WIN) {
			detail = "resultWin";
		} else if (result == RESULT_DRAW) {
			detail = "resultDraw";
		} else {
			detail = "resultLose";
		}
		append(-1, "result", detail);
	}

	/// @brief ディーラーと手札の勝敗を判定する
	/// @fn private int judge(BettingHand hand, boolean dealerNatural)
	/// @param[in] hand 判定する手札
	/// @param[in] dealerNatural ディーラーがナチュラルか
	/// @return 勝ち1、引分0、負け-1
	private int judge(BettingHand hand, boolean dealerNatural) {
		if (hand.surrendered() || hand.busted()) return RESULT_LOSE;
		int playerScore = hand.score();
		int dealerScore = BettingHand.score(dealer);
		if (dealerScore > BLACKJACK_SCORE || playerScore > dealerScore) return RESULT_WIN;
		if (playerScore < dealerScore) return RESULT_LOSE;
		// 同点なら、ナチュラルの側だけが勝つ。
		return Boolean.compare(hand.natural(), dealerNatural);
	}

	/// @brief 山札位置を進めてカードを引く
	/// @fn private Card draw()
	/// @return 引いたカード
	private Card draw() {
		if (drawn >= deck.size()) throw new BettingRuleException("deck exhausted");
		return deck.get(drawn++);
	}

	/// @brief カードも付随する値もない操作を記録する
	/// @fn private void append(int player, String action, String detail)
	/// @param[in] player 操作者
	/// @param[in] action 操作分類
	/// @param[in] detail 操作コード末尾
	private void append(int player, String action, String detail) {
		append(player, action, detail, Map.of(), List.of());
	}

	/// @brief 操作記録を末尾に追加する
	/// @fn private void append(int player, String action, String detail, Map<String, String> params, List<Card> cards)
	/// @param[in] player 操作者
	/// @param[in] action 操作分類
	/// @param[in] detail 操作コード末尾
	/// @param[in] params 付随する値。なければ空
	/// @param[in] cards 引いたカード。なければ空
	private void append(int player, String action, String detail, Map<String, String> params, List<Card> cards) {
		log.add(new LogEntry(log.size() + 1, player, action, "blackjack.log." + detail, params, cards));
	}

	/// @brief 条件に違反した操作を拒否する
	/// @fn private static void require(boolean condition, String message)
	/// @param[in] condition 成立すべき条件
	/// @param[in] message 拒否理由
	private static void require(boolean condition, String message) {
		if (!condition) throw new BettingRuleException(message);
	}

	/// @class LogEntry
	/// @brief ラウンド内の操作を表す記録
	static final class LogEntry {
		private final int turnNumber; //!< ラウンド内の操作番号
		private final int playerIdx; //!< 操作者。-1はディーラーまたは進行
		private final String actionType; //!< 操作の分類
		private final String detailCode; //!< 表示用の操作コード
		private final Map<String, String> detailParams; //!< 操作に付随する値
		private final List<Card> cards; //!< 操作で引いたカード

		/// @brief 操作記録を作る
		/// @fn LogEntry(int, int, String, String, Map<String, String>, List<Card>)
		/// @param[in] turnNumber ラウンド内の操作番号
		/// @param[in] playerIdx 操作者
		/// @param[in] actionType 操作分類
		/// @param[in] detailCode 表示用コード
		/// @param[in] detailParams 操作に付随する値
		/// @param[in] cards 操作で引いたカード
		LogEntry(int turnNumber, int playerIdx, String actionType, String detailCode,
				Map<String, String> detailParams, List<Card> cards) {
			this.turnNumber = turnNumber;
			this.playerIdx = playerIdx;
			this.actionType = actionType;
			this.detailCode = detailCode;
			this.detailParams = Map.copyOf(detailParams);
			this.cards = List.copyOf(cards);
		}

		/// @brief 応答用マップへ変換する
		/// @fn Map<String, Object> toMap(Function<List<Card>, List<Map<String, Object>>> convertCards)
		/// @param[in] convertCards カードの応答変換関数
		/// @return 操作記録の応答
		Map<String, Object> toMap(
				Function<List<Card>, List<Map<String, Object>>> convertCards) {
			Map<String, Object> entry = new LinkedHashMap<>();
			entry.put("turnNumber", turnNumber);
			entry.put("playerIdx", playerIdx);
			entry.put("actionType", actionType);
			entry.put("detailCode", detailCode);
			if (!detailParams.isEmpty()) entry.put("detailParams", detailParams);
			if (!cards.isEmpty()) entry.put("cards", convertCards.apply(cards));
			return entry;
		}
	}
}
