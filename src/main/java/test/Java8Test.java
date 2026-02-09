package test;

import java.util.Date;
import java.util.Random;

/**
 * @Description： http://172.16.10.103:36534/
 * 
 * @Author：Bing
 * @Date：2021年2月20日 下午2:21:42
 */
public class Java8Test {

    public static void main(String[] args) {
        Date d1 = new Date(1762066603000L);
        Date d2 = new Date(1762066723166L);

        System.out.println(d1);
        System.out.println(d2);
    }

    private static final String[] surnames =
        {"赵", "钱", "孙", "李", "周", "吴", "郑", "王", "冯", "陈", "褚", "卫", "蒋", "沈", "韩", "杨"
        // 可根据需求扩展更多姓氏
        };

    private static final String[] names =
        {"伟", "芳", "娜", "敏", "静", "丽", "强", "磊", "洋", "艳", "军", "杰", "娟", "涛", "明", "超"
        // 可根据需求扩展更多常用名字字
        };

    // 随机生成姓名，组合姓和1-2个名
    public static String generateName() {
        Random random = new Random();
        String surname = surnames[random.nextInt(surnames.length)];
        int nameLength = random.nextBoolean() ? 1 : 2;

        StringBuilder givenName = new StringBuilder();
        for (int i = 0; i < nameLength; i++) {
            givenName.append(names[random.nextInt(names.length)]);
        }
        return surname + givenName.toString();
    }

    // 随机生成身份证号
    // 结构：6位地址码 + 8位出生日期 + 3位顺序码 + 1位校验码
    public static String generateIDCard() {
        Random random = new Random();

        // 1. 地址码（前6位）- 这里选一个固定或随机模拟地址码
        // 例如：110000（北京市）
        String addressCode = "110000";

        // 2. 出生日期（格式YYYYMMDD）
        int year = random.nextInt(2024 - 1950 + 1) + 1950; // 1950-2024年
        int month = random.nextInt(12) + 1;
        int day;

        // 根据月份简单判断天数，未考虑闰年完全准确，只做普通情况
        switch (month) {
            case 2:
                day = random.nextInt(28) + 1;
                break;
            case 4:
            case 6:
            case 9:
            case 11:
                day = random.nextInt(30) + 1;
                break;
            default:
                day = random.nextInt(31) + 1;
        }

        String birthDate = String.format("%04d%02d%02d", year, month, day);

        // 3. 顺序码（3位，随机数字）
        int seq = random.nextInt(999) + 1;
        String seqCode = String.format("%03d", seq);

        // 17位号码组合
        String pre17 = addressCode + birthDate + seqCode;

        // 4. 计算校验码
        char checkCode = calculateCheckCode(pre17);

        return pre17 + checkCode;
    }

    // 计算身份证校验码
    // 参考国家标准GB11643-1999
    private static char calculateCheckCode(String id17) {
        if (id17 == null || id17.length() != 17) {
            throw new IllegalArgumentException("身份证前17位长度必须为17位");
        }

        int[] weights = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
        char[] validateCodes = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};

        int sum = 0;
        for (int i = 0; i < 17; i++) {
            int digit = id17.charAt(i) - '0';
            sum += digit * weights[i];
        }
        int mod = sum % 11;
        return validateCodes[mod];
    }

}
