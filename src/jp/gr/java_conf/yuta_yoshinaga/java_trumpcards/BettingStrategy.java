package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.List;

/// @class BettingStrategy
/// @brief ブラックジャック基本戦略
public final class BettingStrategy {
	private static final int NO_SURRENDER_STAND_SCORE = 17; //!< 降りられない手札に、ヒットではなくスタンドを勧める点数
	static final int NONE = 0; //!< 助言なし
	static final int HIT = 1; //!< ヒット
	static final int STAND = 2; //!< スタンド
	static final int DOUBLE = 3; //!< ダブルダウン
	static final int SPLIT = 4; //!< スプリット
	static final int SURRENDER = 5; //!< サレンダー
	static final int DECLINE_INSURANCE = 6; //!< インシュランス辞退
	static final int DOUBLE_STAND = 7; //!< ダブル可能ならダブル、不可ならスタンド
	private static final String[] PAIRS = {
		"4444444444",
		"4444441111",
		"4444441111",
		"1114411111",
		"3333333311",
		"4444411111",
		"4444441111",
		"4444444444",
		"4444424422",
		"2222222222"
	}; //!< ペア戦略表
	private static final String[] SOFT = {
		"1113311111",
		"1113311111",
		"1133311111",
		"1133311111",
		"1333311111",
		"7777722111",
		"2222222222",
		"2222222222"
	}; //!< ソフト戦略表
	private static final String[] HARD = {
		"1111111111",
		"1111111111",
		"1111111111",
		"1111111111",
		"1333311111",
		"3333333311",
		"3333333331",
		"1122211111",
		"2222211111",
		"2222211111",
		"2222211151",
		"2222211555",
		"2222222222"
	}; //!< ハード戦略表

	/// @brief ディーラー札に対する推奨操作を返す
	/// @param[in] hand プレイヤー手札
	/// @param[in] dealerUp ディーラー表札
	/// @param[in] hitsSoft17 ディーラーがソフト17でヒットするか
	/// @return 推奨操作番号
	static int advise(BettingHand hand, Card dealerUp, boolean hitsSoft17) {
		List<Card> cards = hand.cards();
		int dealer = dealerColumn(dealerUp);
		if (hand.canSplit()) {
			int pair = Math.min(cards.getFirst().getValue(), 10);
			return PAIRS[pair - 1].charAt(dealer) - '0';
		}
		int score = hand.score();
		if (BettingHand.isSoft(cards)) {
			if (hitsSoft17 && score == 19 && dealerUp.getValue() == 6) {
				return DOUBLE_STAND;
			}
			return SOFT[Math.min(score, 20) - 13].charAt(dealer) - '0';
		}
		if (hitsSoft17 && dealerUp.getValue() == 1) {
			if (score == 11) {
				return DOUBLE;
			}
			if (score == 15 || score == 17) {
				return SURRENDER;
			}
		}
		return HARD[Math.min(score, 17) - 5].charAt(dealer) - '0';
	}

	/// @brief 実行できないサレンダー助言をヒットかスタンドに置き換える
	/// @param[in] hand 判定する手札
	/// @return 17以上ならスタンド、それ以外ならヒット
	static int unavailableSurrenderAdvice(BettingHand hand) {
		return hand.score() >= NO_SURRENDER_STAND_SCORE ? STAND : HIT;
	}

	/// @brief ディーラー札を戦略表の列番号に変換する
	/// @param[in] card ディーラー表札
	/// @return 2からエースに対応する列番号
	private static int dealerColumn(Card card) {
		int value = Math.min(card.getValue(), 10);
		return value == 1 ? 9 : value - 2;
	}

	/// @brief インスタンス化を防ぐ
	private BettingStrategy() {
	}
}
