package bigdata;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.Thread.UncaughtExceptionHandler;
import java.sql.Connection;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

import org.hibernate.CacheMode;
import org.hibernate.FlushMode;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.jdbc.Work;
import org.hibernate.resource.transaction.spi.TransactionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.stereotype.Component;

/**
 * 生产环境多线程异步批量入库组件（Java 1.6兼容版）
 * 
 * 核心API： - addData(T data)：添加单条数据 - addData(Collection<T>
 * items)：添加集合数据（自动处理大数据量）
 * 
 * 生产特性： 1. 智能大数据量处理 2. 多级队列水位监控 3. Session全生命周期管理 4. 失败数据持久化 5. 熔断保护机制 6. 优雅关闭
 */
@Component
public class AsyncDataProvider<T> implements ApplicationListener<ContextRefreshedEvent>, DisposableBean {

	private static final Logger log = LoggerFactory.getLogger(AsyncDataProvider.class);

	// ==================== 配置常量 ====================
	private static final int QUEUE_CAPACITY = 10000;
	private static final int FAILED_QUEUE_CAPACITY = 20000;
	private static final double QUEUE_WARN_THRESHOLD = 0.6;
	private static final double QUEUE_HIGH_THRESHOLD = 0.75;
	private static final double QUEUE_CRITICAL_THRESHOLD = 0.9;

	private static final int BATCH_SIZE = 500;
	private static final int FLUSH_INTERVAL = 50;
	private static final int MAX_RETRY = 3;
	private static final long RETRY_DELAY_BASE = 1000L;
	private static final long RETRY_DELAY_MAX = 15000L;

	private static final int CORE_THREADS = 5;
	private static final int MAX_THREADS = 30;
	private static final int SCHEDULER_THREADS = 4;
	private static final int THREAD_QUEUE_SIZE = 200;
	private static final long THREAD_IDLE_TIME = 120L;

	private static final long DISPATCH_INTERVAL = 3L;
	private static final long MONITOR_INTERVAL = 30L;
	private static final long SESSION_CHECK_INTERVAL = 45L;
	private static final long FAILED_PROCESS_INTERVAL = 120L;

	private static final long SESSION_TIMEOUT = 180000L;
	private static final long SESSION_WARN_TIME = 60000L;

	private static final double CIRCUIT_BREAKER_THRESHOLD = 0.5;
	private static final long CIRCUIT_BREAKER_DURATION = 30000L;
	private static final int CIRCUIT_BREAKER_MIN_CALLS = 100;
	private static final long WINDOW_DURATION = 60000L;

	private static final String FAILED_DATA_DIR = "attachments/bigdata/failed/";
	private static final int FAILED_BATCH_SIZE = 2000;
	private static final String CHARSET = "UTF-8";

	// ==================== 核心组件 ====================
	private final BlockingQueue<T> dataQueue = new LinkedBlockingQueue<T>(QUEUE_CAPACITY);
	private final BlockingQueue<FailedRecord<T>> failedQueue = new LinkedBlockingQueue<FailedRecord<T>>(
			FAILED_QUEUE_CAPACITY);
	private ScheduledExecutorService scheduler;
	private ThreadPoolExecutor workers;
	private final ReentrantLock dispatchLock = new ReentrantLock();

	@Autowired
	private SessionFactory sessionFactory;

	private volatile String failedDataPath;

	// ==================== Session跟踪 ====================
	private final ConcurrentHashMap<Long, SessionInfo> activeSessions = new ConcurrentHashMap<Long, SessionInfo>();

	// ==================== 状态 ====================
	private final AtomicBoolean initialized = new AtomicBoolean(false);
	private final AtomicBoolean shutdown = new AtomicBoolean(false);
	private final AtomicBoolean paused = new AtomicBoolean(false);
	private final AtomicBoolean circuitOpen = new AtomicBoolean(false);
	private volatile long circuitOpenTime = 0;
	private volatile long lastSuccessTime = System.currentTimeMillis();

