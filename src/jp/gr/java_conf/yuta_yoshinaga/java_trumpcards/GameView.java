package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.arnx.jsonic.JSON;

///	@class	GameView
///	@brief	ブラックジャックの公開用応答を作成するクラス
public class GameView {
	///	@brief	ゲーム状態を公開用 JSON に変換する
	///	@fn	public String encode(BlackJack game, boolean newGame)
	///	@param[in]	game	ゲーム状態
	///	@param[in]	newGame	新規ゲームを作成した応答か
	///	@return	公開用 JSON 文字列
	public String encode(BlackJack game, boolean newGame) {
		boolean gameEnd = game.getGameEndFlag();
		Map<String, Object> reply = new LinkedHashMap<>();
		reply.put("newGame", newGame);
		reply.put("gameEnd", gameEnd);
		reply.put("result", gameEnd ? game.gameJudgment() : null);
		reply.put("dealer", playerView(game.getDealer(), game, gameEnd, true));
		reply.put("player", playerView(game.getPlayer(), game, true, false));
		return JSON.encode(reply);
	}

	///	@brief	プレイヤーの手札とスコアを公開用マップにする
	///	@fn	private Map<String, Object> playerView(Player player, BlackJack game, boolean revealAll, boolean dealer)
	///	@param[in]	player	表示するプレイヤー
	///	@param[in]	game	スコア計算に使うゲーム
	///	@param[in]	revealAll	すべてのカードを表示するか
	///	@param[in]	dealer	ディーラーの手札か
	///	@return	プレイヤー表示用マップ
	private Map<String, Object> playerView(Player player, BlackJack game, boolean revealAll, boolean dealer) {
		List<Map<String, Object>> cards = new ArrayList<>();
		int cardCount = revealAll ? player.getCardsCnt() : Math.min(1, player.getCardsCnt());
		for (int i = 0; i < cardCount; i++) {
			Card card = player.getCards().get(i);
			Map<String, Object> cardView = new LinkedHashMap<>();
			cardView.put("type", card.getType());
			cardView.put("value", card.getValue());
			cards.add(cardView);
		}
		Map<String, Object> view = new LinkedHashMap<>();
		view.put("cards", cards);
		view.put("score", dealer && !revealAll ? null : game.getScore(player.getCards(), player.getCardsCnt()));
		return view;
	}
}
