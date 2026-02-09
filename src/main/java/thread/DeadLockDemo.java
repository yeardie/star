package thread;

/**
 * @Description：
 * 
 * @Author：Bing
 * @Date：2021年2月23日 下午4:29:02
 */
public class DeadLockDemo {
	private static Object source1 = new Object();
	private static Object source2 = new Object();

	public static void main(String[] args) {
		new Thread(() -> {
			synchronized (source1) {
				System.out.println(Thread.currentThread() + "get resource1");
				try {
					Thread.sleep(1000);
				} catch (InterruptedException e) {
					e.printStackTrace();
				}
				System.out.println(Thread.currentThread() + "waiting get resource2");
				synchronized (source2) {
					System.out.println(Thread.currentThread() + "get resource2");
				}
			}
		}, "线程1").start();
	}
}