	// ==================== 统计 ====================
	private final AtomicLong statReceived = new AtomicLong(0);
	private final AtomicLong statQueued = new AtomicLong(0);
	private final AtomicLong statDirect = new AtomicLong(0);
	private final AtomicLong statSuccess = new AtomicLong(0);
	private final AtomicLong statFailed = new AtomicLong(0);
	private final AtomicLong statRetry = new AtomicLong(0);
	private final AtomicLong statDropped = new AtomicLong(0);
	private final AtomicLong statCircuitBreak = new AtomicLong(0);
	private final AtomicLong sessionOpened = new AtomicLong(0);
	private final AtomicLong sessionClosed = new AtomicLong(0);
	private final AtomicInteger sessionActive = new AtomicInteger(0);
	private final AtomicLong totalProcessTime = new AtomicLong(0);
	private final AtomicLong totalProcessCount = new AtomicLong(0);
	private final AtomicLong peakQueueSize = new AtomicLong(0);
	private final AtomicInteger currentProcessingBatches = new AtomicInteger(0);

	private final AtomicLong windowSuccess = new AtomicLong(0);
	private final AtomicLong windowFailed = new AtomicLong(0);
	private volatile long windowStartTime = System.currentTimeMillis();

	// ==================== 初始化 ====================

	@Override
	public void onApplicationEvent(ContextRefreshedEvent event) {
		if (initialized.getAndSet(true)) {
			return;
		}
		try {
			validateDependencies();
			initFailedDataPath();
			createThreadPools();
			startScheduledTasks();
			printConfiguration();

			log.info("============================================================");
			log.info("AsyncDataProvider 初始化完成");
			log.info("============================================================");

		} catch (Exception e) {
			initialized.set(false);
			log.error("初始化失败", e);
			throw new RuntimeException("AsyncDataProvider初始化失败", e);
		}
	}

	private void validateDependencies() {
		if (sessionFactory == null) {
			throw new IllegalStateException("SessionFactory未注入");
		}
	}

	private void initFailedDataPath() {
		try {
			String basePath = System.getProperty("user.dir");

			try {
				Class<?> servletContextClass = Class.forName("org.apache.struts2.ServletActionContext");
				Object servletContext = servletContextClass.getMethod("getServletContext").invoke(null);
				if (servletContext != null) {
					basePath = (String) servletContext.getClass().getMethod("getRealPath", String.class)
							.invoke(servletContext, "/");
				}
			} catch (Exception e) {
				log.debug("非Web环境");
			}

			failedDataPath = basePath + File.separator + FAILED_DATA_DIR.replace("/", File.separator);
			File dir = new File(failedDataPath);
			if (!dir.exists() && dir.mkdirs()) {
				log.info("创建目录: {}", failedDataPath);
			}
		} catch (Exception e) {
			failedDataPath = FAILED_DATA_DIR;
		}
	}

	private void createThreadPools() {
		// 调度线程池
		scheduler = new ScheduledThreadPoolExecutor(SCHEDULER_THREADS, createThreadFactory("scheduler"),
				new ThreadPoolExecutor.DiscardOldestPolicy());

		// 工作线程池
		workers = new ThreadPoolExecutor(CORE_THREADS, MAX_THREADS, THREAD_IDLE_TIME, TimeUnit.SECONDS,
				new LinkedBlockingQueue<Runnable>(THREAD_QUEUE_SIZE), createThreadFactory("worker"),
				new RejectedExecutionHandler() {
					@Override
					public void rejectedExecution(Runnable r, ThreadPoolExecutor executor) {
						if (!executor.isShutdown()) {
							log.warn("任务被拒绝");
							r.run();
						}
					}
				});

		workers.allowCoreThreadTimeOut(true);
		workers.prestartAllCoreThreads();
	}

	private void startScheduledTasks() {
		// 数据分发
		scheduler.scheduleWithFixedDelay(createSafeRunnable("数据分发", new Runnable() {
			@Override
			public void run() {
				dispatch();
			}
		}), 1, DISPATCH_INTERVAL, TimeUnit.SECONDS);

		// 监控
		scheduler.scheduleWithFixedDelay(createSafeRunnable("监控", new Runnable() {
			@Override
			public void run() {
				monitor();
			}
		}), MONITOR_INTERVAL, MONITOR_INTERVAL, TimeUnit.SECONDS);

		// Session检测
		scheduler.scheduleWithFixedDelay(createSafeRunnable("Session检测", new Runnable() {
			@Override
			public void run() {
				checkSessions();
			}
		}), SESSION_CHECK_INTERVAL, SESSION_CHECK_INTERVAL, TimeUnit.SECONDS);

		// 失败数据处理
		scheduler.scheduleWithFixedDelay(createSafeRunnable("失败处理", new Runnable() {
			@Override
			public void run() {
				processFailedData();
			}
		}), FAILED_PROCESS_INTERVAL, FAILED_PROCESS_INTERVAL, TimeUnit.SECONDS);

		// 熔断检查
		scheduler.scheduleWithFixedDelay(createSafeRunnable("熔断检查", new Runnable() {
			@Override
			public void run() {
				checkCircuitBreaker();
			}
		}), 10, 10, TimeUnit.SECONDS);
	}

