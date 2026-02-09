package thread;

import java.util.concurrent.Exchanger;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * @Author：Bing
 * @Date：2021年8月9日 下午4:42:44
 *
 * @Description：
 */
public class ExchangerTest {
	private static final Exchanger<String> exgr = new Exchanger<String>();

	ThreadPoolExecutor poolExecutor = new ThreadPoolExecutor(0, 0, 0, null, null);

	private static ExecutorService threadPool = Executors.newFixedThreadPool(2);

	public static void main(String[] args) {
		threadPool.execute(new Runnable() {
			@Override
			public void run() {
				try {
					String A = "银行流水A";// A录入银行流水数据
					exgr.exchange(A);
				} catch (InterruptedException e) {
				}
			}
		});

		threadPool.execute(new Runnable() {
			@Override
			public void run() {
				try {
					String B = "银行流水B";// B录入银行流水数据
					String A = exgr.exchange("B");
					System.out.println("A和B数据是否一致：" + A.equals(B) + ",A录入的是：" + A + ",B录入是：" + B);
				} catch (InterruptedException e) {

				}

			}

		});
		threadPool.shutdown();

	}

}
