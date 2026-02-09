package test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * 压缩指定项目为War包
 */
public class WarPackager {
    public static void main(String[] args) {
        // Tomcat webapps路径
        String webappsPath = "E:\\Tomcat\\Eclipse\\tomcat-9.0.14-x64-上海\\wtpwebapps";
        // 要压缩的项目名称
        String projectName = "hope-sledge";
        // 生成的war文件名
        String warFileName = projectName + ".war";
        // cmd命令执行字符串，先切换目录，再执行jar命令
        String command = String.format("cmd /c cd /d %s && jar -cvf %s %s", webappsPath, warFileName, projectName);
        try {
            Process process = Runtime.getRuntime().exec(command);
            // 读取命令执行的输出，使用UTF-8编码
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), "UTF-8"));
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println(line);
            }
            int exitCode = process.waitFor();
            if (exitCode == 0) {
                System.out.println("war包生成成功!");
            } else {
                System.out.println("war包生成失败，错误码：" + exitCode);
            }
        } catch (IOException | InterruptedException e) {
            e.printStackTrace();
        }
    }
}