	private Runnable createSafeRunnable(final String name, final Runnable task) {
		return new Runnable() {
			@Override
			public void run() {
				if (shutdown.get()) {
					return;
				}
				try {
					task.run();
				} catch (Exception e) {
					log.error(name + "异常", e);
				}
			}
		};
	}

	private ThreadFactory createThreadFactory(final String name) {
		return new ThreadFactory() {
			private final AtomicInteger counter = new AtomicInteger(0);

			@Override
			public Thread newThread(Runnable r) {
				Thread t = new Thread(r, "async-" + name + "-" + counter.incrementAndGet());
				t.setDaemon(false);
				t.setUncaughtExceptionHandler(new UncaughtExceptionHandler() {
					@Override
					public void uncaughtException(Thread t, Throwable e) {
						log.error("线程异常: " + t.getName(), e);
					}
				});
				return t;
			}
		};
	}

	private void printConfiguration() {
		log.info("队列:{} 批次:{} 线程:{}-{}", new Object[] { QUEUE_CAPACITY, BATCH_SIZE, CORE_THREADS, MAX_THREADS });
	}

	// ==================== 核心API ====================

	/**
	 * 添加单条数据
	 */
	public boolean addData(T data) {
		if (!canAccept() || data == null) {
			return false;
		}

		statReceived.incrementAndGet();

		if (isCircuitOpen()) {
			statCircuitBreak.incrementAndGet();
			addToFailedQueue(data, "熔断");
			return false;
		}

		if (dataQueue.offer(data)) {
			statQueued.incrementAndGet();
			updatePeakQueueSize();
			return true;
		}

		return processSingleDirect(data);
	}

	/**
	 * 添加集合数据
	 */
	public int addData(Collection<T> items) {
		if (!canAccept() || items == null || items.isEmpty()) {
			return 0;
		}

		int size = items.size();
		statReceived.addAndGet(size);

		if (isCircuitOpen()) {
			statCircuitBreak.addAndGet(size);
			for (T item : items) {
				addToFailedQueue(item, "熔断");
			}
			return 0;
		}

		int remaining = dataQueue.remainingCapacity();
		double usage = getQueueUsage();

		if (remaining >= size && usage < QUEUE_HIGH_THRESHOLD) {
			return enqueueAll(items);
		}

		log.info("大数据处理 - 数量:{} 使用率:{}%", size, formatPercent(usage));
		return hybridProcess(new ArrayList<T>(items), remaining);
	}

	private boolean canAccept() {
		if (shutdown.get() || !initialized.get()) {
			return false;
		}
		return !paused.get();
	}

	// ==================== 入队处理 ====================

	private int enqueueAll(Collection<T> items) {
		int success = 0;
		for (T item : items) {
			if (dataQueue.offer(item)) {
				success++;
				statQueued.incrementAndGet();
			} else {
				break;
			}
		}
		updatePeakQueueSize();
		return success;
	}

	private int hybridProcess(List<T> list, int queueSpace) {
		int success = 0;

		// 入队部分
		int toEnqueue = (int) (queueSpace * 0.7);
		int enqueued = 0;

		Iterator<T> it = list.iterator();
		while (it.hasNext() && enqueued < toEnqueue) {
			if (dataQueue.offer(it.next())) {
				enqueued++;
				statQueued.incrementAndGet();
				it.remove();
			} else {
				break;
			}
		}
		success += enqueued;
		updatePeakQueueSize();

		// 剩余直接处理
		if (!list.isEmpty()) {
			log.info("直接处理: {}条", Integer.valueOf(list.size()));
			int directSuccess = processListDirect(list);
			success += directSuccess;
			statDirect.addAndGet(list.size());
		}

		return success;
	}

