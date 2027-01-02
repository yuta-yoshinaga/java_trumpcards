package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.ArrayList;
import java.util.List;

/// @class BettingCpuSeat
/// @brief カウントに応じて行動するコンピュータ席
final class BettingCpuSeat {
	private static final int BASE_BET = 50; //!< 基本賭け金
	private static final int INSURANCE_COUNT = 3; //!< インシュランスを買う最小のカウント
	private int chips = BettingBlackJack.DEFAULT_CHIPS; //!< チップ
	private List<BettingHand> hands = new ArrayList<>(List.of(new BettingHand(List.of(), 0, false))); //!< 手札
	private int insuranceBet; //!< インシュランス額

	/// @brief 前ラウンドの手札を消す。チップは保ち、最低賭け金に足りなければ補充する
	void reset() {
		hands = new ArrayList<>(List.of(new BettingHand(List.of(), 0, false)));
		insuranceBet = 0;
		if (chips < BettingBlackJack.MIN_BET) {
			chips = BettingBlackJack.DEFAULT_CHIPS;
		}
	}

	/// @brief 席のチップを返す
	/// @return チップ数
	int chips() {
		return chips;
	}

	/// @brief 席の手札を返す
	/// @return 手札一覧
	List<BettingHand> hands() {
		return List.copyOf(hands);
	}

	/// @brief インシュランス額を返す
	/// @return 保険額
	int insuranceBet() {
		return insuranceBet;
	}

	/// @brief 判断用カウントからベット額を決める
	/// @param[in] count 判断用カウント
	/// @param[in] chips 使用可能なチップ
	/// @return 10単位に切り捨てたベット額
	static int countingBet(double count, int chips) {
		int step = (int) Math.max(1, Math.min(Math.floor(count), 5));
		int amount = Math.min(BASE_BET << (step - 1), chips);
		return amount / BettingBlackJack.MIN_BET * BettingBlackJack.MIN_BET;
	}

	/// @brief カウントに応じて賭けて二枚を引く
	/// @param[in] game ゲーム状態
	/// @param[in] decisionCount ベット判断時のカウント
	void bet(BettingBlackJack game, double decisionCount) {
		int amount = countingBet(decisionCount, chips);
		Card first = game.tryDraw();
		Card second = game.tryDraw();
		if (first == null || second == null) {
			return;
		}
		chips -= amount;
		hands = new ArrayList<>(List.of(new BettingHand(List.of(first, second), amount, false)));
	}

	/// @brief 条件に合えばインシュランスを購入する
	/// @param[in] decisionCount 配札後の判断用カウント
	void insure(double decisionCount) {
		BettingHand hand = hands.getFirst();
		if (hand.cards().isEmpty() || decisionCount < INSURANCE_COUNT) {
			return;
		}
		int cost = hand.bet() / 2;
		if (chips >= cost) {
			chips -= cost;
			insuranceBet = cost;
		}
	}

	/// @brief 勝敗とインシュランスを精算する
	/// @param[in] game ゲーム状態
	/// @param[in] dealerNatural ディーラーがナチュラルか
	void settle(BettingBlackJack game, boolean dealerNatural) {
		if (dealerNatural) {
			chips += insuranceBet * 3;
		}
		for (BettingHand hand : hands) {
			chips += game.settle(hand);
		}
	}

	/// @brief アーリーサレンダーを判断する
	/// @param[in] game ゲーム状態
	void surrenderEarly(BettingBlackJack game) {
		for (BettingHand hand : hands) {
			if (hand.cards().isEmpty()) {
				continue;
			}
			if (game.advise(hand) == BettingStrategy.SURRENDER) {
				surrender(hand);
			}
		}
	}

	/// @brief 未完了手札を順に基本戦略で操作する
	/// @param[in] game ゲーム状態
	void play(BettingBlackJack game) {
		for (int index = 0; index < hands.size(); index++) {
			while (!hands.get(index).finished() && !hands.get(index).cards().isEmpty()) {
				act(game, index);
			}
		}
	}

	/// @brief 基本戦略の操作を一つ実行する
	/// @param[in] game ゲーム状態
	/// @param[in] index 操作する手札位置
	private void act(BettingBlackJack game, int index) {
		BettingHand hand = hands.get(index);
		int action = game.advise(hand);
		boolean canDouble = hand.cards().size() == 2 && chips >= hand.bet()
				&& (!hand.fromSplit() || game.rules().doubleAfterSplit());
		if ((action == BettingStrategy.DOUBLE || action == BettingStrategy.DOUBLE_STAND) && canDouble) {
			doubleDown(game, hand);
		} else if (action == BettingStrategy.SPLIT && hands.size() < BettingBlackJack.MAX_HANDS
				&& chips >= hand.bet()) {
			split(game, hand, index);
		} else if (action == BettingStrategy.SURRENDER) {
			surrender(hand);
		} else if (action == BettingStrategy.STAND || action == BettingStrategy.DOUBLE_STAND) {
			hand.stand();
		} else {
			hit(game, hand);
		}
	}

	/// @brief 一枚引き、枯渇時はスタンドする
	/// @param[in] game ゲーム状態
	/// @param[in] hand 操作する手札
	/// @return カードを引けたか
	private boolean hit(BettingBlackJack game, BettingHand hand) {
		Card card = game.tryDraw();
		if (card == null) {
			hand.stand();
			return false;
		}
		hand.addCard(card);
		game.count(card);
		return true;
	}

	/// @brief ダブルダウンし一枚引く
	/// @param[in] game ゲーム状態
	/// @param[in] hand 操作する手札
	private void doubleDown(BettingBlackJack game, BettingHand hand) {
		if (!hit(game, hand)) {
			return;
		}
		chips -= hand.bet();
		hand.setBet(hand.bet() * 2);
		hand.markDoubled();
		// 戦略は一枚引いてもバーストしない手札だけをダブルする。
		hand.stand();
	}

	/// @brief スプリットして両方に一枚ずつ配る。二枚引けなければ、分けずにスタンドする
	/// @param[in] game ゲーム状態
	/// @param[in] hand 分ける手札
	/// @param[in] index 手札位置
	private void split(BettingBlackJack game, BettingHand hand, int index) {
		Card first = hand.cards().getFirst();
		Card second = hand.cards().getLast();
		Card drawFirst = game.tryDraw();
		Card drawSecond = game.tryDraw();
		if (drawFirst == null || drawSecond == null) {
			hand.stand();
			return;
		}
		chips -= hand.bet();
		BettingHand left = new BettingHand(List.of(first, drawFirst), hand.bet(), true);
		BettingHand right = new BettingHand(List.of(second, drawSecond), hand.bet(), true);
		hands.set(index, left);
		hands.add(index + 1, right);
		game.count(drawFirst);
		game.count(drawSecond);
		if (first.getValue() == 1) {
			left.stand();
			right.stand();
		}
	}

	/// @brief サレンダーでベットの半分を戻す
	/// @param[in] hand 降りる手札
	private void surrender(BettingHand hand) {
		chips += hand.bet() / 2;
		hand.surrender();
	}
}
