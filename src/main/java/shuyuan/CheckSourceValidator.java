package shuyuan;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/**
 * CheckSourceValidator
 *
 * - 输入：JSON 字符串，格式请参见 InputPayload 类注释 / 示例。 - 输出：返回 JSON 字符串，表示每个 BookSource
 * 的校验结果（包含 groups、errorComment、respondTimeMs 等字段）。
 *
 * 依赖： - Jackson (com.fasterxml.jackson.core:jackson-databind)
 *
 * 使用示例： String outputJson = CheckSourceValidator.validate(inputJsonString);
 *
 * 设计要点： - 将 Kotlin 服务中的核心校验逻辑移植为可被调用的 Java 类（可在非 Android 环境运行）。 -
 * 支持并发校验（config.threadCount），对每个书源使用相同的超时（config.timeoutMs）。 - 将网络/解析动作抽象为
 * WebBookClient；内置一个简单 MockWebBookClient，可按需替换为真实实现。
 *
 * 输入 JSON 示例： { "config": { "threadCount": 4, "timeoutMs": 20000,
 * "checkSearch": true, "checkDiscovery": true, "checkInfo": true,
 * "checkCategory": true, "checkContent": true, "keyword": "测试" }, "sources": [
 * { "id": "s1", "bookSourceName": "good-source", "bookSourceUrl":
 * "https://example.com/good", "searchUrl":
 * "https://example.com/search?q={keyword}", "exploreUrl":
 * "https://example.com/explore", "bookSourceType": "web" } ] }
 */
public class CheckSourceValidator {

	// --- Data classes ---
	public static class Config {
		public int threadCount = Math.max(1, Runtime.getRuntime().availableProcessors());
		public long timeoutMs = 20_000L;
		public boolean checkSearch = true;
		public boolean checkDiscovery = true;
		public boolean checkInfo = true;
		public boolean checkCategory = true;
		public boolean checkContent = true;
		public String keyword = "测试";
	}

	public static class InputPayload {
		public Config config = new Config();
		public List<BookSource> sources = new ArrayList<>();
	}

	public static class BookSource {
		public String id;
		public String bookSourceName;
		public String bookSourceUrl;
		public String searchUrl;
		public String exploreUrl;
		public String bookSourceType; // "web" | "file" | ...
		public List<String> groups = new ArrayList<>();
		public String errorComment;
		public long respondTimeMs;

		@JsonIgnore
		public Map<String, Object> attrs = new HashMap<>();

		public void addGroup(String g) {
			if (g == null) {
				return;
			}
			if (groups == null) {
				groups = new ArrayList<>();
			}
			if (!groups.contains(g)) {
				groups.add(g);
			}
		}

		public void removeGroup(String g) {
			if (groups == null) {
				return;
			}
			groups.remove(g);
		}

		public String getInvalidGroupNames() {
			if (groups == null || groups.isEmpty()) {
				return "";
			}
			return groups.stream().filter(Objects::nonNull).collect(Collectors.joining("; "));
		}

		public void addErrorComment(Throwable t) {
			if (t == null) {
				return;
			}
			String msg = t.getClass().getSimpleName() + ": " + safeMessage(t);
			if (errorComment == null || errorComment.isEmpty()) {
				errorComment = msg;
			} else {
				errorComment = errorComment + " | " + msg;
			}
		}

		private String safeMessage(Throwable t) {
			String m = t.getMessage();
			return m == null ? "" : m;
		}
	}

	public static class Book {
		public String title;
		public String tocUrl;
		public String id;
	}

	public static class Chapter {
		public String title;
		public String url;
		public boolean isVolume = false;
	}

	// --- Exceptions (mimic original behavior) ---
	public static class ContentEmptyException extends Exception {
		public ContentEmptyException(String m) {
			super(m);
		}
	}

	public static class TocEmptyException extends Exception {
		public TocEmptyException(String m) {
			super(m);
		}
	}

	public static class NoStackTraceException extends Exception {
		public NoStackTraceException(String m) {
			super(m);
		}

		@Override
		public synchronized Throwable fillInStackTrace() {
			return this;
		}
	}

	public static class ScriptException extends Exception {
		public ScriptException(String m) {
			super(m);
		}
	}

	// --- WebBook client abstraction ---
	public interface WebBookClient {
		List<Book> searchBooks(BookSource source, String keyword) throws Exception;

		List<Book> exploreBooks(BookSource source, String exploreUrl) throws Exception;

		void getBookInfo(BookSource source, Book book) throws Exception;

		List<Chapter> getChapterList(BookSource source, Book book) throws Exception;

		void getContent(BookSource source, Book book, Chapter chapter, String nextChapterUrl) throws Exception;
	}