	// ==================== 直接处理 ====================

	private boolean processSingleDirect(T data) {
		List<T> single = new ArrayList<T>(1);
		single.add(data);
		statDirect.incrementAndGet();
		BatchResult result = processBatchWithRetry(single);
		return result.success > 0;
	}

	private int processListDirect(List<T> list) {
		int success = 0;
		for (int i = 0; i < list.size(); i += BATCH_SIZE) {
			int end = Math.min(i + BATCH_SIZE, list.size());
			List<T> batch = new ArrayList<T>(list.subList(i, end));
			BatchResult result = processBatchWithRetry(batch);
			success += result.success;
		}
		return success;
	}

	// ==================== 调度 ====================

	private void dispatch() {
		if (paused.get() || dataQueue.isEmpty()) {
			return;
		}

		if (!dispatchLock.tryLock()) {
			return;
		}

		try {
			doDispatch();
		} finally {
			dispatchLock.unlock();
		}
	}

	private void doDispatch() {
		int queueSize = dataQueue.size();
		if (queueSize == 0) {
			return;
		}

		int activeCount = workers.getActiveCount();
		int queuedTasks = workers.getQueue().size();
		int available = MAX_THREADS - activeCount - queuedTasks;

		if (available <= 0) {
			return;
		}

		int batchCount = Math.min((queueSize / BATCH_SIZE) + 1, available);
		batchCount = Math.min(batchCount, MAX_THREADS / 2);

		for (int i = 0; i < batchCount; i++) {
			final List<T> batch = new ArrayList<T>(BATCH_SIZE);
			dataQueue.drainTo(batch, BATCH_SIZE);

			if (batch.isEmpty()) {
				break;
			}

			try {
				workers.execute(new Runnable() {
					@Override
					public void run() {
						currentProcessingBatches.incrementAndGet();
						try {
							processBatchWithRetry(batch);
						} finally {
							currentProcessingBatches.decrementAndGet();
						}
					}
				});
			} catch (Exception e) {
				for (T item : batch) {
					if (!dataQueue.offer(item)) {
						addToFailedQueue(item, "调度失败");
					}
				}
			}
		}
	}

	// ==================== 批次处理 ====================

	private BatchResult processBatchWithRetry(List<T> batch) {
		String thread = Thread.currentThread().getName();
		long startTime = System.currentTimeMillis();
		BatchResult result = new BatchResult(batch.size());

		for (int retry = 0; retry <= MAX_RETRY; retry++) {
			Session session = null;
			Transaction tx = null;

			try {
				session = openSession(thread);
				tx = session.beginTransaction();

				int count = 0;
				for (T item : batch) {
					session.saveOrUpdate(item);
					count++;

					if (count % FLUSH_INTERVAL == 0) {
						session.flush();
						session.clear();
					}
				}

				session.flush();
				tx.commit();

				result.success = batch.size();
				statSuccess.addAndGet(batch.size());
				windowSuccess.addAndGet(batch.size());
				lastSuccessTime = System.currentTimeMillis();
				recordProcessTime(startTime);

				return result;

			} catch (Exception e) {
				log.error("[" + thread + "] 失败(第" + (retry + 1) + "次): " + truncate(e.getMessage(), 100));
				rollback(tx);

				if (retry < MAX_RETRY) {
					statRetry.addAndGet(batch.size());
					sleep(calculateRetryDelay(retry));
				}
			} finally {
				closeSession(session, thread);
			}
		}

		batch.size();
		statFailed.addAndGet(batch.size());
		windowFailed.addAndGet(batch.size());
		handleFailedBatch(batch);
		recordProcessTime(startTime);

		return result;
	}

	private long calculateRetryDelay(int retry) {
		long delay = RETRY_DELAY_BASE * (1L << retry);
		return Math.min(delay, RETRY_DELAY_MAX);
	}

	private void recordProcessTime(long startTime) {
		long elapsed = System.currentTimeMillis() - startTime;
		totalProcessTime.addAndGet(elapsed);
		totalProcessCount.incrementAndGet();
	}

	// ==================== 失败处理 ====================

	private void handleFailedBatch(List<T> batch) {
		for (T item : batch) {
			addToFailedQueue(item, "重试失败");
		}
	}

