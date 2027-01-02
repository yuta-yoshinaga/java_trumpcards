package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.ArrayList;
import java.util.List;

/// @class BettingHand
/// @brief 賭けブラックジャックの手札と完了状態
public class BettingHand {
	private static final int BLACKJACK_SCORE = 21; //!< ブラックジャックの点数
	private final List<Card> cards; //!< 手札
	private int bet; //!< 賭け金
	private final boolean fromSplit; //!< スプリットから作られた手札か
	private boolean stood; //!< スタンド済みか
	private boolean doubled; //!< ダブルダウン済みか
	private boolean surrendered; //!< サレンダー済みか
	private int result; //!< 勝敗
	private int netChange; //!< チップの純増減

	/// @brief 指定したカードと賭け金で手札を作る
	/// @fn BettingHand(List<Card> cards, int bet, boolean fromSplit)
	/// @param[in] cards 最初のカード
	/// @param[in] bet 賭け金
	/// @param[in] fromSplit スプリット由来か
	BettingHand(List<Card> cards, int bet, boolean fromSplit) {
		this.cards = new ArrayList<>(cards);
		this.bet = bet;
		this.fromSplit = fromSplit;
	}

	/// @brief カード一覧の変更できないコピーを返す
	/// @fn List<Card> cards()
	/// @return カード一覧
	List<Card> cards() {
		return List.copyOf(cards);
	}

	/// @brief 手札にカードを加える
	/// @fn void addCard(Card card)
	/// @param[in] card 加えるカード
	void addCard(Card card) {
		cards.add(card);
	}

	/// @brief 賭け金を返す
	/// @fn int bet()
	/// @return 賭け金
	int bet() {
		return bet;
	}

	/// @brief 賭け金を設定する
	/// @fn void setBet(int bet)
	/// @param[in] bet 新しい賭け金
	void setBet(int bet) {
		this.bet = bet;
	}

	/// @brief スタンド済みか返す
	/// @fn boolean stood()
	/// @return スタンド済みか
	boolean stood() {
		return stood;
	}

	/// @brief 手札をスタンド状態にする
	/// @fn void stand()
	void stand() {
		stood = true;
	}

	/// @brief ダブルダウン済みか返す
	/// @fn boolean doubled()
	/// @return ダブルダウン済みか
	boolean doubled() {
		return doubled;
	}

	/// @brief ダブルダウン済みとして記録する
	/// @fn void markDoubled()
	void markDoubled() {
		doubled = true;
	}

	/// @brief サレンダー済みか返す
	/// @fn boolean surrendered()
	/// @return サレンダー済みか
	boolean surrendered() {
		return surrendered;
	}

	/// @brief 手札をサレンダー状態にする
	/// @fn void surrender()
	void surrender() {
		surrendered = true;
	}

	/// @brief 勝敗を返す
	/// @fn int result()
	/// @return 勝ち1、引分0、負け-1
	int result() {
		return result;
	}

	/// @brief 勝敗を記録する
	/// @fn void setResult(int result)
	/// @param[in] result 勝敗
	void setResult(int result) {
		this.result = result;
	}

	/// @brief チップの純増減を返す
	/// @fn int netChange()
	/// @return 純増減
	int netChange() {
		return netChange;
	}

	/// @brief チップの純増減を記録する
	/// @fn void setNetChange(int netChange)
	/// @param[in] netChange 純増減
	void setNetChange(int netChange) {
		this.netChange = netChange;
	}

	/// @brief スプリット由来か返す
	/// @return スプリット由来か
	boolean fromSplit() {
		return fromSplit;
	}

	/// @brief 手札の点数を返す
	/// @fn int score()
	/// @return 点数
	int score() {
		return score(cards);
	}

	/// @brief バーストしたか返す
	/// @fn boolean busted()
	/// @return バーストしたか
	boolean busted() {
		return score() > BLACKJACK_SCORE;
	}

	/// @brief 最初の二枚で成立したナチュラルか返す
	/// @fn boolean natural()
	/// @return スプリット由来でない二枚の21か
	boolean natural() {
		return !fromSplit && isBlackJack(cards);
	}

	/// @brief 手札が完了したか返す
	/// @fn boolean finished()
	/// @return スタンド、バースト、サレンダーのいずれかか
	boolean finished() {
		return stood || busted() || surrendered;
	}

	/// @brief 同じ値の二枚を分けられるか返す
	/// @fn boolean canSplit()
	/// @return スプリット可能か
	boolean canSplit() {
		return cards.size() == 2 && value(cards.get(0)) == value(cards.get(1));
	}

	/// @brief 最初の二枚のまま、まだ降りられるか返す
	/// @fn boolean canSurrender()
	/// @return 二枚で未完了か
	boolean canSurrender() {
		return cards.size() == 2 && !finished();
	}

	/// @brief エースを11と数えている手札か判定する
	/// @param[in] cards 判定するカード
	/// @return エースの一枚を11と数えてもバーストしないか
	static boolean isSoft(List<Card> cards) {
		return cards.stream().anyMatch(card -> card.getValue() == 1) && hardScore(cards) + 10 <= BLACKJACK_SCORE;
	}

	/// @brief カード一覧の点数を計算する
	/// @param[in] cards 採点するカード
	/// @return 点数。エースはバーストしない限り一枚だけ11と数える
	static int score(List<Card> cards) {
		return hardScore(cards) + (isSoft(cards) ? 10 : 0);
	}

	/// @brief エースをすべて1と数えた点数を計算する
	/// @param[in] cards 採点するカード
	/// @return 点数
	private static int hardScore(List<Card> cards) {
		return cards.stream().mapToInt(BettingHand::value).sum();
	}

	/// @brief 二枚で21のナチュラルか判定する
	/// @fn static boolean isBlackJack(List<Card> cards)
	/// @param[in] cards 判定するカード
	/// @return 二枚で21か
	static boolean isBlackJack(List<Card> cards) {
		return cards.size() == 2 && score(cards) == BLACKJACK_SCORE;
	}

	/// @brief カードの点数を返す
	/// @fn private static int value(Card card)
	/// @param[in] card 点数を調べるカード
	/// @return エースは1、絵札は10、ほかは数字のまま
	private static int value(Card card) {
		return Math.min(card.getValue(), 10);
	}
}
