package shuyuan;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import com.fasterxml.jackson.databind.ObjectMapper;

import cn.hutool.json.JSONObject;

public class WebSocketUtil {

	private WebSocketClient client;
	private ObjectMapper mapper = new ObjectMapper();

	/**
	 * 建立WebSocket连接
	 *
	 * @param uri WebSocket服务器地址，例如 ws://172.16.30.168:1123/bookSourceDebug
	 * @throws Exception 连接异常
	 */
	public void connect(String socketurl, String uri, Map<String, JSONObject> objMap, List<Object> dellist)
			throws Exception {
		client = new WebSocketClient(new URI(socketurl)) {
			@Override
			public void onOpen(ServerHandshake handshakedata) {
			}

			@Override
			public void onMessage(String message) {
				// 判断条件：消息中包含 java.net.SocketException 则标记成功
				if (message.contains("Exception")) {
					JSONObject jsonObject = objMap.get(uri);
					System.out.println("Received message: " + message);
					System.out.println(jsonObject);
					dellist.add(jsonObject);
				}
			}

			@Override
			public void onClose(int code, String reason, boolean remote) {
			}

			@Override
			public void onError(Exception ex) {
				ex.printStackTrace();
			}
		};

	}

	/**
	 * 发送Map格式参数，会转换成JSON字符串发送
	 *
	 * @param params 需要发送的键值对参数
	 * @throws Exception 序列化或发送异常
	 */
	public void send(Map<String, Object> params) throws Exception {
		if (client == null || !client.isOpen()) {
			throw new IllegalStateException("WebSocket is not connected or has been closed.");
		}
		String json = mapper.writeValueAsString(params);
		client.send(json);
	}

	/**
	 * 关闭连接
	 */
	public void close() {
		if (client != null) {
			client.close();
		}
	}

	/**
	 * 禁用SSL证书验证（不安全，测试用）
	 */
	private static void disableSslVerification() throws Exception {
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

		SSLContext sc = SSLContext.getInstance("TLSv1.2"); // 强制TLS 1.2
		sc.init(null, trustAllCerts, new SecureRandom());
		HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());

		HostnameVerifier allHostsValid = (hostname, session) -> true;
		HttpsURLConnection.setDefaultHostnameVerifier(allHostsValid);
	}

	/**
	 * 检查URL是否连通，跳过SSL证书校验
	 * 
	 * @param urlString     URL字符串，例如："https://www.71wx.com"
	 * @param timeoutMillis 连接及读取超时毫秒数
	 * @return 是否连通
	 */
	public static boolean isUrlReachableSkipSSL(String urlString, int timeoutMillis) {
		HttpURLConnection connection = null;
		try {
			disableSslVerification();

			URL url = new URL(urlString);
			connection = (HttpURLConnection) url.openConnection();

			connection.setConnectTimeout(timeoutMillis);
			connection.setReadTimeout(timeoutMillis);
			connection.setRequestMethod("GET");
			connection.setInstanceFollowRedirects(true);

			int responseCode = connection.getResponseCode();

			return (responseCode >= 200 && responseCode < 300);
		} catch (Exception e) {
			e.printStackTrace();
			// 任何异常视为不通
			return false;
		} finally {
			if (connection != null) {
				connection.disconnect();
			}
		}
	}

	// 简单测试
	public static void main(String[] args) throws Exception {
		System.out.println(isUrlReachableSkipSSL("https://www.tvbts.net", 5000));
		WebSocketUtil wsUtil = new WebSocketUtil();
		wsUtil.connect("ws://172.16.30.168:1123/bookSourceDebug", null, null, null);
		Map<String, Object> params = new HashMap<>();
		params.put("tag", "http://www.6qing6.com");
		// params.put("tag", "http://www.ujxsw.com");
		params.put("key", "我");
		wsUtil.send(params);
		// 等待接收消息后关闭
		Thread.sleep(5000);
		wsUtil.close();

	}
}