	/**
	 * 简单 Mock 实现： - URL / 字段包含 "fail" -> 模拟失败（返回空或抛异常） - 包含 "js" -> 抛
	 * ScriptException - 其它情况模拟成功
	 */
	public static class MockWebBookClient implements WebBookClient {
		private static boolean contains(String s, String sub) {
			return s != null && s.toLowerCase().contains(sub);
		}

		private static void sleepShort() {
			try {
				Thread.sleep(120);
			} catch (InterruptedException ignored) {
			}
		}

		@Override
		public List<Book> searchBooks(BookSource source, String keyword) throws Exception {
			sleepShort();
			if (contains(source.searchUrl, "fail")) {
				return Collections.emptyList();
			}
			if (contains(source.searchUrl, "js")) {
				throw new ScriptException("js error in search");
			}
			Book b = new Book();
			b.title = "Searched Book";
			b.tocUrl = "";
			b.id = source.id + "-b1";
			return Collections.singletonList(b);
		}

		@Override
		public List<Book> exploreBooks(BookSource source, String exploreUrl) throws Exception {
			sleepShort();
			if (contains(exploreUrl, "fail")) {
				return Collections.emptyList();
			}
			if (contains(exploreUrl, "js")) {
				throw new ScriptException("js error in explore");
			}
			Book b = new Book();
			b.title = "Explored Book";
			b.tocUrl = "";
			b.id = source.id + "-e1";
			return Collections.singletonList(b);
		}

		@Override
		public void getBookInfo(BookSource source, Book book) throws Exception {
			sleepShort();
			if (contains(source.bookSourceUrl, "fail-info")) {
				throw new Exception("getBookInfo fail");
			}
			book.tocUrl = source.bookSourceUrl + "/book/" + (book.id == null ? "unknown" : book.id) + "/toc";
		}

		@Override
		public List<Chapter> getChapterList(BookSource source, Book book) throws Exception {
			sleepShort();
			if (contains(source.bookSourceUrl, "fail-toc")) {
				throw new TocEmptyException("toc empty");
			}
			Chapter c1 = new Chapter();
			c1.title = "Chapter 1";
			c1.url = (book.tocUrl == null ? source.bookSourceUrl + "/1" : book.tocUrl + "/1");
			Chapter c2 = new Chapter();
			c2.title = "Chapter 2";
			c2.url = (book.tocUrl == null ? source.bookSourceUrl + "/2" : book.tocUrl + "/2");
			return Arrays.asList(c1, c2);
		}

		@Override
		public void getContent(BookSource source, Book book, Chapter chapter, String nextChapterUrl) throws Exception {
			sleepShort();
			if (contains(source.bookSourceUrl, "fail-content")) {
				throw new ContentEmptyException("content empty");
				// success: nothing to do
			}
		}
	}

	// --- Core checker ---
	private final WebBookClient client;
	private final Config config;

	public CheckSourceValidator(WebBookClient client, Config config) {
		this.client = client;
		this.config = config;
	}

	public BookSource checkOne(BookSource source) {
		long start = System.nanoTime();
		if (source.groups == null) {
			source.groups = new ArrayList<>();
		}
		source.groups.removeIf(Objects::isNull);
		source.errorComment = null;

		try {
			// run doCheckSource within timeout per source (the caller may also add a
			// higher-level timeout)
			if (config.timeoutMs <= 0) {
				doCheckSource(source);
			} else {
				runWithTimeout(() -> {
					doCheckSource(source);
					return null;
				}, config.timeoutMs, TimeUnit.MILLISECONDS);
			}
		} catch (TimeoutException te) {
			source.addGroup("校验超时");
			source.addErrorComment(te);
		} catch (ExecutionException ee) {
			Throwable cause = ee.getCause() == null ? ee : ee.getCause();
			handleFailureException(source, cause);
		} catch (NoStackTraceException ne) {
			// preserve message but don't mark as '网站失效'
			source.addErrorComment(ne);
		} catch (Exception e) {
			handleFailureException(source, e);
		} finally {
			long end = System.nanoTime();
			source.respondTimeMs = TimeUnit.NANOSECONDS.toMillis(end - start);
		}
		return source;
	}

	private void handleFailureException(BookSource source, Throwable t) {
		if (t instanceof ScriptException) {
			source.addGroup("js失效");
		} else if (t instanceof NoStackTraceException) {
			// already handled above
		} else {
			source.addGroup("网站失效");
		}
		source.addErrorComment(t instanceof Exception ? (Exception) t : new Exception(t));
	}

