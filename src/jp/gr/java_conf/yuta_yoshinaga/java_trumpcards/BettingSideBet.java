package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.Arrays;

/// @class BettingSideBet
/// @brief サイドベットの判定結果
enum BettingSideBet {
	NONE(0, "", 0), //!< 成立なし
	MIXED_PAIR(1, "Mixed Pair", 6), //!< 異色ペア
	COLORED_PAIR(2, "Colored Pair", 12), //!< 同色ペア
	PERFECT_PAIR(3, "Perfect Pair", 25), //!< 同柄ペア
	FLUSH(1, "Flush", 5), //!< フラッシュ
	STRAIGHT(2, "Straight", 10), //!< ストレート
	THREE_OF_A_KIND(3, "Three of a Kind", 30), //!< スリーカード
	STRAIGHT_FLUSH(4, "Straight Flush", 40), //!< ストレートフラッシュ
	SUITED_TRIPS(5, "Suited Trips", 100); //!< スーテッドトリップス

	private final int type; //!< 結果番号
	private final String label; //!< 結果名
	private final int odds; //!< 配当倍率

	/// @brief 結果の種類、名前、倍率を設定する
	/// @param[in] type 結果番号
	/// @param[in] label 結果名
	/// @param[in] odds 配当倍率
	BettingSideBet(int type, String label, int odds) {
		this.type = type;
		this.label = label;
		this.odds = odds;
	}

	/// @brief 結果番号を返す
	/// @return 結果番号
	int type() {
		return type;
	}

	/// @brief 結果名を返す
	/// @return 結果名
	String label() {
		return label;
	}

	/// @brief 配当倍率を返す
	/// @return 賭け金に対する配当倍率
	int odds() {
		return odds;
	}

	/// @brief 最初の二枚でPerfect Pairsを判定する
	/// @param[in] first 一枚目
	/// @param[in] second 二枚目
	/// @return 判定された役
	static BettingSideBet perfectPairs(Card first, Card second) {
		if (first.getValue() != second.getValue()) {
			return NONE;
		}
		if (first.getType() == second.getType()) {
			return PERFECT_PAIR;
		}
		boolean firstRed = first.getType() == Card.DEF_CARD_TYPE_HEART
				|| first.getType() == Card.DEF_CARD_TYPE_DIAMOND;
		boolean secondRed = second.getType() == Card.DEF_CARD_TYPE_HEART
				|| second.getType() == Card.DEF_CARD_TYPE_DIAMOND;
		return firstRed == secondRed ? COLORED_PAIR : MIXED_PAIR;
	}

	/// @brief 二枚とディーラー札でポーカー役を判定する
	/// @param[in] first プレイヤーの一枚目
	/// @param[in] second プレイヤーの二枚目
	/// @param[in] dealerUp ディーラーの表札
	/// @return 判定された役
	static BettingSideBet twentyOnePlus3(Card first, Card second, Card dealerUp) {
		boolean flush = first.getType() == second.getType() && second.getType() == dealerUp.getType();
		boolean trips = first.getValue() == second.getValue() && second.getValue() == dealerUp.getValue();
		int[] values = new int[] { first.getValue(), second.getValue(), dealerUp.getValue() };
		Arrays.sort(values);
		boolean straight = values[1] + 1 == values[2]
				&& (values[0] + 1 == values[1] || values[0] == 1 && values[2] == 13);
		if (trips && flush) {
			return SUITED_TRIPS;
		}
		if (straight && flush) {
			return STRAIGHT_FLUSH;
		}
		if (trips) {
			return THREE_OF_A_KIND;
		}
		if (straight) {
			return STRAIGHT;
		}
		if (flush) {
			return FLUSH;
		}
		return NONE;
	}
}
