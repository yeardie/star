package excel;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.util.CollectionUtils;

import com.creatsoft.sun.common.lang.DateUtils;

import cn.hutool.core.io.FileUtil;
import cn.hutool.poi.excel.ExcelReader;
import cn.hutool.poi.excel.ExcelUtil;
import lombok.Data;

public class 循环水预警判断测试 {
    public static void main(String[] args) {
        ExcelReader reader = ExcelUtil.getReader(FileUtil.file("F://XHSFT004.xlsx"));
        List<LeakMonitoringWarn> readAll = reader.readAll(LeakMonitoringWarn.class);
        checkwarn(readAll);
    }

    public static void checkwarn(List<LeakMonitoringWarn> leaks) {
        CirculateWaterPoint waterPoint = new CirculateWaterPoint();
        Map<String, Double> cacheMap = new HashMap<String, Double>();
        // 获取预判测点取数个数
        Integer serieswarn = null != waterPoint.getSeriesnum() ? waterPoint.getSeriesnum()
            : WaterNumEnum.POINT_SERIESNUM_WARN.getValue();
        // 获取Cn测点取数个数
        Integer seriesrate =
            null != waterPoint.getSeriesnum() ? waterPoint.getSeriesnum() : WaterNumEnum.POINT_SERIESNUM.getValue();
        // cn限定最小值和最大值
        Double cnmin = null != waterPoint.getCnmin() ? waterPoint.getCnmin() : WaterNumEnum.CN_MIN.getValue();
        Double cnmax = null != waterPoint.getCnmax() ? waterPoint.getCnmax() : WaterNumEnum.CN_MAX.getValue();
        // 获取三级报警预警值
        Double levelno =
            null != waterPoint.getLevelno() ? waterPoint.getLevelno() : WaterNumEnum.POINT_LEVELNO.getValue();

        if (!CollectionUtils.isEmpty(leaks)) {
            int mark = 0;// 记录最早点标识
            List<LeakMonitoringWarn> leakMonitoringWarnList = new ArrayList<>();
            for (int j = 0; j < leaks.size(); j++) {
                // 获取当前点
                LeakMonitoringWarn monitoring = leaks.get(j);
                if (j + serieswarn <= leaks.size()) {
                    // 只计算已经算过平均值的数据
                    if (WaterNumEnum.CALCULATE_ONE.getValue() == monitoring.getIsleak()) {
                        // 时间判断
                        List<LeakMonitoringWarn> warnDate = new ArrayList<>();
                        List<LeakMonitoringWarn> warnDeepvalue = new ArrayList<>();
                        if (j > 0 && j + seriesrate < leaks.size()) {
                            warnDate = leaks.subList(j - 1, j + seriesrate);
                        }
                        if (j > 0 && j + 11 < leaks.size()) {
                            warnDeepvalue = leaks.subList(j - 1, j + 11);
                        }

                        // 判断三级报警
                        if (null != cacheMap.get(monitoring.getHardcode())) {
                            Double cacheData = cacheMap.get(monitoring.getHardcode());
                            // 已经超标，且ppm大于最大预警值
                            if ("1".equals(monitoring.getPipetype()) && (monitoring.getPpm() - cacheData) > levelno) {
                                // saveWarn(waterPoint, monitoring, "2");
                                System.out.println("2级超标");
                                cacheMap.remove(monitoring.getHardcode());
                            }
                        }

                        // 按照时间段获取前10个测点记录的判断个数
                        List<LeakMonitoringWarn> monitorings = leaks.subList(j, j + serieswarn);
                        if (isValid(monitorings, waterPoint, cnmin, cnmax) && verifyDate(warnDate)
                            && verifyDeepvalue(warnDeepvalue)) {
                            // 符合条件
                            addLeakWarn(leakMonitoringWarnList, monitoring, WaterNumEnum.CALCULATE_THREE.getValue());
                            // 符合条件且判断最后一个浓度是否大于5，则保存短信信息
                            LeakMonitoringWarn warnm = monitorings.get(monitorings.size() - 1);
                            if (warnm.getDeepvalue() > 5) {
                                System.out.println("5级短信。。。");
                            }
                            // 符合条件,修改上一个时间点数据标记
                            if (j > 0 && 1 == mark) {
                                addLeakWarn(leakMonitoringWarnList, leaks.get(j),
                                    WaterNumEnum.CALCULATE_FOUR.getValue());
                                // 保存泄露前数据信息
                                addLeakWarn(leakMonitoringWarnList, leaks.get(j - 1),
                                    WaterNumEnum.CALCULATE_FIVE.getValue());
                                if (null == cacheMap.get(monitoring.getHardcode())) {
                                    // 存入缓存中获取三级判断值
                                    cacheMap.put(monitoring.getHardcode(), monitoring.getDeepvalue());
                                }
                                mark = 0;
                                // 保存短信信息
                                System.out.println("0级短信。。。");
                            }
                        } else {
                            // 不符合条件
                            addLeakWarn(leakMonitoringWarnList, monitoring, WaterNumEnum.CALCULATE_TWO.getValue());
                            mark = 1;
                        }
                    }
                }
            }
        }
    }

