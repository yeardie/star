package job;

import java.util.Date;

/**
 * @Author：Bing
 * @Date：2021年7月21日 下午5:37:41
 *
 * @Description：
 */
public class Entity {

	private Date start;

	public Date getStart() {
		return start;
	}

	public void setStart(Date start) {
		this.start = start;
	}

	public Entity(Date start) {
		this.start = start;
	}

	@Override
	public String toString() {
		return "Entity [start=" + start + "]";
	}

}
