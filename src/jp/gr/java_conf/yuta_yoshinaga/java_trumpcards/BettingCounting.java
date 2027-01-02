package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

/// @class BettingCounting
/// @brief カウンティング方式ごとのカード値
final class BettingCounting {
	static final int HI_LO = 0; //!< Hi-Lo方式
	static final int KO = 1; //!< KO方式
	static final int ZEN = 2; //!< Zen Count方式
	static final int OMEGA_II = 3; //!< Omega II方式
	private static final int[][] VALUES = {
		{ -1, 1, 1, 1, 1, 1, 0, 0, 0, -1, -1, -1, -1 },
		{ -1, 1, 1, 1, 1, 1, 1, 0, 0, -1, -1, -1, -1 },
		{ -1, 1, 1, 2, 2, 2, 1, 0, -1, -2, -2, -2, -2 },
		{ 0, 1, 1, 2, 2, 2, 1, 0, -1, -2, -2, -2, -2 }
	}; //!< エースからキングまでの方式別値

	/// @brief カードのカウンティング値を返す
	/// @param[in] card 対象カード
	/// @param[in] system カウンティング方式
	/// @return カードのカウント値
	static int value(Card card, int system) {
		return VALUES[system][card.getValue() - 1];
	}

	/// @brief カウンティング方式がバランス型か判定する
	/// @param[in] system カウンティング方式
	/// @return バランス型ならtrue
	static boolean isBalanced(int system) {
		return system != KO;
	}

	/// @brief インスタンス化を防ぐ
	private BettingCounting() {
	}
}
