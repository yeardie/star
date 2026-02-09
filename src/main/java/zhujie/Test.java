package zhujie;

import java.lang.reflect.Field;

import cn.hutool.core.annotation.AnnotationUtil;
import cn.hutool.core.util.ReflectUtil;

/**
 * @Description：
 * 
 * @param <T>
 * @Author：Bing
 * @Date：2021年12月15日 上午11:25:15
 */
public class Test<T> {
	public static void main(String[] args) throws Exception {
		for (int i = 0; i < 10; i++) {
			A a = new A();
			Object excelA = excelA(a.getClass());
			System.out.println(excelA);

		}

	}

	@SuppressWarnings("unchecked")
	public static Object excelA(Class clazz) throws Exception {
		Field[] fields = ReflectUtil.getFields(clazz);
		Object newInstance = ReflectUtil.newInstance(clazz);
		for (Field field : fields) {
			Object annotationValue = AnnotationUtil.getAnnotationValue(field, Excel.class, "seqno");
			Integer fieldValue = ExcelCharUtil.getValueByName((String) annotationValue);
			ReflectUtil.setFieldValue(newInstance, field, fieldValue);
		}
		return newInstance;

	}

}
