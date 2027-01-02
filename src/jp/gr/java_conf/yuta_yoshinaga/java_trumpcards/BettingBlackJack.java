package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/// @class BettingBlackJack
/// @brief Go互換のブラックジャックの状態とルール
public class BettingBlackJack {
	static final int PHASE_BET = 1; //!< ベットを受け付ける段階
	static final int PHASE_INSURANCE = 3; //!< インシュランスを選ぶ段階
	static final int PHASE_ACTION = 4; //!< 手札を操作する段階
	static final int PHASE_END = 5; //!< ラウンド終了
	static final int PHASE_EARLY_SURRENDER = 6; //!< アーリーサレンダーを選ぶ段階
	static final int RESULT_WIN = 1; //!< 勝ち
	static final int RESULT_DRAW = 0; //!< 引き分け
	static final int RESULT_LOSE = -1; //!< 負け
	static final int DOUBLE_BLOCK_NONE = 0; //!< ダブルダウン可能
	static final int DOUBLE_BLOCK_WRONG_PHASE = 1; //!< 操作段階ではない
	static final int DOUBLE_BLOCK_NOT_TWO_CARDS = 2; //!< 手札が二枚ではない
	static final int DOUBLE_BLOCK_SPLIT_NO_DAS = 3; //!< スプリット後のダブル不可
	static final int DOUBLE_BLOCK_INSUFFICIENT_CHIPS = 5; //!< ダブルダウンに使うチップの不足
	static final int DEFAULT_CHIPS = 1000; //!< 初期チップ
	static final int MIN_BET = 10; //!< 最低賭け金
	static final int MAX_BET = 10000; //!< 最高賭け金
	static final int BLACKJACK_SCORE = 21; //!< ブラックジャックの点数
	static final int DEALER_STAND_SCORE = 17; //!< ディーラーが止まる点数
	static final int MAX_FIRST_HANDS = 3; //!< 一度に賭けられる手札数の上限
	static final int MAX_HANDS = 4; //!< 一ラウンドの最大手札数
	static final int MAX_MULTI_HANDS = 8; //!< 複数手札開始時の最大手札数
	static final int SIDE_BET_PERFECT_PAIRS = 1; //!< Perfect Pairsの識別番号
	static final int SIDE_BET_TWENTY_ONE_PLUS_3 = 2; //!< ポーカー役の識別番号
	private static final List<Integer> DECK_COUNTS = List.of(1, 2, 4, 6, 8); //!< 選べるデッキ数
	private int phase = PHASE_BET; //!< 現在の段階
	private int chips; //!< プレイヤーのチップ
	private List<BettingHand> hands = new ArrayList<>(List.of(new BettingHand(List.of(), 0, false))); //!< プレイヤー手札
	private List<Card> dealer = new ArrayList<>(); //!< ディーラー手札
	private List<BettingCpuSeat> seats = new ArrayList<>(); //!< コンピュータ席
	private int runningCount; //!< ランニングカウント
	private int currentHandIdx; //!< 操作中の手札位置
	private int insuranceBet; //!< インシュランス額
	private boolean insuranceAvailable; //!< このラウンドでインシュランスを選べたか
	private BettingRules rules = BettingRules.DEFAULT; //!< テーブル設定
	private int deckCount; //!< デッキ数
	private boolean deckCountChanged; //!< デッキ数変更済みか
	private boolean hintEnabled; //!< ヒント有効フラグ
	private int multiHandCount = 1; //!< 開始時の手札数
	private int perfectPairsBet; //!< Perfect Pairsベット
	private int twentyOnePlus3Bet; //!< ポーカー役の賭け金
	private List<SideBetResult> sideBetResults = new ArrayList<>(); //!< サイドベット結果
	private List<Card> deck; //!< 山札
	private int drawn; //!< 山札から引いた枚数
	private final IntFunction<List<Card>> newDeck; //!< 山札生成関数
	private final List<LogEntry> log = new ArrayList<>(); //!< ラウンドの操作記録

