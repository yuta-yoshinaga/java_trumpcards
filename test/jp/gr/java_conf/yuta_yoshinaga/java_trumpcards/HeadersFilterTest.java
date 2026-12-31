package jp.gr.java_conf.yuta_yoshinaga.java_trumpcards;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;

///	@class	HeadersFilterTest
///	@brief	キャッシュ制御およびセキュリティヘッダーの試験
class HeadersFilterTest {
	///	@brief	レスポンスとフィルターチェーンを作成する
	///	@fn	private HttpServletResponse response(Map<String, String> headers)
	///	@param[in]	headers	設定されたヘッダーを格納するマップ
	///	@return	ヘッダー記録用レスポンス
	private HttpServletResponse response(Map<String, String> headers) {
		return (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { HttpServletResponse.class },
				(proxy, method, args) -> {
					if (method.getName().equals("setHeader")) headers.put((String) args[0], (String) args[1]);
					return null;
				});
	}

	///	@brief	NoCacheFilter がヘッダー設定後にチェーンを呼ぶことを検証する
	///	@fn	void noCacheFilterSetsHeaderAndCallsChain()
	@Test
	void noCacheFilterSetsHeaderAndCallsChain() throws Exception {
		Map<String, String> headers = new HashMap<>();
		int[] calls = { 0 };
		FilterChain chain = (request, res) -> calls[0]++;
		new NoCacheFilter().doFilter(null, response(headers), chain);
		assertEquals("no-cache", headers.get("Cache-Control"));
		assertEquals(1, calls[0]);
	}

	///	@brief	SecureHeadersFilter が二つのヘッダー設定後にチェーンを呼ぶことを検証する
	///	@fn	void secureHeadersFilterSetsHeadersAndCallsChain()
	@Test
	void secureHeadersFilterSetsHeadersAndCallsChain() throws Exception {
		Map<String, String> headers = new HashMap<>();
		int[] calls = { 0 };
		FilterChain chain = (request, res) -> calls[0]++;
		new SecureHeadersFilter().doFilter(null, response(headers), chain);
		assertEquals("nosniff", headers.get("X-Content-Type-Options"));
		assertEquals("same-origin", headers.get("Referrer-Policy"));
		assertEquals(1, calls[0]);
	}
}
