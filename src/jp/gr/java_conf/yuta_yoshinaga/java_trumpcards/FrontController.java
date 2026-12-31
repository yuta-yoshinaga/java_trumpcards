package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

///	@class	FrontController
///	@brief	ブラウザーからのブラックジャック操作を処理するサーブレット
@WebServlet("/FrontController")
public class FrontController extends HttpServlet {
	private static final long serialVersionUID = 1L; //!< サーブレットの直列化識別子
	private static final String GAME_KEY = "blackJack"; //!< セッション内のゲーム属性名
	private final GameView gameView = new GameView(); //!< 公開用ゲーム応答の作成器

	///	@brief	POST 操作をセッション単位で処理する
	///	@fn	protected void doPost(HttpServletRequest request, HttpServletResponse response)
	///	@param[in]	request	サーブレットリクエスト
	///	@param[in]	response	サーブレットレスポンス
	@Override
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		String func = request.getParameter("func");
		if (!"state".equals(func) && !"reset".equals(func) && !"hit".equals(func) && !"stand".equals(func)) {
			response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}
		HttpSession session = request.getSession();
		synchronized (session) {
			BlackJack game = (BlackJack) session.getAttribute(GAME_KEY);
			boolean newGame = game == null;
			if (newGame) {
				game = new BlackJack();
				session.setAttribute(GAME_KEY, game);
			} else if ("reset".equals(func)) {
				game.gameInit();
			} else if ("hit".equals(func) && !game.getGameEndFlag()) {
				game.playerHit();
			} else if ("stand".equals(func) && !game.getGameEndFlag()) {
				game.playerStand();
			}
			response.setContentType("application/json");
			response.setCharacterEncoding("UTF-8");
			response.getWriter().write(gameView.encode(game, newGame));
		}
	}
}
