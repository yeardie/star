package job;

/**
 * @Description：
 * 
 * @Author：Bing
 * @Date：2021年1月22日 下午4:42:24
 */
public class Test implements TestJob {

	@Job
	public void run1() {
		System.out.println("run1。。。执行了");
	}

	public void run2() {
		System.out.println("run2。。。执行了");
	}

	@Override
	public void run() {
		System.out.println("run。。。执行了");
	}

}
