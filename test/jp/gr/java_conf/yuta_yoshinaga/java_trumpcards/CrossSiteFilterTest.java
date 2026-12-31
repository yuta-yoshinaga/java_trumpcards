package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

///	@class	CrossSiteFilterTest
///	@brief	クロスサイトフィルターの動作を検証する試験
class CrossSiteFilterTest {
	///	@class	Result
	///	@brief	フィルター実行結果を保持するレコード
	private record Result(int status, int chainCalls) {
	}

	///	@brief	ヘッダーを指定してフィルターを実行する
	///	@fn	private Result run(String fetchSite, String origin, String host)
	///	@param[in]	fetchSite	Sec-Fetch-Site ヘッダー
	///	@param[in]	origin	Origin ヘッダー
	///	@param[in]	host	Host ヘッダー
	///	@return	HTTP 状態とチェーン呼び出し回数
	private Result run(String fetchSite, String origin, String host) throws Exception {
		Map<String, String> headers = new HashMap<>();
		if (fetchSite != null) headers.put("Sec-Fetch-Site", fetchSite);
		if (origin != null) headers.put("Origin", origin);
		if (host != null) headers.put("Host", host);
		HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { HttpServletRequest.class }, (proxy, method, args) -> method.getName().equals("getHeader") ? headers.get(args[0]) : null);
		int[] status = { 200 };
		HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { HttpServletResponse.class }, (proxy, method, args) -> {
					if (method.getName().equals("setStatus")) status[0] = (Integer) args[0];
					return null;
				});
		int[] calls = { 0 };
		FilterChain chain = (req, res) -> calls[0]++;
		new CrossSiteFilter().doFilter(request, response, chain);
		return new Result(status[0], calls[0]);
	}

	///	@brief	実行結果が期待値と一致することを検証する
	///	@fn	private void assertResult(int expectedStatus, int expectedCalls, Result result)
	///	@param[in]	expectedStatus	期待する HTTP 状態
	///	@param[in]	expectedCalls	期待するチェーン呼び出し回数
	///	@param[in]	result	実際の実行結果
	private void assertResult(int expectedStatus, int expectedCalls, Result result) {
		assertEquals(expectedStatus, result.status());
		assertEquals(expectedCalls, result.chainCalls());
	}

	///	@brief	Sec-Fetch-Site ヘッダーの許可と拒否を検証する
	///	@fn	void checksFetchSiteValues()
	@Test
	void checksFetchSiteValues() throws Exception {
		assertResult(200, 1, run("same-origin", "https://other.example", "example.com"));
		assertResult(200, 1, run("none", null, "example.com"));
		assertResult(403, 0, run("same-site", null, "example.com"));
		assertResult(403, 0, run("cross-site", null, "example.com"));
	}

	///	@brief	Origin と Host の一致および不一致を検証する
	///	@fn	void checksOriginWhenFetchSiteIsMissing()
	@Test
	void checksOriginWhenFetchSiteIsMissing() throws Exception {
		assertResult(200, 1, run(null, null, "example.com"));
		assertResult(200, 1, run(null, "http://example.com", "example.com"));
		assertResult(403, 0, run(null, "http://example.com:8080", "example.com"));
		assertResult(403, 0, run(null, "http://other.example", "example.com"));
		assertResult(403, 0, run(null, "null", "example.com"));
		assertResult(403, 0, run(null, "not a uri", "example.com"));
		assertResult(403, 0, run(null, "file:///path", "example.com"));
		assertResult(200, 1, run(null, "HTTP://EXAMPLE.COM", "example.com"));
		assertResult(200, 1, run(null, "https://example.com:8443", "EXAMPLE.COM:8443"));
	}
}
