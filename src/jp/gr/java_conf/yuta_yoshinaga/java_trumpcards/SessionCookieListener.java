package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.annotation.WebListener;

///	@class	SessionCookieListener
///	@brief	セッション Cookie の属性を設定するリスナー
@WebListener
public class SessionCookieListener implements ServletContextListener {
	///	@brief	セッション Cookie の保護属性を設定する
	///	@fn	public void contextInitialized(ServletContextEvent event)
	///	@param[in]	event	サーブレットコンテキストイベント
	@Override
	public void contextInitialized(ServletContextEvent event) {
		SessionCookieConfig config = event.getServletContext().getSessionCookieConfig();
		config.setHttpOnly(true);
		config.setAttribute("SameSite", "Lax");
	}
}
