package job;

import java.lang.reflect.Method;
import java.util.LinkedList;

/**
 * @Description：
 * 
 * @Author：Bing
 * @Date：2021年2月1日 下午3:10:39
 */
public class JobMethod {

	public LinkedList<Method> parseMethod(Class<?> clazz) throws Exception {
		LinkedList<Method> list = new LinkedList<Method>();
		for (Method method : clazz.getDeclaredMethods()) {
			boolean b = method.isAnnotationPresent(Job.class);
			if (b) {
				list.add(method);
			}
		}
		return list;
	}

	public void run() throws Exception {
		Method[] methods = Test.class.getDeclaredMethods();
		for (Method method : methods) {
			if ("run".equals(method.getName())) {
				method.invoke(Test.class.newInstance(), null);
			}
		}
	}
}
