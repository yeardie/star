package thread;

import java.util.concurrent.CyclicBarrier;

/**
 * @Author：Bing
 * @Date：2021年8月10日 下午3:36:50
 *
 * @Description：CyclicBarrier 是 Java
 *                            中的一个同步辅助类，用于控制多个线程在某个屏障处等待，直到所有线程都到达屏障位置后才能继续执行
 */
public class CyclicBarrierTest {

	static CyclicBarrier c = new CyclicBarrier(2);

	public static void main(String[] args) {
		new Thread(new Runnable() {
			@Override
			public void run() {
				try {
					c.await();
				} catch (Exception e) {
				}
				System.out.println(1);
			}
		}).start();
		try {
			c.await();
		} catch (Exception e) {
		}
		System.out.println(2);
	}

}
