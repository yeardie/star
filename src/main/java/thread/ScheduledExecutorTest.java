package thread;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import cn.hutool.core.date.DateUtil;

/**
 * @Description：
 * 
 * @Author：Bing
 * @Date：2021年1月5日 上午9:22:29
 */

public class ScheduledExecutorTest {

	private ScheduledExecutorService scheduExec;

	public long start;

	ScheduledExecutorTest() {
		// 串行线程
		this.scheduExec = Executors.newScheduledThreadPool(2);
		this.start = System.currentTimeMillis();
	}

	public void timerOne() {
		scheduExec.schedule(new Runnable() {
			@Override
			public void run() {
				throw new RuntimeException();
			}
		}, 1000, TimeUnit.MILLISECONDS);
	}

	public void timerTwo(final String s, final Long a) {
		scheduExec.scheduleAtFixedRate(() -> {
			try {
				System.out.println(s + "-" + DateUtil.format(new Date(), "yyyy-MM-dd"));
				Thread.sleep(a);
			} catch (InterruptedException e) {
				e.printStackTrace();
			}

		}, 2000, 500, TimeUnit.MILLISECONDS);
//		scheduExec.scheduleAtFixedRate(new Runnable() {
//			@Override
//			public void run() {
//				System.out.println(s + "-" + DateUtil.format(new Date(), "yyyy-MM-dd"));
//				try {
//					Thread.sleep(a);
//				} catch (InterruptedException e) {
//					e.printStackTrace();
//				}
//			}
//		}, 2000, 500, TimeUnit.MILLISECONDS);
	}

	public static void main(String[] args) {
		ScheduledExecutorTest test = new ScheduledExecutorTest();
		ScheduledExecutorTest test1 = new ScheduledExecutorTest();
		// test.timerTwo("A", 4000L);
		// test1.timerTwo("B", 300L);
		System.out.println(getCronToDate("0/3 * * * * ? "));

	}

	/**
	 * cron表达式转为日期
	 * 
	 * @param cron
	 * @return
	 */
	public static Date getCronToDate(String cron) {
		String dateFormat = "ss mm HH dd MM ? yyyy";
		SimpleDateFormat sdf = new SimpleDateFormat(dateFormat);
		Date date = null;
		try {
			date = sdf.parse(cron);
		} catch (ParseException e) {
			return null;
		}
		return date;
	}

}