	/// @brief 初期チップと山札生成関数で状態を作る
	/// @fn BettingBlackJack(int chips, int deckCount, IntFunction<List<Card>> newDeck)
	/// @param[in] chips 開始チップ
	/// @param[in] deckCount 使用するデッキ数
	/// @param[in] newDeck デッキ数から山札を作る関数
	BettingBlackJack(int chips, int deckCount, IntFunction<List<Card>> newDeck) {
		this.chips = chips;
		this.newDeck = newDeck;
		this.deckCount = deckCount;
		replaceDeck();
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

	/// @brief ヒントを切り替える
	void toggleHint() {
		hintEnabled = !hintEnabled;
	}

	/// @brief ヒント状態を返す
	/// @return ヒントが有効か
	boolean hintEnabled() {
		return hintEnabled;
	}

	/// @brief ルールを返す
	/// @return 現在のテーブル設定
	BettingRules rules() {
		return rules;
	}

	/// @brief デッキ数を返す
	/// @return 現在のデッキ数
	int deckCount() {
		return deckCount;
	}

	/// @brief 開始手札数を返す
	/// @return ベット開始時の手札数
	int multiHandCount() {
		return multiHandCount;
	}

	/// @brief Perfect Pairs額を返す
	/// @return サイドベット額
	int perfectPairsBet() {
		return perfectPairsBet;
	}

	/// @brief ポーカー役の賭け金を返す
	/// @return サイドベット額
	int twentyOnePlus3Bet() {
		return twentyOnePlus3Bet;
	}

	/// @brief サイドベット結果を返す
	/// @return 変更できない結果一覧
	List<SideBetResult> sideBetResults() {
		return List.copyOf(sideBetResults);
	}

	/// @brief 終了したラウンドの変更できないログを返す
	/// @fn List<LogEntry> log()
	/// @return ログ一覧
	List<LogEntry> log() {
		if (phase == PHASE_END) {
			return List.copyOf(log);
		}
		return List.of();
	}

	/// @brief 現在手札でダブルダウンできない理由を返す
	/// @fn int doubleDownBlock()
	/// @return 不可理由コード
	int doubleDownBlock() {
		if (phase != PHASE_ACTION) {
			return DOUBLE_BLOCK_WRONG_PHASE;
		}
		BettingHand hand = current();
		if (hand.cards().size() != 2) {
			return DOUBLE_BLOCK_NOT_TWO_CARDS;
		}
		if (hand.fromSplit() && !rules.doubleAfterSplit()) {
			return DOUBLE_BLOCK_SPLIT_NO_DAS;
		}
		if (chips < hand.bet()) {
			return DOUBLE_BLOCK_INSUFFICIENT_CHIPS;
		}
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
		perfectPairsBet = 0;
		twentyOnePlus3Bet = 0;
		sideBetResults.clear();
		multiHandCount = 1;
		if (chips < MIN_BET) {
			chips = DEFAULT_CHIPS;
		}
		if (deckCountChanged || (deck.size() - drawn) * 100 < deck.size() * (100 - rules.deckPenetration())) {
			replaceDeck();
		}
		resetSeats();
	}

	/// @brief 現在のデッキ数で山札を置き換える
	private void replaceDeck() {
		deck = newDeck.apply(deckCount);
		deckCountChanged = false;
		drawn = 0;
		runningCount = 0;
	}

	/// @brief 賭けを受けてカードを配り、サイドベットを精算する
	/// @param[in] amount 一手札の賭け金
	/// @param[in] ppBet Perfect Pairsの賭け金
	/// @param[in] t3Bet ポーカー役の賭け金
	/// @param[in] handCount 開始する手札数。0は一手札
	void bet(int amount, int ppBet, int t3Bet, int handCount) {
		int checkedHandCount = checkBet(amount, ppBet, t3Bet, handCount);
		List<List<Card>> dealt = dealHands(checkedHandCount);
		chips -= amount * checkedHandCount + ppBet + t3Bet;
		hands = new ArrayList<>();
		for (List<Card> cards : dealt) {
			hands.add(new BettingHand(cards, amount, false));
		}
		multiHandCount = checkedHandCount;
		perfectPairsBet = ppBet;
		twentyOnePlus3Bet = t3Bet;
		settleSideBets();
		append(0, "bet", "bet", Map.of("amount", Integer.toString(amount)), List.of());
		for (BettingCpuSeat seat : seats) {
			seat.bet(this, decisionCount());
		}
		countDealtCards();
		if (dealer.getFirst().getValue() == 1) {
			insuranceAvailable = true;
			for (BettingCpuSeat seat : seats) {
				seat.insure(decisionCount());
			}
			phase = PHASE_INSURANCE;
		} else {
			afterInsurance();
		}
	}

	/// @brief 賭け額と手札数を順番に検証する
	/// @param[in] amount 一手札の賭け金
	/// @param[in] ppBet Perfect Pairsの賭け金
	/// @param[in] t3Bet ポーカー役の賭け金
	/// @param[in] handCount 開始する手札数
	/// @return 0を1に直した手札数
	private int checkBet(int amount, int ppBet, int t3Bet, int handCount) {
		require(phase == PHASE_BET, "Bet is only allowed during the bet phase.");
		require(amount >= MIN_BET && amount <= MAX_BET && amount % MIN_BET == 0, "Invalid bet amount.");
		int checkedHandCount = handCount == 0 ? 1 : handCount;
		require(checkedHandCount >= 1 && checkedHandCount <= MAX_FIRST_HANDS, "Invalid hand count. Must be 1-3.");
		require(validSideBet(ppBet), "Invalid Perfect Pairs bet amount.");
		require(validSideBet(t3Bet), "Invalid poker-hand side bet amount.");
		require(chips >= amount * checkedHandCount + ppBet + t3Bet, "Insufficient chips.");
		return checkedHandCount;
	}

	/// @brief 各手札とディーラーに二枚ずつ配る
	/// @param[in] handCount 手札数
	/// @return 配った手札
	private List<List<Card>> dealHands(int handCount) {
		List<List<Card>> dealt = new ArrayList<>();
		for (int index = 0; index < handCount; index++) {
			dealt.add(new ArrayList<>());
		}
		List<Card> dealerCards = new ArrayList<>();
		for (int round = 0; round < 2; round++) {
			for (List<Card> cards : dealt) {
				cards.add(draw());
			}
			dealerCards.add(draw());
		}
		dealer = dealerCards;
		return dealt;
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
		count(card);
		append(0, "hit", "hit", Map.of(), List.of(card));
		if (current().busted()) {
			advance();
		}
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
			case DOUBLE_BLOCK_SPLIT_NO_DAS -> throw new BettingRuleException("Double after split is not allowed.");
			case DOUBLE_BLOCK_INSUFFICIENT_CHIPS -> throw new BettingRuleException("Insufficient chips for double down.");
			default -> { }
		}
		BettingHand hand = current();
		Card card = draw();
		chips -= hand.bet();
		hand.setBet(hand.bet() * 2);
		hand.markDoubled();
		hand.addCard(card);
		count(card);
		if (!hand.busted()) {
			hand.stand();
		}
		append(0, "doubledown", "doubleDown", Map.of(), List.of(card));
		advance();
	}

