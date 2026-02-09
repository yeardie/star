package docker;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;

/**
 * 镜像源测试
 */
public class T {
    public static void main(String[] args) {
        String s = "{ \r\n" + "  \"builder\": {\r\n" + "    \"gc\": {\r\n"
            + "      \"defaultKeepStorage\": \"1GB\",\r\n" + "      \"enabled\": true\r\n" + "    }\r\n" + "  },\r\n"
            + "  \"experimental\": false,\r\n" + "  \"registry-mirrors\" : \r\n" + "  [ \r\n"
            + "    \"https://mirrors.ustc.edu.cn\",\r\n" + "    \"http://mirror.azure.cn\",\r\n"
            + "    \"https://hub.docker.com/\",\r\n" + "    \"https://docker.yomansunter.com\",\r\n"
            + "    \"https://docker-0.unsee.tech\",\r\n" + "    \"https://docker.1ms.run\",\r\n"
            + "    \"https://image.cloudlayer.icu\",\r\n" + "    \"https://docker.xiaogenban1993.com\",\r\n"
            + "    \"https://docker.melikeme.cn\",\r\n" + "    \"https://docker.xuanyuan.me\",\r\n"
            + "    \"https://dockertest.jsdelivr.fyi\",\r\n" + "    \"https://lispy.org\",\r\n"
            + "    \"https://docker.sunzishaokao.com\",\r\n" + "    \"https://dockerhub.timeweb.cloud\",\r\n"
            + "    \"https://huecker.io\",\r\n" + "    \"https://docker.m.daocloud.io\"\r\n" + "  ] \r\n" + "}";

        List<String> urls = new ArrayList<>();
        JSONArray jsonArray = JSONUtil.parseObj(s).getJSONArray("registry-mirrors");
        for (Object obj : jsonArray) {
            urls.add(obj.toString());
        }

        List<UrlResponseTime> responseTimes = new ArrayList<>();

        for (String url : urls) {
            long responseTime = getResponseTime(url);
            responseTimes.add(new UrlResponseTime(url, responseTime));
        }

        // 按响应时间排序
        Collections.sort(responseTimes, Comparator.comparingLong(rt -> rt.responseTime));

        // 输出结果
        System.out.println("URL响应时间排序:");
        for (UrlResponseTime rt : responseTimes) {
            System.out.println("\"" + rt.url + "\",");
        }
    }

    private static long getResponseTime(String urlString) {
        long startTime = System.currentTimeMillis();
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection = (HttpURLConnection)url.openConnection();
            connection.setRequestMethod("GET");
            connection.connect();
            connection.getResponseCode(); // 强制连接以获取响应时间
        } catch (IOException e) {
            System.err.println("\"" + urlString + "\",");
        }
        return System.currentTimeMillis() - startTime;
    }

}

class UrlResponseTime {
    String url;
    long responseTime; // 响应时间，单位毫秒

    UrlResponseTime(String url, long responseTime) {
        this.url = url;
        this.responseTime = responseTime;
    }
}
