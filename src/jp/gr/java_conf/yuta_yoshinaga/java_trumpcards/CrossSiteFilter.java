package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

///	@class	CrossSiteFilter
///	@brief	別サイトからのリクエストを拒否するフィルター
@WebFilter("/FrontController")
public class CrossSiteFilter implements Filter {
	///	@brief	同一サイトのリクエストだけを通す
	///	@fn	public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
	///	@param[in]	request	サーブレットリクエスト
	///	@param[in]	response	サーブレットレスポンス
	///	@param[in]	chain	次のフィルター処理
	@Override
	public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
		HttpServletRequest httpRequest = (HttpServletRequest) request;
		HttpServletResponse httpResponse = (HttpServletResponse) response;
		String fetchSite = httpRequest.getHeader("Sec-Fetch-Site");
		if (fetchSite != null && !fetchSite.isEmpty()) {
			if ("same-origin".equals(fetchSite) || "none".equals(fetchSite)) chain.doFilter(request, response);
			else httpResponse.setStatus(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		String origin = httpRequest.getHeader("Origin");
		String host = httpRequest.getHeader("Host");
		if (origin == null || sameHost(origin, host)) chain.doFilter(request, response);
		else httpResponse.setStatus(HttpServletResponse.SC_FORBIDDEN);
	}

	///	@brief	Origin のホストと Host ヘッダーを比較する
	///	@fn	private boolean sameHost(String origin, String host)
	///	@param[in]	origin	Origin ヘッダー
	///	@param[in]	host	Host ヘッダー
	///	@return	ホストが一致する場合は true
	private boolean sameHost(String origin, String host) {
		if (host == null || origin.equalsIgnoreCase("null")) return false;
		try {
			URI uri = new URI(origin);
			String authority = uri.getRawAuthority();
			return uri.isAbsolute() && uri.getHost() != null && authority != null && authority.equalsIgnoreCase(host);
		} catch (URISyntaxException exception) {
			return false;
		}
	}
}
