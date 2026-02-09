package job;

/**
 * @Author：Bing
 * @Date：2021年7月22日 上午9:25:02
 *
 * @Description：
 */
public enum Testenum {
	CN_MIN(1), CN_MAX(6);

	private Integer value;

	Testenum(final Integer value) {
		this.value = value;
	}

	public Integer getValue() {
		return value;
	}

}
