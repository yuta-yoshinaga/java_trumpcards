package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

/// @class BettingRuleException
/// @brief ルール上受け付けない操作を表す例外
public class BettingRuleException extends RuntimeException {
	private static final long serialVersionUID = 1L; //!< 例外の直列化番号

	/// @brief 拒否理由を持つ例外を作る
	/// @fn BettingRuleException(String message)
	/// @param[in] message Go互換の拒否理由
	public BettingRuleException(String message) {
		super(message);
	}
}
