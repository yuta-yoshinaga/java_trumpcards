package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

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
	private static final String GAME_KEY = "bettingGame"; //!< セッション内のゲーム属性名
	private static final Set<String> ALLOWED_FUNCS = Set.of("state", "reset", "bet", "hit", "stand",
			"doubledown", "split", "surrender", "insurance", "declineinsurance"); //!< 許可する操作

	///	@brief	POST 操作をセッション単位で処理する
	///	@fn	protected void doPost(HttpServletRequest request, HttpServletResponse response)
	///	@param[in]	request	サーブレットリクエスト
	///	@param[in]	response	サーブレットレスポンス
	@Override
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		String func = request.getParameter("func");
		if (func == null || !ALLOWED_FUNCS.contains(func)) {
			response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}
		Integer amount = null;
		if ("bet".equals(func)) {
			try {
				amount = Integer.parseInt(request.getParameter("amount"));
			} catch (NumberFormatException exception) {
				response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
				return;
			}
		}
		HttpSession session = request.getSession();
		synchronized (session) {
			BettingGame game = (BettingGame) session.getAttribute(GAME_KEY);
			boolean gameLost = game == null && (!"state".equals(func) || request.getRequestedSessionId() != null);
			String reply;
			if (game == null) {
				game = new BettingGame();
				session.setAttribute(GAME_KEY, game);
				reply = game.state();
			} else if ("state".equals(func) || ("reset".equals(func) && game.inRound())) {
				// 状態確認とラウンド中のリセットは状態を変えない
				reply = game.state();
			} else {
				reply = game.exec(func, "bet".equals(func) ? Map.of("amount", amount) : Map.of());
			}
			response.setContentType("application/json");
			response.setCharacterEncoding("UTF-8");
			response.getWriter().write("{\"gameLost\":" + gameLost + ",\"game\":" + reply + "}");
		}
	}
}