    private static void addLeakWarn(List<LeakMonitoringWarn> warnList, LeakMonitoringWarn warn, Integer i) {
        System.out.println(
            "测点标识：" + warn.getHardcode() + "，时间：" + DateUtils.formatDateTime(warn.getRecordtime()) + "。预警级别：" + i);
    }

    // 校验值是否大于0
    private static boolean verifyDeepvalue(List<LeakMonitoringWarn> list) {
        boolean b = false;
        for (LeakMonitoringWarn warn : list) {
            if (warn.getDeepvalue() < 0) {
                return b;
            } else {
                b = true;
            }
        }
        return b;
    }

    // 校验Cn时间是否连续性
    private static boolean verifyDate(List<LeakMonitoringWarn> list) {
        boolean b = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getDeepvalue() > 0) {
                if (i + 1 < list.size()) {
                    Date startDate = list.get(i).getRecordtime();
                    Date endDate = list.get(i + 1).getRecordtime();
                    if (null != startDate && null != endDate) {
                        // 排除秒的影响
                        long d1 = DateUtils.addMinutes(startDate, 2).getTime();
                        long d2 = endDate.getTime();
                        // 时间正序，减去两分钟。如3:09、3:10、3:15。时间不连续，中间差值已经超过两分钟
                        if (d2 <= d1) {
                            b = true;
                        } else {
                            return false;
                        }
                    }
                }
            }
        }
        return b;
    }

    /*校验数据
     * 条件1：连续10个大于可调倍数平均值
     * 条件2：连续10个集合内，按时间正序。最后一个大于第一个。(Cn+9  - Cn-1)>0
     * 条件3：cn<=1，则 deepavg>50%、1<cn<6，则deepavg>20%、cn>=6，则deepavg>11%
     * */
    private static Boolean isValid(List<LeakMonitoringWarn> monitorings, CirculateWaterPoint waterPoint, Double cnmin,
        Double cnmax) {
        // 浓度判断条件
        Boolean b = false;
        // 先时间是否符合，再判断速率是否符合
        if (rateValid(monitorings)) {
            // 判断当前点是否符合条件，则判断最后一个点的浓度是否符合条件
            LeakMonitoringWarn w = monitorings.get(0);
            if (WaterNumEnum.CALCULATE_ONE.getValue() == w.getIsleak()) {
                if (null != w.getDeepavg() && w.getCn9() > w.getCn()) {
                    // Cn固定值+1判断
                    Double percent = 0D;
                    if (w.getDeepvalue() + 1 > cnmin && w.getDeepvalue() + 1 < cnmax) {
                        if (null == waterPoint.getPercentagegt1lt6() || 0 == waterPoint.getPercentagegt1lt6()) {
                            percent = WaterNumEnum.CN_GT1_LT6.getValueDou();
                        } else {
                            percent = waterPoint.getPercentagegt1lt6();
                        }
                        if (w.getDeepavg() * 100 > percent) {
                            b = true;
                        }
                    } else if (w.getDeepvalue() + 1 >= cnmax) {
                        if (null == waterPoint.getPercentagegt6() || 0 == waterPoint.getPercentagegt6()) {
                            percent = WaterNumEnum.CN_GE6.getValueDou();
                        } else {
                            percent = waterPoint.getPercentagegt6();
                        }
                        if (w.getDeepavg() * 100 > percent) {
                            b = true;
                        }
                    } else if (w.getDeepvalue() <= cnmin) {
                        if (null == waterPoint.getPercentagelt1() || 0 == waterPoint.getPercentagelt1()) {
                            percent = WaterNumEnum.CN_LT1.getValueDou();
                        } else {
                            percent = waterPoint.getPercentagelt1();
                        }
                        if (w.getDeepavg() * 100 > percent) {
                            b = true;
                        }
                    } else {
                        return false;
                    }
                }
            }
        }
        return b;
    }

    private static Boolean rateValid(List<LeakMonitoringWarn> monitorings) {
        Boolean b = false;
        for (LeakMonitoringWarn warn : monitorings) {
            if (1 == warn.getIsleak()) {
                // 先判断速率是否符合
                if (warn.getRatevalue() > warn.getRateavg()) {
                    b = true;
                } else {
                    return false;
                }
            }
        }
        return b;
    }
}