	/// @brief 同じ値のカードを分けて一枚ずつ配る
	/// @fn void split()
	void split() {
		require(phase == PHASE_ACTION, "Split is not allowed now.");
		require(hands.size() < (multiHandCount > 1 ? MAX_MULTI_HANDS : MAX_HANDS), "Maximum number of hands reached.");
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
		count(firstDraw);
		count(secondDraw);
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
		require(rules.surrenderRule() != BettingRules.SURRENDER_NONE, "Surrender is disabled.");
		require(current().canSurrender(), "Surrender is not allowed for this hand.");
		surrenderCurrent("surrender");
		advance();
	}

	/// @brief アーリーサレンダーを行う
	/// @fn void earlySurrender()
	void earlySurrender() {
		require(phase == PHASE_EARLY_SURRENDER, "Early surrender is not available now.");
		surrenderCurrent("earlySurrender");
		advanceEarlySurrender();
	}

	/// @brief アーリーサレンダーを辞退する
	/// @fn void declineEarlySurrender()
	void declineEarlySurrender() {
		require(phase == PHASE_EARLY_SURRENDER, "Decline early surrender is not available now.");
		advanceEarlySurrender();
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
		for (BettingHand hand : hands) {
			if (hand.natural()) {
				hand.stand();
			}
		}
		advance();
	}

