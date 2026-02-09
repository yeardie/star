package test;

import us.codecraft.webmagic.Page;
import us.codecraft.webmagic.Site;
import us.codecraft.webmagic.Spider;
import us.codecraft.webmagic.pipeline.ConsolePipeline;
import us.codecraft.webmagic.processor.PageProcessor;

/**
 *
 * @Author zhengyingjun
 * @Description ：demo启动类
 * 说明：例子来源于webmagic官方
 * @Date 2019/4/16 21:39
 **/

/**
 * 爬虫 需要实现pageprocessor接口
 *
 */
public class Start implements PageProcessor {

	// 设置时间以及线程
	private Site site = Site.me().setRetryTimes(3).setSleepTime(100);

	public static void main(String[] args) {
		Spider.create(new Start()).addPipeline(new ConsolePipeline()).addUrl("http://www.cnblogs.com/justcooooode/")
				.run();
	}

	@Override
	public Site getSite() {
		return site;
	}

	@Override
	public void process(Page page) {
		if (!page.getUrl().regex("http://www.cnblogs.com/[a-z 0-9 -]+/p/[0-9]{7}.html").match()) {
			page.addTargetRequests(
					page.getHtml().xpath("//*[@id=\"mainContent\"]/div/div/div[@class=\"postTitle\"]/a/@href").all());
		} else {
			page.putField(page.getHtml().xpath("//*[@id=\"cb_post_title_url\"]/text()").toString(),
					page.getHtml().xpath("//*[@id=\"cb_post_title_url\"]/@href").toString());
		}
	}

}