	private void addToFailedQueue(T data, String reason) {
		FailedRecord<T> record = new FailedRecord<T>(data, reason, System.currentTimeMillis());
		if (!failedQueue.offer(record)) {
			statDropped.incrementAndGet();
			List<FailedRecord<T>> single = new ArrayList<FailedRecord<T>>(1);
			single.add(record);
			saveFailedToFile(single);
		}
	}

	private void processFailedData() {
		if (failedQueue.isEmpty()) {
			return;
		}

		List<FailedRecord<T>> records = new ArrayList<FailedRecord<T>>();
		failedQueue.drainTo(records, FAILED_BATCH_SIZE);

		if (!records.isEmpty()) {
			saveFailedToFile(records);
		}
	}

	private void saveFailedToFile(List<FailedRecord<T>> records) {
		if (records.isEmpty()) {
			return;
		}

		String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS").format(new Date());
		String fileName = failedDataPath + "failed_" + timestamp + ".log";

		PrintWriter writer = null;
		try {
			File file = new File(fileName);
			File parent = file.getParentFile();
			if (parent != null && !parent.exists()) {
				parent.mkdirs();
			}

			writer = new PrintWriter(new OutputStreamWriter(new FileOutputStream(file, true), CHARSET));

			for (FailedRecord<T> record : records) {
				writer.println(formatTimestamp(record.time) + "|" + record.reason + "|" + record.data);
			}

			writer.flush();
			log.info("保存失败数据: {} ({}条)", fileName, Integer.valueOf(records.size()));

		} catch (Exception e) {
			log.error("保存失败: " + e.getMessage());
			statDropped.addAndGet(records.size());
		} finally {
			if (writer != null) {
				writer.close();
			}
		}
	}

	// ==================== Session管理 ====================

	private Session openSession(String thread) {
		Session session = sessionFactory.openSession();

		session.setFlushMode(FlushMode.COMMIT);
		session.setCacheMode(CacheMode.IGNORE);

		session.doWork(new Work() {
			@Override
			public void execute(Connection conn) throws SQLException {
				conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
				conn.setAutoCommit(false);
			}
		});

		Long threadId = Long.valueOf(Thread.currentThread().getId());
		activeSessions.put(threadId, new SessionInfo(session, thread, System.currentTimeMillis()));
		sessionOpened.incrementAndGet();
		sessionActive.incrementAndGet();

		return session;
	}

	private void closeSession(Session session, String thread) {
		Long threadId = Long.valueOf(Thread.currentThread().getId());
		activeSessions.remove(threadId);

		if (session != null && session.isOpen()) {
			try {
				session.close();
				sessionClosed.incrementAndGet();
				sessionActive.decrementAndGet();
			} catch (Exception e) {
				log.error("[" + thread + "] 关闭Session失败", e);
			}
		}
	}

	private void rollback(Transaction tx) {
		if (tx != null) {
			try {
				if (TransactionStatus.ACTIVE.equals(tx.getStatus())) {
					tx.rollback();
				}
			} catch (Exception e) {
			}
		}
	}

	private void checkSessions() {
		if (activeSessions.isEmpty()) {
			return;
		}

		long now = System.currentTimeMillis();
		int leaked = 0;

		Iterator<Map.Entry<Long, SessionInfo>> it = activeSessions.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Long, SessionInfo> entry = it.next();
			SessionInfo info = entry.getValue();
			long duration = now - info.openTime;

			if (duration > SESSION_TIMEOUT) {
				leaked++;
				log.error("Session泄漏 - 线程:{} 时长:{}ms", info.thread, Long.valueOf(duration));

				try {
					if (info.session != null && info.session.isOpen()) {
						info.session.close();
						sessionClosed.incrementAndGet();
						sessionActive.decrementAndGet();
					}
				} catch (Exception e) {
					// ignore
				}
				it.remove();

			} else if (duration > SESSION_WARN_TIME) {
				log.warn("Session耗时长 - 线程:{} 时长:{}ms", info.thread, Long.valueOf(duration));
			}
		}

