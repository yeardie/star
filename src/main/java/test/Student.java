package test;

import lombok.Data;

/**
 * @Description：
 * 
 * @Author：Bing
 * @Date：2022年1月19日 上午11:35:02
 */
@Data
public class Student {

	@MatchFile(value = "id1")
	private String id;
	@MatchFile(value = "name1")
	private String name;

}
