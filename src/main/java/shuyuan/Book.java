package shuyuan;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Java 版本的 book 类，功能对应原 Python 脚本，并写出 good.json / error.json 两个输出文件。
 *
 * 依赖： - Java 11+ - com.fasterxml.jackson.core:jackson-databind
 */
public class Book {
	private final String file;
	private final String type; // "url" 或 文件扩展名 或 null
	private static final ObjectMapper MAPPER = new ObjectMapper();
	private final HttpClient httpClient;

	public Book(String file) {
		this.file = file;
		this.type = recogType(file);
		this.httpClient = createInsecureHttpClient();
	}

	private String recogType(String file) {
		if (file == null) {
			return null;
		}
		if (file.startsWith("http")) {
			return "url";
		} else {
			Path p = Path.of(file);
			if (Files.exists(p)) {
				String name = p.getFileName().toString();
				int idx = name.lastIndexOf('.');
				return idx >= 0 ? name.substring(idx) : "";
			} else {
				return null;
			}
		}
	}

	/**
	 * 读取 JSON 并反序列化为 List<Map<String,Object>>
	 */
	public List<Map<String, Object>> jsonToBooks() {
		try {
			if ("url".equals(this.type)) {
				String body = getStringFromUrl(this.file, Duration.ofSeconds(10));
				if (body == null || body.isBlank()) {
					return Collections.emptyList();
				}
				return MAPPER.readValue(body, new TypeReference<List<Map<String, Object>>>() {
				});
			} else {
				String content = Files.readString(Path.of(this.file));
				if (content == null || content.isBlank()) {
					return Collections.emptyList();
				}
				return MAPPER.readValue(content, new TypeReference<List<Map<String, Object>>>() {
				});
			}
		} catch (Exception e) {
			System.err.println("读取或解析 JSON 失败: " + e.getMessage());
			return Collections.emptyList();
		}
	}

	/**
	 * 检查单个书源是否可达（根据 bookSourceUrl 字段） 返回 Map 包含 "book" -> 原始 book map, "status" ->
	 * Boolean
	 */
	public Map<String, Object> check(Map<String, Object> abook, int timeoutSeconds) {
		Map<String, Object> result = new HashMap<>();
		result.put("book", abook);
		if (abook == null) {
			result.put("status", false);
			return result;
		}
		Object urlObj = abook.get("bookSourceUrl");
		if (urlObj == null) {
			result.put("status", false);
			return result;
		}
		String url = urlObj.toString();
		try {
			HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url))
					.timeout(Duration.ofSeconds(timeoutSeconds))
					.header("User-Agent",
							"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Safari/537.36")
					.GET().build();

			HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
			int status = response.statusCode();
			result.put("status", status == 200);
			return result;
		} catch (Exception e) {
			result.put("status", false);
			return result;
		}
	}

	/**
	 * 并行检查书源，返回一个 Map：{ "good": List<book>, "error": List<book> }
	 * 并输出进度条（文本形式）；同时会把结果写到 good.json / error.json（输出目录为输入文件所在目录或当前目录）
	 */
	public Map<String, List<Map<String, Object>>> checkBooksAndWrite(int workers, int timeoutSeconds) {
		List<Map<String, Object>> books = jsonToBooks();
		List<Map<String, Object>> good = new ArrayList<>();
		List<Map<String, Object>> error = new ArrayList<>();

		if (books.isEmpty()) {
			System.out.println("没有读取到书源数据，退出。");
			Map<String, List<Map<String, Object>>> emptyRes = new HashMap<>();
			emptyRes.put("good", good);
			emptyRes.put("error", error);
			return emptyRes;
		}

		ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, workers));
		try {
			List<Future<Map<String, Object>>> futures = new ArrayList<>();
			for (Map<String, Object> b : books) {
				futures.add(pool.submit(() -> check(b, timeoutSeconds)));
			}

			int count = 0;
			final int countAll = books.size();
			System.out.println("----------------");
			System.out.println("检验进度：");
			for (Future<Map<String, Object>> f : futures) {
				Map<String, Object> res;
				try {
					res = f.get();
				} catch (ExecutionException | InterruptedException ex) {
					res = new HashMap<>();
					res.put("book", null);
					res.put("status", false);
				}

				Boolean ok = Boolean.FALSE;
				Object s = res.get("status");
				if (s instanceof Boolean) {
					ok = (Boolean) s;
				}

				@SuppressWarnings("unchecked")
				Map<String, Object> bookObj = (Map<String, Object>) res.get("book");
				if (ok) {
					if (bookObj != null) {
						good.add(bookObj);
					}
				} else {
					if (bookObj != null) {
						error.add(bookObj);
					}
				}

				count++;
				double per = (double) count / (double) countAll;
				int pLen = (int) (per * 20); // total width 20 slots (# per 5%)
				StringBuilder p = new StringBuilder();
				for (int i = 0; i < pLen; i++) {
					p.append('#');
				}
				System.out.print("\r[" + p + "] " + String.format("%.2f%%", per * 100));
			}
			System.out.println(); // 换行

			// 写出文件到输入文件目录或当前目录
			Path outDir = resolveOutputDirectory();
			try {
				writeJsonListToFile(good, outDir.resolve("good.json"));
				writeJsonListToFile(error, outDir.resolve("error.json"));
				System.out.println("结果已写入: " + outDir.resolve("good.json") + " , " + outDir.resolve("error.json"));
			} catch (IOException e) {
				System.err.println("写出结果文件失败: " + e.getMessage());
			}

		} finally {
			pool.shutdownNow();
		}

		Map<String, List<Map<String, Object>>> ans = new HashMap<>();
		ans.put("good", good);
		ans.put("error", error);
		return ans;
	}

	/**
	 * 去重：按 bookSourceUrl 保留首次出现的书源
	 */
	public List<Map<String, Object>> dedup(List<Map<String, Object>> books) {
		if (books == null) {
			return Collections.emptyList();
		}
		Set<String> seen = new HashSet<>();
		List<Map<String, Object>> out = new ArrayList<>();
		for (Map<String, Object> b : books) {
			if (b == null) {
				continue;
			}
			Object urlObj = b.get("bookSourceUrl");
			if (urlObj == null) {
				continue;
			}
			String url = urlObj.toString();
			if (!seen.contains(url)) {
				seen.add(url);
				out.add(b);
			}
		}
		return out;
	}

	// ---------- 辅助方法 ----------

	private String getStringFromUrl(String url, Duration timeout) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url)).timeout(timeout).header("User-Agent",
				"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Safari/537.36")
				.GET().build();
		HttpResponse<String> resp = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
		if (resp.statusCode() == 200) {
			return resp.body();
		} else {
			throw new IOException("HTTP status: " + resp.statusCode());
		}
	}

	private static HttpClient createInsecureHttpClient() {
		try {
			SSLContext sslContext = SSLContext.getInstance("TLS");
			TrustManager[] trustAll = new TrustManager[] { new X509TrustManager() {
				@Override
				public java.security.cert.X509Certificate[] getAcceptedIssuers() {
					return new java.security.cert.X509Certificate[0];
				}

				@Override
				public void checkClientTrusted(java.security.cert.X509Certificate[] certs, String authType) {
				}

				@Override
				public void checkServerTrusted(java.security.cert.X509Certificate[] certs, String authType) {
				}
			} };
			sslContext.init(null, trustAll, new java.security.SecureRandom());
			return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).sslContext(sslContext)
					.version(HttpClient.Version.HTTP_1_1).build();
		} catch (NoSuchAlgorithmException | KeyManagementException e) {
			return HttpClient.newBuilder().build();
		}
	}

	private Path resolveOutputDirectory() {
		if (!"url".equals(this.type) && this.file != null) {
			Path p = Path.of(this.file);
			Path parent = p.getParent();
			return parent != null ? parent : Path.of(".");
		} else {
			return Path.of(".");
		}
	}

	private void writeJsonListToFile(List<Map<String, Object>> list, Path outFile) throws IOException {
		// 确保父目录存在
		Path parent = outFile.getParent();
		if (parent != null && !Files.exists(parent)) {
			Files.createDirectories(parent);
		}
		MAPPER.writerWithDefaultPrettyPrinter().writeValue(outFile.toFile(), list);
	}

	// 简单示例用法
	public static void main(String[] args) {
		String input = "F:\\编译器-插件\\书源\\a.json";
		int workers = 30;
		int timeoutSeconds = 5;

		Book b = new Book(input);
		List<Map<String, Object>> books = b.jsonToBooks();
		System.out.println("读取到书源数: " + books.size());

		// 可选去重
		books = b.dedup(books);
		System.out.println("去重后书源数: " + books.size());

		// 如果你想将去重后的列表写回临时文件再供 check 使用，可以改造；这里我们直接把读取结果放回文件再检测
		// 为简单起见，调用 checkBooksAndWrite，这个方法内部会再次读取（使用构造时的 file），
		// 如果你需要先替换内部数据源（用去重后的 books）再检测，请告诉我我会把类改为支持注入 books 列表。
		b.checkBooksAndWrite(workers, timeoutSeconds);
		System.out.println("完成。");
	}
}