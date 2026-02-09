package job;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.quartz.SchedulerException;

/**
 * @Description：
 * 
 * @Author：Bing
 * @Date：2021年9月2日 上午11:14:19
 */
public class Java8Job {
	public static void main(String[] args) throws SchedulerException {
		ScheduledThreadPoolExecutor executor = (ScheduledThreadPoolExecutor) Executors.newScheduledThreadPool(10);
		executor.scheduleAtFixedRate(() -> {
			System.out.println("123");
		}, 0, 10, TimeUnit.SECONDS);
	}
}