	/// @brief 次のアーリーサレンダー手札へ進む
	private void advanceEarlySurrender() {
		for (int index = currentHandIdx + 1; index < hands.size(); index++) {
			if (hands.get(index).canSurrender()) {
				currentHandIdx = index;
				return;
			}
		}
		startAction();
	}

	/// @brief インシュランス後にアーリーサレンダーか通常操作へ進む
	/// @fn private void afterInsurance()
	private void afterInsurance() {
		if (rules.surrenderRule() == BettingRules.SURRENDER_EARLY) {
			for (BettingCpuSeat seat : seats) {
				seat.surrenderEarly(this);
			}
			phase = PHASE_EARLY_SURRENDER;
			currentHandIdx = 0;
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
		for (BettingCpuSeat seat : seats) {
			seat.play(this);
		}
		count(dealer.get(1));
		dealerPlayIfNeeded();
		finish();
	}

	/// @brief ルールに従ってディーラーを進行させる
	/// @fn private void dealerPlayIfNeeded()
	private void dealerPlayIfNeeded() {
		if (allHands().allMatch(hand -> hand.busted() || hand.surrendered())) {
			return;
		}
		while (dealerMustHit() && drawn < deck.size()) {
			Card card = draw();
			dealer.add(card);
			count(card);
			append(-1, "dealerhit", "dealerHit", Map.of(), List.of(card));
		}
		append(-1, "dealerstand", "dealerStand");
	}

	/// @brief インシュランスと各手札を精算してラウンドを終了する
	/// @fn private void finish()
	private void finish() {
		boolean dealerNatural = BettingHand.isBlackJack(dealer);
		if (dealerNatural) {
			chips += insuranceBet * 3;
		}
		for (BettingHand hand : hands) {
			chips += settle(hand);
		}
		for (BettingCpuSeat seat : seats) {
			seat.settle(this, dealerNatural);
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

	/// @brief 一手札を判定して戻り額を返す
	/// @param[in] hand 精算する手札
	/// @return 賭け金を含む戻り額
	int settle(BettingHand hand) {
		boolean dealerNatural = BettingHand.isBlackJack(dealer);
		int result = judge(hand, dealerNatural);
		hand.setResult(result);
		if (hand.surrendered()) {
			hand.setNetChange(-(hand.bet() - hand.bet() / 2));
			return 0;
		}
		int net = result * hand.bet();
		if (result == RESULT_WIN && hand.natural()) {
			net = hand.bet() * 3 / 2;
		}
		hand.setNetChange(net);
		return hand.bet() + net;
	}

	/// @brief ディーラーと手札の勝敗を判定する
	/// @fn private int judge(BettingHand hand, boolean dealerNatural)
	/// @param[in] hand 判定する手札
	/// @param[in] dealerNatural ディーラーがナチュラルか
	/// @return 勝ち1、引分0、負け-1
	private int judge(BettingHand hand, boolean dealerNatural) {
		if (hand.surrendered() || hand.busted()) {
			return RESULT_LOSE;
		}
		int playerScore = hand.score();
		int dealerScore = BettingHand.score(dealer);
		if (dealerScore > BLACKJACK_SCORE || playerScore > dealerScore) {
			return RESULT_WIN;
		}
		if (playerScore < dealerScore) {
			return RESULT_LOSE;
		}
		// 同点なら、ナチュラルの側だけが勝つ。
		return Boolean.compare(hand.natural(), dealerNatural);
	}

	/// @brief 山札が残っていればカードを引く
	/// @return 引いたカード。枯渇時はnull
	Card tryDraw() {
		if (drawn >= deck.size()) {
			return null;
		}
		return deck.get(drawn++);
	}

	/// @brief 山札からカードを引き、枯渇時に拒否する
	/// @return 引いたカード
	private Card draw() {
		Card card = tryDraw();
		if (card == null) {
			throw new BettingRuleException("deck exhausted");
		}
		return card;
	}

	/// @brief 可視カードをカウントする
	/// @param[in] card 数えるカード
	void count(Card card) {
		if (rules.countingEnabled()) {
			runningCount += BettingCounting.value(card, rules.countingSystem());
		}
	}

	/// @brief ランニングカウントを返す
	/// @return ランニングカウント
	int runningCount() {
		return runningCount;
	}

	/// @brief 残り山札数からトゥルーカウントを返す
	/// @return トゥルーカウント
	double trueCount() {
		if (!BettingCounting.isBalanced(rules.countingSystem())) {
			return 0;
		}
		return runningCount / Math.max(1.0, (deck.size() - drawn) / 52.0);
	}

	/// @brief CPUが賭け金とインシュランスを決めるカウントを返す
	/// @return 数えないときは0、KOではランニングカウント、ほかはトゥルーカウント
	private double decisionCount() {
		if (!rules.countingEnabled()) {
			return 0;
		}
		return BettingCounting.isBalanced(rules.countingSystem()) ? trueCount() : runningCount;
	}

	/// @brief 全員の手札を、プレイヤー、CPUの順に返す
	/// @return 手札
	private Stream<BettingHand> allHands() {
		return Stream.concat(hands.stream(), seats.stream().flatMap(seat -> seat.hands().stream()));
	}

	/// @brief 配ったカードのうち、見えているものをすべて数える
	private void countDealtCards() {
		allHands().flatMap(hand -> hand.cards().stream()).forEach(this::count);
		count(dealer.getFirst());
	}

	/// @brief CPU席を設定数に合わせて初期化する
	private void resetSeats() {
		if (seats.size() != rules.cpuPlayerCount()) {
			seats = new ArrayList<>();
			for (int index = 0; index < rules.cpuPlayerCount(); index++) {
				seats.add(new BettingCpuSeat());
			}
		} else {
			for (BettingCpuSeat seat : seats) {
				seat.reset();
			}
		}
	}

	/// @brief コンピュータ席を返す
	/// @return 変更できない席一覧
	List<BettingCpuSeat> seats() {
		return List.copyOf(seats);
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

	/// @brief サイドベットの金額が有効か判定する
	/// @param[in] amount 金額
	/// @return 有効ならtrue
	private static boolean validSideBet(int amount) {
		return amount == 0 || amount >= MIN_BET && amount <= MAX_BET && amount % MIN_BET == 0;
	}

	/// @brief 初期カードのサイドベットを精算する
	private void settleSideBets() {
		List<Card> cards = hands.getFirst().cards();
		Card first = cards.get(0);
		Card second = cards.get(1);
		settleSideBet(SIDE_BET_PERFECT_PAIRS, perfectPairsBet, BettingSideBet.perfectPairs(first, second));
		settleSideBet(SIDE_BET_TWENTY_ONE_PLUS_3, twentyOnePlus3Bet,
				BettingSideBet.twentyOnePlus3(first, second, dealer.getFirst()));
	}

	/// @brief サイドベット一つを精算する。賭けていなければ何もしない
	/// @param[in] betType サイドベットの識別番号
	/// @param[in] amount 賭け金
	/// @param[in] outcome 判定された役
	private void settleSideBet(int betType, int amount, BettingSideBet outcome) {
		if (amount == 0) {
			return;
		}
		int payout = amount * outcome.odds();
		if (payout > 0) {
			chips += amount + payout;
		}
		sideBetResults.add(new SideBetResult(betType, outcome, amount, payout));
	}

	/// @brief ディーラーがカードを引く規則か判定する
	/// @return 17未満、または規則上ソフト17であるか
	private boolean dealerMustHit() {
		int score = BettingHand.score(dealer);
		return score < DEALER_STAND_SCORE
				|| score == DEALER_STAND_SCORE && rules.dealerHitsSoft17() && BettingHand.isSoft(dealer);
	}

	/// @brief ルール設定を検証して変更する
	/// @param[in] change 現在値から新しい設定を作る関数
	void changeRules(UnaryOperator<BettingRules> change) {
		require(phase == PHASE_BET, "Config can only be changed during the bet phase.");
		BettingRules changed = change.apply(rules);
		if (changed.countingSystem() != rules.countingSystem()) {
			runningCount = 0;
		}
		rules = changed;
	}

	/// @brief デッキ数を検証して変更する
	/// @param[in] count 新しいデッキ数
	void setDeckCount(int count) {
		require(phase == PHASE_BET, "Deck count can only be changed during the bet phase.");
		require(DECK_COUNTS.contains(count), "Invalid deck count. Use 1, 2, 4, 6, or 8.");
		if (count != deckCount) {
			deckCountChanged = true;
		}
		deckCount = count;
	}

	/// @brief 現在のヒントを返す
	/// @return 推奨操作番号
	int suggestedAction() {
		if (!hintEnabled) {
			return BettingStrategy.NONE;
		}
		if (phase == PHASE_INSURANCE) {
			return BettingStrategy.DECLINE_INSURANCE;
		}
		if (phase == PHASE_EARLY_SURRENDER) {
			BettingHand hand = current();
			return advise(hand) == BettingStrategy.SURRENDER
					? BettingStrategy.SURRENDER : BettingStrategy.STAND;
		}
		if (phase != PHASE_ACTION) {
			return BettingStrategy.NONE;
		}
		BettingHand hand = current();
		return advise(hand);
	}

	/// @brief 手札がサレンダー可能か返す
	/// @param[in] hand 判定する手札
	/// @return 可能ならtrue
	boolean canSurrender(BettingHand hand) {
		return rules.surrenderRule() != BettingRules.SURRENDER_NONE && hand.canSurrender();
	}

	/// @brief ルールに従った推奨操作を返す
	/// @param[in] hand 判定する手札
	/// @return 推奨操作番号
	int advise(BettingHand hand) {
		int action = BettingStrategy.advise(hand, dealer.getFirst(), rules.dealerHitsSoft17());
		return action == BettingStrategy.SURRENDER && !canSurrender(hand)
				? BettingStrategy.unavailableSurrenderAdvice(hand) : action;
	}

	/// @brief 条件に違反した操作を拒否する
	/// @fn private static void require(boolean condition, String message)
	/// @param[in] condition 成立すべき条件
	/// @param[in] message 拒否理由
	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new BettingRuleException(message);
		}
	}

	/// @class SideBetResult
	/// @brief 精算済みサイドベットを表す値
	static final class SideBetResult {
		private final int betType; //!< サイドベット種類
		private final int resultType; //!< 成立した役の番号
		private final String resultName; //!< 成立した役の名前
		private final int betAmount; //!< 賭け金
		private final int payout; //!< 賭け金を含まない配当

		/// @brief サイドベット結果を作る
		/// @param[in] betType サイドベット種類
		/// @param[in] outcome 判定された役
		/// @param[in] betAmount 賭け金
		/// @param[in] payout 賭け金を含まない配当
		SideBetResult(int betType, BettingSideBet outcome, int betAmount, int payout) {
			this.betType = betType;
			this.resultType = outcome.type();
			this.resultName = outcome.label();
			this.betAmount = betAmount;
			this.payout = payout;
		}

		/// @brief 応答用のサイドベット種類を返す
		/// @return 種類番号
		int betType() {
			return betType;
		}

		/// @brief 成立した役の番号を返す
		/// @return 役番号
		int resultType() {
			return resultType;
		}

		/// @brief 成立した役の名前を返す
		/// @return 役名
		String resultName() {
			return resultName;
		}

		/// @brief 賭け金を返す
		/// @return 賭け金
		int betAmount() {
			return betAmount;
		}

		/// @brief 配当を返す
		/// @return 賭け金を含まない配当
		int payout() {
			return payout;
		}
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
			if (!detailParams.isEmpty()) {
				entry.put("detailParams", detailParams);
			}
			if (!cards.isEmpty()) {
				entry.put("cards", convertCards.apply(cards));
			}
			return entry;
		}
	}
}
