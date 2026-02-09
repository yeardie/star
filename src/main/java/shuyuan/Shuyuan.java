package shuyuan;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

public class Shuyuan {
	// 调试
	private final static String DEBUG_URL = "ws://172.16.30.168:1123/bookSourceDebug";
	// 保存
	private final static String SAVE_URL = "http://172.16.30.168:1122/saveBookSource";
	// 获取
	private final static String GET_URL = "http://172.16.30.168:1122/getBookSources";
	// 删除
	private final static String DEL_URL = "http://172.16.30.168:1122/deleteBookSources";
	// 删除
	private static List<Object> delList = new ArrayList<>();
	// 保存
	private static Map<String, JSONObject> map_save_list = new HashMap<>();

	private static Map<String, Object> map_del_List = new HashMap<>();

	private final static HttpClient CLIENT = createUnsafeClient();

	public static void main(String[] args) throws Exception {
		// 判断是否重复
		List<String> urlList = new ArrayList<>();
		String body = HttpUtil.createGet(GET_URL).execute().body();
		JSONArray jsonArray = JSONUtil.parseObj(body).getJSONArray("data");
		// 去除重复和无搜索地址
		jsonArray.forEach(obj -> {
			// String url = JSONUtil.parseObj(obj).getStr("bookSourceUrl");
			String searchUrl = JSONUtil.parseObj(obj).getStr("searchUrl");
			if (StringUtils.isNotBlank(searchUrl)) {
				String url2 = extractUrl(searchUrl);
				if (StringUtils.isNotBlank(url2)) {
					if (urlList.contains(url2)) {
						delList.add(obj);
					} else {
						// 判断地址是否存活
						if (isUrlReachable(url2)) {
							urlList.add(url2);
							map_save_list.put(url2, JSONUtil.parseObj(obj));
						} else {
							delList.add(obj);
						}
					}
				}
			} else {
				delList.add(obj);
			}
			if (delList.size() == 10) {
				del();
				delList.clear();
			}
		});
		// 删除
		del();
		// 校验
		// debug();
		delList.forEach(System.out::println);

	}

	public static HttpClient createUnsafeClient() {
		try {
			// 1. 也是最重要的：设置一个“什么都信”的信任管理器
			TrustManager[] trustAllCerts = new TrustManager[] { new X509TrustManager() {
				@Override
				public X509Certificate[] getAcceptedIssuers() {
					return new X509Certificate[0];
				}

				@Override
				public void checkClientTrusted(X509Certificate[] certs, String authType) {
				}

				@Override
				public void checkServerTrusted(X509Certificate[] certs, String authType) {
				}
			} };

			// 2. 初始化 SSLContext
			SSLContext sslContext = SSLContext.getInstance("TLS");
			sslContext.init(null, trustAllCerts, new SecureRandom());

			// 3. (可选) 禁用主机名验证 (解决证书域名不匹配问题)
			// 注意：这是全局设置，只针对 java.net.http.HttpClient
			System.setProperty("jdk.internal.httpclient.disableHostnameVerification", "true");

			// 4. 构建 Client，注入上面的 sslContext
			return HttpClient.newBuilder().sslContext(sslContext) // 注入自定义 SSL 上下文
					.followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();

		} catch (Exception e) {
			throw new RuntimeException("无法创建忽略 SSL 的 Client", e);
		}
	}

	// 校验网址是否连通
	public static boolean isUrlReachable(String urlString) {
		if (urlString == null || urlString.isBlank()) {
			return false;
		}

		try {
			// 1. 强制策略：如果输入的是 http，强制升级为 https
			// 解决 connect timed out 最核心的一步
			if (urlString.startsWith("http://")) {
				urlString = urlString.replace("http://", "https://");
			}

			// 2. 构建请求
			HttpRequest request = HttpRequest.newBuilder().uri(URI.create(urlString))
					.method("GET", HttpRequest.BodyPublishers.noBody()) // 使用 GET
					// 3. 高级伪装头
					.header("User-Agent",
							"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
					.header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,*/*;q=0.8")
					.header("Referer", urlString)
					// 4. 字节范围请求：既绕过 HEAD 屏蔽，又极大降低带宽消耗，提升检测速度
					.header("Range", "bytes=0-1000").timeout(Duration.ofSeconds(8)) // 整体请求超时
					.build();

			// 3. 发送请求
			HttpResponse<Void> response = CLIENT.send(request, HttpResponse.BodyHandlers.discarding());
			int code = response.statusCode();

			// 4. 判定标准：只要状态码小于 500，都说明服务器有响应
			// 200(OK), 206(Partial), 301/302(Jump), 403/404(Refused/NotFound) ->
			// 统统算作“服务器活着”
			// ================= 核心判定逻辑 =================
			// 情况 A: 403 Forbidden -> 算成功 (网站活着，只是有防火墙)
			if (code == 403) {
				return true;
			}

			// 情况 B: 200-399 (200 OK, 206 Partial, 301/302 Redirect) -> 算成功
			if (code >= 200 && code < 400) {
				return true;
			}

			// 情况 C: 404 Not Found, 500 Error, 502 Bad Gateway -> 算失败
			return false;
			// ==============================================

		} catch (Exception e) {
			// 出现任何异常（超时、DNS失败、SSL握手失败）都视为不通
			// 调试时可打开下面这行:
			System.err.println(urlString + " 检测失败: " + e.getMessage());
			return false;
		}
	}

	// 截取正确的url
	private static String extractUrl(String input) {
		// 注意 ? 表示 0 或 1 次匹配字符 s
		String regex = "(https?://[a-zA-Z0-9.-]+)";
		Pattern pattern = Pattern.compile(regex);
		Matcher matcher = pattern.matcher(input);
		if (matcher.find()) {
			return matcher.group(1);
		}
		return null;
	}

	// 调试
	private static void debug() throws Exception {
		map_save_list.forEach((k, v) -> {
			try {
				WebSocketUtil wsUtil = new WebSocketUtil();
				wsUtil.connect(DEBUG_URL, k, map_save_list, delList);
				Map<String, Object> params = new HashMap<>();
				String str = v.getStr("bookSourceUrl");
				params.put("tag", str);
				params.put("key", "我");
				wsUtil.send(params);
				// 等待接收消息后关闭
				Thread.sleep(5000);
				wsUtil.close();
				System.out.println("无效书源：" + JSONUtil.parse(delList));
			} catch (Exception e) {
				e.printStackTrace();
			}

		});

	}

	// 保存
	private static void save(JSONObject obj) {
		obj.set("bookSourceGroup", "阅");
		String body2 = HttpUtil.createPost(SAVE_URL).body(JSONUtil.parse(obj).toString()).execute().body();
		System.out.println(body2);
	}

	// 删除
	private static void del() {
		if (!CollectionUtils.isEmpty(delList)) {
			String body2 = HttpUtil.createPost(DEL_URL).body(JSONUtil.parseArray(delList).toString()).execute().body();
			System.out.println(body2);
		}
	}

	private static boolean isConnect(String url) {
		try {
			HttpUtil.createGet(url).execute().body();
		} catch (Exception e) {
			return false;
		}
		return true;
	}
}