		if (leaked > 0) {
			log.warn("清理泄漏Session: {}个", Integer.valueOf(leaked));
		}
	}

	// ==================== 熔断 ====================

	private boolean isCircuitOpen() {
		if (!circuitOpen.get()) {
			return false;
		}

		if (System.currentTimeMillis() - circuitOpenTime > CIRCUIT_BREAKER_DURATION) {
			return false;
		}

		return true;
	}

	private void checkCircuitBreaker() {
		long now = System.currentTimeMillis();

		if (now - windowStartTime > WINDOW_DURATION) {
			windowSuccess.set(0);
			windowFailed.set(0);
			windowStartTime = now;
		}

		long success = windowSuccess.get();
		long failed = windowFailed.get();
		long total = success + failed;

		if (total < CIRCUIT_BREAKER_MIN_CALLS) {
			return;
		}

		double failRate = (double) failed / total;

		if (circuitOpen.get()) {
			if (now - circuitOpenTime > CIRCUIT_BREAKER_DURATION) {
				if (failRate < CIRCUIT_BREAKER_THRESHOLD * 0.5) {
					circuitOpen.set(false);
					log.info("熔断关闭");
				}
			}
		} else {
			if (failRate >= CIRCUIT_BREAKER_THRESHOLD) {
				circuitOpen.set(true);
				circuitOpenTime = now;
				log.error("【熔断】失败率:{}%", formatPercent(failRate));
			}
		}
	}

	// ==================== 监控 ====================

	private void monitor() {
		double usage = getQueueUsage();
		int queueSize = dataQueue.size();

		updatePeakQueueSize();

		if (usage >= QUEUE_CRITICAL_THRESHOLD) {
			log.error("【严重】队列:{}%", formatPercent(usage));
			triggerEmergencyProcess();
		} else if (usage >= QUEUE_HIGH_THRESHOLD) {
			log.warn("【高水位】队列:{}%", formatPercent(usage));
		} else if (usage >= QUEUE_WARN_THRESHOLD) {
			log.warn("【警告】队列:{}%", formatPercent(usage));
		}

		long total = statSuccess.get() + statFailed.get();
		if (total > 0) {
			double failRate = (double) statFailed.get() / total;
			if (failRate > 0.05) {
				log.warn("失败率:{}%", formatPercent(failRate));
			}
		}

		log.info("统计 - 收:{} 成:{} 败:{} 队:{} S:{}",
				new Object[] { Long.valueOf(statReceived.get()), Long.valueOf(statSuccess.get()),
						Long.valueOf(statFailed.get()), Integer.valueOf(queueSize),
						Integer.valueOf(sessionActive.get()) });
	}

	private void triggerEmergencyProcess() {
		if (!dispatchLock.tryLock()) {
			return;
		}

		try {
			int count = Math.min(dataQueue.size() / BATCH_SIZE + 1, MAX_THREADS);
			for (int i = 0; i < count; i++) {
				final List<T> batch = new ArrayList<T>(BATCH_SIZE);
				dataQueue.drainTo(batch, BATCH_SIZE);

				if (batch.isEmpty()) {
					break;
				}

				try {
					workers.execute(new Runnable() {
						@Override
						public void run() {
							processBatchWithRetry(batch);
						}
					});
				} catch (Exception e) {
					for (T item : batch) {
						if (!dataQueue.offer(item)) {
							addToFailedQueue(item, "紧急处理失败");
						}
					}
				}
			}
		} finally {
			dispatchLock.unlock();
		}
	}

	private void updatePeakQueueSize() {
		int current = dataQueue.size();
		long peak = peakQueueSize.get();
		while (current > peak) {
			if (peakQueueSize.compareAndSet(peak, current)) {
				break;
			}
			peak = peakQueueSize.get();
		}
	}

	// ==================== 公共方法 ====================

	public void pause() {
		paused.set(true);
		log.info("已暂停");
	}

	public void resume() {
		paused.set(false);
		log.info("已恢复");
	}

	public void forceFlush() {
		if (initialized.get() && !shutdown.get()) {
			dispatch();
		}
	}

	public int getQueueSize() {
		return dataQueue.size();
	}

	public double getQueueUsage() {
		return (double) dataQueue.size() / QUEUE_CAPACITY;
	}

	public boolean isHealthy() {
		if (!initialized.get() || shutdown.get()) {
			return false;
		}
		if (circuitOpen.get()) {
			return false;
		}
		return getQueueUsage() < QUEUE_CRITICAL_THRESHOLD;
	}

	public Map<String, Object> getStatistics() {
		Map<String, Object> stats = new LinkedHashMap<String, Object>();

		stats.put("received", Long.valueOf(statReceived.get()));
		stats.put("queued", Long.valueOf(statQueued.get()));
		stats.put("direct", Long.valueOf(statDirect.get()));
		stats.put("success", Long.valueOf(statSuccess.get()));
		stats.put("failed", Long.valueOf(statFailed.get()));
		stats.put("retry", Long.valueOf(statRetry.get()));
		stats.put("dropped", Long.valueOf(statDropped.get()));

		stats.put("queueSize", Integer.valueOf(dataQueue.size()));
		stats.put("queueCapacity", Integer.valueOf(QUEUE_CAPACITY));
		stats.put("queueUsage", formatPercent(getQueueUsage()) + "%");
		stats.put("peakQueueSize", Long.valueOf(peakQueueSize.get()));

		if (workers != null) {
			stats.put("activeThreads", Integer.valueOf(workers.getActiveCount()));
			stats.put("poolSize", Integer.valueOf(workers.getPoolSize()));
		}

		stats.put("sessionActive", Integer.valueOf(sessionActive.get()));
		stats.put("circuitOpen", Boolean.valueOf(circuitOpen.get()));
		stats.put("healthy", Boolean.valueOf(isHealthy()));

		return stats;
	}

	// ==================== 工具方法 ====================

	private void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private String formatPercent(double value) {
		return String.format("%.1f", Double.valueOf(value * 100));
	}

	private String formatTimestamp(long time) {
		return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(time));
	}

	private String truncate(String s, int maxLen) {
		if (s == null) {
			return "";
		}
		return s.length() > maxLen ? s.substring(0, maxLen) + "..." : s;
	}

	// ==================== 关闭 ====================

	@Override
	public void destroy() throws Exception {
		if (shutdown.getAndSet(true)) {
			return;
		}

		log.info("============================================================");
		log.info("AsyncDataProvider 关闭中...");
		log.info("============================================================");

		paused.set(true);

		// 停止调度
		if (scheduler != null) {
			scheduler.shutdown();
			try {
				scheduler.awaitTermination(15, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				scheduler.shutdownNow();
			}
		}

		// 等待当前任务
		int maxWait = 30;
		while (currentProcessingBatches.get() > 0 && maxWait-- > 0) {
			sleep(1000);
		}

		// 处理剩余
		int remaining = dataQueue.size();
		if (remaining > 0) {
			log.info("处理剩余: {}条", Integer.valueOf(remaining));
			while (!dataQueue.isEmpty()) {
				List<T> batch = new ArrayList<T>(BATCH_SIZE);
				dataQueue.drainTo(batch, BATCH_SIZE);
				if (!batch.isEmpty()) {
					processBatchWithRetry(batch);
				}
			}
		}

		// 关闭线程池
		if (workers != null) {
			workers.shutdown();
			try {
				if (!workers.awaitTermination(120, TimeUnit.SECONDS)) {
					workers.shutdownNow();
				}
			} catch (InterruptedException e) {
				workers.shutdownNow();
			}
		}

		// 保存失败数据
		if (!failedQueue.isEmpty()) {
			List<FailedRecord<T>> records = new ArrayList<FailedRecord<T>>();
			failedQueue.drainTo(records);
			if (!records.isEmpty()) {
				saveFailedToFile(records);
			}
		}

		// 清理Session
		for (SessionInfo info : activeSessions.values()) {
			try {
				if (info.session != null && info.session.isOpen()) {
					info.session.close();
				}
			} catch (Exception e) {
				// ignore
			}
		}
		activeSessions.clear();

		log.info("统计: " + getStatistics());
		log.info("============================================================");
		log.info("AsyncDataProvider 已关闭");
		log.info("============================================================");
	}

	// ==================== 内部类 ====================

	private static class SessionInfo {
		final Session session;
		final String thread;
		final long openTime;

		SessionInfo(Session session, String thread, long openTime) {
			this.session = session;
			this.thread = thread;
			this.openTime = openTime;
		}
	}

	private static class BatchResult {
		int success;

		BatchResult(int total) {
		}
	}

	private static class FailedRecord<T> {
		final T data;
		final String reason;
		final long time;

		FailedRecord(T data, String reason, long time) {
			this.data = data;
			this.reason = reason;
			this.time = time;
		}
	}
}