@Data
class CirculateWaterPoint {
    private String hardcode;// 测点标识
    private Integer ratenum;// 计算速率取测点个数
    private Integer multiple;// 可调平均值倍数,默认5倍
    private Integer seriesnum;// 预判泄露可调个数,默认10个
    private Double percentage;
    private Double percentagegt6 = 11D;// 大于6 可调百分数,默认50%
    private Double percentagegt1lt6 = 20D;// 大于 1小于6
    private Double percentagelt1 = 45D;// 小于1
    private Integer isamend = 0;// 0--默认修正,1--不修正
    private Double levelno;// 可调级别报警
    private Double amend; // 修正系数
    private Date amenddate;// 修正时间
    private Double cnmin;// cn限定最小值
    private Double cnmax;// cn限定最大值
}

@Data
class LeakMonitoringWarn {
    private String id;
    private String hardcode;// 测点标识
    private Date recordtime;// 记录时间
    private Double ratevalue;// 速率值

    private Double deepvalue;// 浓度值
    private Double rateavg;// 速率平均值
    private Double deepavg;// 计算浓度值

    private String waterplant; // 水场
    private String pipetype; // 上水--0，回水--1 总管/支管

    private Integer isleak = 0;// 0-未计算,1--计算过平均值,2--预判未泄露,3--预判泄露，4--修正前标识数据，5-修正后标识数据，6-修正
    private Double correcteddata;// 修正后显示数据
    private Double cn;//
    private Date cndate;
    private Double cn9;
    private Date cn9date;

    private Double ppm;// ppm
    private Double pn;// pn值
    private String unifyplant;// 统一水厂标识

}

enum WaterNumEnum {

    /**
     * 已计算平均值
     */
    CALCULATE_ONE(1),
    /**
     * 预判泄露
     */
    CALCULATE_TWO(2),
    /**
     * "符合泄露"
     */
    CALCULATE_THREE(3),
    /**
     * 开始泄露标记
     */
    CALCULATE_FOUR(4),
    /**
     * 泄露之前的点位数据
     */
    CALCULATE_FIVE(5),
    /**
     * "修正数据"
     */
    CALCULATE_SIX(6),
    /**
     * "浓度值Cn平均值测点取数个数"
     */
    POINT_SERIESNUM(10),
    /**
     * "速率Cn预警测点取数"
     */
    POINT_SERIESNUM_WARN(8),
    /**
     * "测点倍数平均值"
     */
    POINT_MULTIPLE(5),
    /**
     * "三级报警预警值"
     */
    POINT_LEVELNO(20),
    /**
     * 最小二乘法速率 -计算测点速率个数
     */
    POINT_RATENUM(6),
    /**
     * 平均值计算取点个数
     */
    GET_POINT_NUM(300),
    /**
     * 忽略计算点个数
     */
    IGNORE_POINT_NUM(50),
    /**
     * cn限定最小值
     */
    CN_MIN(1),
    /**
     * cn限定最大值
     */
    CN_MAX(6),
    /**
     * Cn>=6
     */
    CN_GE6(11),
    /**
     * Cn<=1
     */
    CN_LT1(45),
    /**
     * 1<Cn<6
     */
    CN_GT1_LT6(19),

    /**
     * 第一个job运行标识
     */
    JOB_ONE(1),

    /**
     * 第二个job运行标识
     */
    JOB_TWO(2),

    /**
     * 第三个个job运行标识
     */
    JOB_THREE(3);

    private final int value;

    WaterNumEnum(int value) {
        this.value = value;
    }

    public final int getValue() {
        return value;
    }

    public final String getValueStr() {
        return String.valueOf(value);
    }

    public final Double getValueDou() {
        return Double.valueOf(value);
    }

}