	private void doCheckSource(BookSource source) throws Exception {
		// clean previous markers already handled in checkOne

		// 校验搜索
		if (config.checkSearch) {
			String searchWord = (config.keyword == null || config.keyword.isEmpty()) ? "测试" : config.keyword;
			if (source.searchUrl == null || source.searchUrl.trim().isEmpty()) {
				source.addGroup("搜索链接规则为空");
			} else {
				List<Book> searchBooks = client.searchBooks(source, searchWord);
				if (searchBooks == null || searchBooks.isEmpty()) {
					source.addGroup("搜索失效");
				} else {
					source.removeGroup("搜索失效");
					checkBookWithInnerTimeout(searchBooks.get(0), source, true);
				}
			}
		}

		// 校验发现
		if (config.checkDiscovery && source.exploreUrl != null && !source.exploreUrl.trim().isEmpty()) {
			String url = source.exploreUrl;
			if (url == null || url.trim().isEmpty()) {
				source.addGroup("发现规则为空");
			} else {
				List<Book> exploreBooks = client.exploreBooks(source, url);
				if (exploreBooks == null || exploreBooks.isEmpty()) {
					source.addGroup("发现失效");
				} else {
					source.removeGroup("发现失效");
					checkBookWithInnerTimeout(exploreBooks.get(0), source, false);
				}
			}
		}

		String finalCheckMessage = source.getInvalidGroupNames();
		if (finalCheckMessage != null && !finalCheckMessage.isBlank()) {
			throw new NoStackTraceException(finalCheckMessage);
		}
	}

	private void checkBookWithInnerTimeout(Book book, BookSource source, boolean isSearchBook) throws Exception {
		// inner timeout per book-checking can reuse config.timeoutMs
		if (config.timeoutMs <= 0) {
			checkBook(book, source, isSearchBook);
			return;
		}
		try {
			runWithTimeout(() -> {
				checkBook(book, source, isSearchBook);
				return null;
			}, config.timeoutMs, TimeUnit.MILLISECONDS);
		} catch (TimeoutException te) {
			throw te;
		}
	}

	private void checkBook(Book book, BookSource source, boolean isSearchBook) throws Exception {
		if (!config.checkInfo) {
			return;
		}

		if (book.tocUrl == null || book.tocUrl.isBlank()) {
			client.getBookInfo(source, book);
		}

		if (!config.checkCategory || "file".equalsIgnoreCase(source.bookSourceType)) {
			return;
		}

		List<Chapter> toc = client.getChapterList(source, book).stream()
				.filter(c -> !(c.isVolume && c.url != null && c.url.startsWith(c.title))).limit(2)
				.collect(Collectors.toList());

		if (toc.isEmpty()) {
			throw new TocEmptyException("empty toc");
		}

		String nextChapterUrl = toc.size() >= 2 ? toc.get(1).url : toc.get(0).url;

		if (!config.checkContent) {
			return;
		}

		client.getContent(source, book, toc.get(0), nextChapterUrl);
	}

	private <T> T runWithTimeout(Callable<T> task, long timeout, TimeUnit unit) throws Exception {
		ExecutorService single = Executors.newSingleThreadExecutor();
		Future<T> f = single.submit(task);
		try {
			return f.get(timeout, unit);
		} catch (TimeoutException te) {
			f.cancel(true);
			throw te;
		} catch (ExecutionException ee) {
			throw ee;
		} finally {
			single.shutdownNow();
		}
	}

	// --- Static helper: parse JSON, run parallel checks, return JSON ---
	/**
	 * 校验入口：传入 JSON 字符串，返回 JSON 字符串结果。 使用默认 MockWebBookClient；如需自定义 client，使用
	 * createAndRun 方法。
	 */
	public static String validate(String inputJson) throws IOException, InterruptedException {
		ObjectMapper om = new ObjectMapper();
		InputPayload payload = om.readValue(inputJson, InputPayload.class);
		return createAndRun(new MockWebBookClient(), payload.config == null ? new Config() : payload.config,
				payload.sources, om);
	}

	/**
	 * 更灵活的入口：传入自定义 WebBookClient、config、sources，返回 JSON 字符串。
	 */
	public static String createAndRun(WebBookClient client, Config cfg, List<BookSource> sources)
			throws IOException, InterruptedException {
		ObjectMapper om = new ObjectMapper();
		return createAndRun(client, cfg, sources, om);
	}

