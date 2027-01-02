package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

/// @class BettingRules
/// @brief ブラックジャックの不変なテーブル設定
public final class BettingRules {
	static final int SURRENDER_LATE = 0; //!< レイトサレンダー
	static final int SURRENDER_EARLY = 1; //!< アーリーサレンダー
	static final int SURRENDER_NONE = 2; //!< サレンダーなし
	static final int DECK_PENETRATION_DEFAULT_INPUT = 0; //!< 標準値を指定する入力値
	static final int DECK_PENETRATION_DEFAULT = 75; //!< 標準の山札使用率
	static final int DECK_PENETRATION_HALF = 50; //!< 山札使用率50パーセント
	static final int MAX_CPU_PLAYERS = 3; //!< CPU席数上限
	public static final BettingRules DEFAULT = new BettingRules(false, true, DECK_PENETRATION_DEFAULT,
		SURRENDER_LATE, false, BettingCounting.HI_LO, 0); //!< 標準設定
	private final boolean dealerHitsSoft17; //!< ソフト17でディーラーがヒットするか
	private final boolean doubleAfterSplit; //!< スプリット後にダブルできるか
	private final int deckPenetration; //!< 山札を使う割合
	private final int surrenderRule; //!< サレンダー方式
	private final boolean countingEnabled; //!< カウンティング有効フラグ
	private final int countingSystem; //!< カウンティング方式
	private final int cpuPlayerCount; //!< コンピュータ席数

	/// @brief 設定値からテーブルルールを作る
	/// @param[in] dealerHitsSoft17 ソフト17でヒットするか
	/// @param[in] doubleAfterSplit スプリット後にダブルできるか
	/// @param[in] deckPenetration 山札を使う割合。0は75
	/// @param[in] surrenderRule サレンダー方式
	/// @param[in] countingEnabled カウンティングを使うか
	/// @param[in] countingSystem カウンティング方式
	/// @param[in] cpuPlayerCount コンピュータ席数
	private BettingRules(boolean dealerHitsSoft17, boolean doubleAfterSplit, int deckPenetration, int surrenderRule,
			boolean countingEnabled, int countingSystem, int cpuPlayerCount) {
		if (cpuPlayerCount < 0 || cpuPlayerCount > MAX_CPU_PLAYERS) {
			throw new BettingRuleException("CPU player count must be 0-3, got " + cpuPlayerCount);
		}
		if (countingSystem < BettingCounting.HI_LO || countingSystem > BettingCounting.OMEGA_II) {
			throw new BettingRuleException("counting system must be 0-3, got " + countingSystem);
		}
		if (surrenderRule < SURRENDER_LATE || surrenderRule > SURRENDER_NONE) {
			throw new BettingRuleException("surrender rule must be 0-2, got " + surrenderRule);
		}
		int penetration = deckPenetration == DECK_PENETRATION_DEFAULT_INPUT ? DECK_PENETRATION_DEFAULT : deckPenetration;
		if (penetration != DECK_PENETRATION_HALF && penetration != DECK_PENETRATION_DEFAULT) {
			throw new BettingRuleException("deck penetration must be 50 or 75, got " + deckPenetration);
		}
		this.dealerHitsSoft17 = dealerHitsSoft17;
		this.doubleAfterSplit = doubleAfterSplit;
		this.deckPenetration = penetration;
		this.surrenderRule = surrenderRule;
		this.countingEnabled = countingEnabled;
		this.countingSystem = countingSystem;
		this.cpuPlayerCount = cpuPlayerCount;
	}

	/// @brief ソフト17ルールを返す
	/// @return ソフト17でヒットするか
	public boolean dealerHitsSoft17() {
		return dealerHitsSoft17;
	}

	/// @brief スプリット後ダブル設定を返す
	/// @return スプリット後にダブルできるか
	public boolean doubleAfterSplit() {
		return doubleAfterSplit;
	}

	/// @brief 山札使用割合を返す
	/// @return 山札を使う割合
	public int deckPenetration() {
		return deckPenetration;
	}

	/// @brief サレンダー方式を返す
	/// @return サレンダー方式の番号
	public int surrenderRule() {
		return surrenderRule;
	}

	/// @brief カウンティングが有効か返す
	/// @return 有効ならtrue
	public boolean countingEnabled() {
		return countingEnabled;
	}

	/// @brief カウンティング方式を返す
	/// @return 方式番号
	public int countingSystem() {
		return countingSystem;
	}

	/// @brief コンピュータ席数を返す
	/// @return 席数
	public int cpuPlayerCount() {
		return cpuPlayerCount;
	}

	/// @brief ソフト17ルールを変更したコピーを返す
	/// @param[in] value 新しい値
	/// @return 変更後の設定
	public BettingRules withDealerHitsSoft17(boolean value) {
		return new BettingRules(value, doubleAfterSplit, deckPenetration, surrenderRule, countingEnabled, countingSystem,
			cpuPlayerCount);
	}

	/// @brief スプリット後ダブル設定を変更したコピーを返す
	/// @param[in] value 新しい値
	/// @return 変更後の設定
	public BettingRules withDoubleAfterSplit(boolean value) {
		return new BettingRules(dealerHitsSoft17, value, deckPenetration, surrenderRule, countingEnabled, countingSystem,
			cpuPlayerCount);
	}

	/// @brief 山札使用割合を変更したコピーを返す
	/// @param[in] value 新しい割合
	/// @return 変更後の設定
	public BettingRules withDeckPenetration(int value) {
		return new BettingRules(dealerHitsSoft17, doubleAfterSplit, value, surrenderRule, countingEnabled, countingSystem,
			cpuPlayerCount);
	}

	/// @brief サレンダー方式を変更したコピーを返す
	/// @param[in] value 新しい方式
	/// @return 変更後の設定
	public BettingRules withSurrenderRule(int value) {
		return new BettingRules(dealerHitsSoft17, doubleAfterSplit, deckPenetration, value, countingEnabled, countingSystem,
			cpuPlayerCount);
	}

	/// @brief カウンティング設定を変更したコピーを返す
	/// @param[in] value 有効フラグ
	/// @return 変更後の設定
	public BettingRules withCountingEnabled(boolean value) {
		return new BettingRules(dealerHitsSoft17, doubleAfterSplit, deckPenetration, surrenderRule, value, countingSystem,
			cpuPlayerCount);
	}

	/// @brief カウンティング方式を変更したコピーを返す
	/// @param[in] value 方式番号
	/// @return 変更後の設定
	public BettingRules withCountingSystem(int value) {
		return new BettingRules(dealerHitsSoft17, doubleAfterSplit, deckPenetration, surrenderRule, countingEnabled,
			value, cpuPlayerCount);
	}

	/// @brief コンピュータ席数を変更したコピーを返す
	/// @param[in] value 席数
	/// @return 変更後の設定
	public BettingRules withCpuPlayerCount(int value) {
		return new BettingRules(dealerHitsSoft17, doubleAfterSplit, deckPenetration, surrenderRule, countingEnabled,
			countingSystem, value);
	}
}