	private static String createAndRun(WebBookClient client, Config cfg, List<BookSource> sources, ObjectMapper om)
			throws IOException, InterruptedException {
		// make effectively-final copies for use inside lambdas
		final Config cfgFinal = (cfg == null) ? new Config() : cfg;
		final List<BookSource> sourcesFinal = (sources == null) ? new ArrayList<>() : sources;

		CheckSourceValidator validator = new CheckSourceValidator(client, cfgFinal);

		int threads = Math.max(1, Math.min(cfgFinal.threadCount, 64));
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		List<Future<BookSource>> futures = new ArrayList<>();

		for (BookSource s : sourcesFinal) {
			// submit per-source task
			futures.add(pool.submit(() -> {
				// For each source, run checkOne but add an outer-level timeout as well.
				long start = System.nanoTime();
				try {
					if (cfgFinal.timeoutMs <= 0) {
						return validator.checkOne(s);
					} else {
						// run checkOne with timeout by submitting to single thread
						ExecutorService single = Executors.newSingleThreadExecutor();
						Future<BookSource> inner = single.submit(() -> validator.checkOne(s));
						try {
							return inner.get(cfgFinal.timeoutMs, TimeUnit.MILLISECONDS);
						} catch (TimeoutException te) {
							inner.cancel(true);
							s.addGroup("校验超时");
							s.addErrorComment(te);
							return s;
						} finally {
							single.shutdownNow();
						}
					}
				} finally {
					long end = System.nanoTime();
					s.respondTimeMs = TimeUnit.NANOSECONDS.toMillis(end - start);
				}
			}));
		}

		pool.shutdown();
		pool.awaitTermination(Math.max(30, (int) (cfgFinal.timeoutMs / 1000) + 10), TimeUnit.SECONDS);

		List<BookSource> results = new ArrayList<>();
		for (Future<BookSource> f : futures) {
			try {
				results.add(f.get());
			} catch (Exception e) {
				// fallback error entry
				BookSource failure = new BookSource();
				failure.bookSourceName = "unknown";
				failure.addGroup("网站失效");
				failure.addErrorComment(e);
				results.add(failure);
			}
		}

		om.enable(SerializationFeature.INDENT_OUTPUT);
		return om.writeValueAsString(results);
	}

	// --- Convenience main for quick testing (reads input.json path or stdin) ---
	public static void main(String[] args) throws Exception {
		String inputJson = "[" + "  {\n" + "    \"bookSourceComment\": \"\",\n" + "    \"bookSourceGroup\": \"小说\",\n"
				+ "    \"bookSourceName\": \"包同人圈\",\n" + "    \"bookSourceType\": 0,\n"
				+ "    \"bookSourceUrl\": \"https://199.33.126.51\",\n" + "    \"bookUrlPattern\": \"\",\n"
				+ "    \"customOrder\": 0,\n" + "    \"enabled\": true,\n" + "    \"enabledCookieJar\": true,\n"
				+ "    \"enabledExplore\": true,\n"
				+ "    \"exploreUrl\": \"同人小说::/tongren/<,index_{{page}}.html>\\n全本同人::/tags-150-{{page-1}}.html\\n连载同人::/tags-151-{{page-1}}.html\\n排行榜单::/hot/<,index_{{page}}.html>\",\n"
				+ "    \"header\": \"{\\n  \\\"User-Agent\\\": \\\"Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/78.0.3904.96 Safari/537.36\\\"\\n}\",\n"
				+ "    \"lastUpdateTime\": 1720592376949,\n" + "    \"loginUrl\": \"\",\n"
				+ "    \"respondTime\": 3836,\n" + "    \"ruleBookInfo\": { /* ... */ },\n"
				+ "    \"ruleContent\": { /* ... */ },\n" + "    \"ruleExplore\": { /* ... */ },\n"
				+ "    \"ruleSearch\": { /* ... */ },\n" + "    \"ruleToc\": { /* ... */ },\n"
				+ "    \"searchUrl\": \"/e/search/indexstart.php,{\\n  \\\"charset\\\": \\\"gb2312\\\",\\n  \\\"method\\\": \\\"POST\\\",\\n  \\\"body\\\": \\\"keyboard={{key}}&show=title&classid=0\\\"\\n}\",\n"
				+ "    \"weight\": 0\n" + "  }\n" + "]";

		ObjectMapper om = new ObjectMapper();
		// 1) 归一化：把数值类型的 bookSourceType 改为字符串（CheckSourceValidator 的
		// BookSource.bookSourceType 为 String）
		JsonNode root = om.readTree(inputJson);
		if (root.isArray()) {
			for (JsonNode item : root) {
				JsonNode typeNode = item.get("bookSourceType");
				if (typeNode != null && typeNode.isNumber()) {
					// 将其改为字符串 "web"（或其他合适值）
					((com.fasterxml.jackson.databind.node.ObjectNode) item).put("bookSourceType", "web");
				} else if (typeNode == null) {
					((com.fasterxml.jackson.databind.node.ObjectNode) item).put("bookSourceType", "web");
				}
			}
		}
		String normalizedJson = om.writeValueAsString(root);

		// 2) 调用校验器（使用默认的 MockWebBookClient）
		String resultJson = CheckSourceValidator.validate("{ \"config\": { }, \"sources\": " + normalizedJson + " }");

		System.out.println("校验结果：");
		System.out.println(resultJson);
	}
}