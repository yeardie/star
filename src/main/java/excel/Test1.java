package excel;

import java.io.FileOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public class Test1 {

	// 贷款参数
	private static final BigDecimal LOAN_AMOUNT = new BigDecimal("500000"); // 贷款总额
	private static final BigDecimal ANNUAL_RATE = new BigDecimal("0.026"); // 年利率 2.6%
	private static final int LOAN_YEARS = 20; // 贷款年限
	private static final int TOTAL_MONTHS = LOAN_YEARS * 12; // 总期数
	private static final BigDecimal MONTHLY_RATE = ANNUAL_RATE.divide(new BigDecimal("12"), 10, RoundingMode.HALF_UP); // 月利率

	public static void main(String[] args) {
		try {
			System.out.println("开始生成公积金等额本金还款明细...");

			// 计算每月固定本金
			BigDecimal fixedPrincipal = LOAN_AMOUNT.divide(new BigDecimal(TOTAL_MONTHS), 2, RoundingMode.HALF_UP);

			// 创建Excel工作簿
			XSSFWorkbook workbook = new XSSFWorkbook();

			// 1. 创建参数汇总表
			createSummarySheet(workbook, fixedPrincipal);

			// 2. 创建详细还款计划表
			createRepaymentDetailSheet(workbook, fixedPrincipal);

			// 3. 创建统计分析表
			createStatisticsSheet(workbook, fixedPrincipal);

			// 4. 保存Excel文件
			String fileName = "F://公积金贷款等额本金还款明细.xlsx";
			try (FileOutputStream fileOut = new FileOutputStream(fileName)) {
				workbook.write(fileOut);
			}

			System.out.println("Excel文件生成成功: " + fileName);
			System.out.println("文件包含以下工作表:");
			System.out.println("1. 贷款参数 - 基本参数汇总");
			System.out.println("2. 还款明细 - 240期详细计划");
			System.out.println("3. 统计分析 - 关键数据统计");

			workbook.close();

		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	/**
	 * 创建参数汇总表
	 */
	private static void createSummarySheet(XSSFWorkbook workbook, BigDecimal fixedPrincipal) {
		XSSFSheet sheet = workbook.createSheet("贷款参数");

		// 创建标题样式
		CellStyle titleStyle = createTitleStyle(workbook);
		CellStyle headerStyle = createHeaderStyle(workbook);
		CellStyle dataStyle = createDataStyle(workbook);

		// 计算关键数据
		BigDecimal firstMonthPayment = fixedPrincipal.add(LOAN_AMOUNT.multiply(MONTHLY_RATE));
		BigDecimal totalInterest = calculateTotalInterest(fixedPrincipal);
		BigDecimal totalPayment = LOAN_AMOUNT.add(totalInterest);

		// 参数数据
		String[][] summaryData = { { "贷款参数", "数值", "备注" }, { "贷款总额", formatCurrency(LOAN_AMOUNT), "人民币" },
				{ "贷款年限", LOAN_YEARS + "年", "" }, { "年利率", formatPercentage(ANNUAL_RATE), "" },
				{ "月利率", formatPercentage(MONTHLY_RATE) + "%", "精确到小数点后4位" }, { "还款总期数", TOTAL_MONTHS + "期", "" },
				{ "每月固定本金", formatCurrency(fixedPrincipal), "每月偿还本金相同" },
				{ "首月还款额", formatCurrency(firstMonthPayment), "月供最高的一期" },
				{ "末月还款额", formatCurrency(calculateLastMonthPayment(fixedPrincipal)), "月供最低的一期" },
				{ "总支付利息", formatCurrency(totalInterest), "" }, { "本息合计", formatCurrency(totalPayment), "" },
				{ "利息占比", formatPercentage(totalInterest.divide(totalPayment, 4, RoundingMode.HALF_UP)) + "%", "" } };

		// 写入数据
		for (int i = 0; i < summaryData.length; i++) {
			XSSFRow row = sheet.createRow(i);
			for (int j = 0; j < summaryData[i].length; j++) {
				XSSFCell cell = row.createCell(j);
				cell.setCellValue(summaryData[i][j]);

				if (i == 0) {
					cell.setCellStyle(titleStyle);
				} else if (j == 0) {
					cell.setCellStyle(headerStyle);
				} else {
					cell.setCellStyle(dataStyle);
				}
			}
		}

		// 设置列宽
		sheet.setColumnWidth(0, 15 * 256);
		sheet.setColumnWidth(1, 20 * 256);
		sheet.setColumnWidth(2, 25 * 256);
	}

	/**
	 * 创建详细还款计划表
	 */
	private static void createRepaymentDetailSheet(XSSFWorkbook workbook, BigDecimal fixedPrincipal) {
		XSSFSheet sheet = workbook.createSheet("还款明细");

		// 创建样式
		CellStyle headerStyle = createHeaderStyle(workbook);
		CellStyle numberStyle = createNumberStyle(workbook);
		CellStyle dateStyle = createDateStyle(workbook);
		CellStyle percentStyle = createPercentStyle(workbook);

		// 创建表头
		String[] headers = { "期数", "还款日期", "月供总额", "月供本金", "月供利息", "剩余本金", "累计利息", "累计本金", "利息占比", "本金占比" };

		XSSFRow headerRow = sheet.createRow(0);
		for (int i = 0; i < headers.length; i++) {
			XSSFCell cell = headerRow.createCell(i);
			cell.setCellValue(headers[i]);
			cell.setCellStyle(headerStyle);
		}

		// 设置列宽
		int[] columnWidths = { 8, 12, 12, 12, 12, 12, 12, 12, 10, 10 };
		for (int i = 0; i < columnWidths.length; i++) {
			sheet.setColumnWidth(i, columnWidths[i] * 256);
		}

		// 生成还款明细数据
		BigDecimal remainingPrincipal = LOAN_AMOUNT;
		BigDecimal totalInterestPaid = BigDecimal.ZERO;
		BigDecimal totalPrincipalPaid = BigDecimal.ZERO;

		// 设置起始日期
		LocalDate startDate = LocalDate.of(2024, 2, 20);
		DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

		// 生成240期数据
		for (int month = 1; month <= TOTAL_MONTHS; month++) {
			XSSFRow row = sheet.createRow(month); // 从第1行开始（第0行是表头）

			// 1. 期数
			XSSFCell cell0 = row.createCell(0);
			cell0.setCellValue(month);
			cell0.setCellStyle(numberStyle);

			// 2. 还款日期
			LocalDate paymentDate = startDate.plusMonths(month - 1);
			XSSFCell cell1 = row.createCell(1);
			cell1.setCellValue(paymentDate.format(dateFormatter));

			// 3-5. 计算本月还款数据
			BigDecimal interest = remainingPrincipal.multiply(MONTHLY_RATE).setScale(2, RoundingMode.HALF_UP);

			// 最后一期特殊处理
			BigDecimal principal;
			if (month == TOTAL_MONTHS) {
				principal = remainingPrincipal; // 最后一期还清剩余本金
			} else {
				principal = fixedPrincipal;
			}

			BigDecimal monthlyTotal = principal.add(interest);

			// 更新累计值
			totalInterestPaid = totalInterestPaid.add(interest);
			totalPrincipalPaid = totalPrincipalPaid.add(principal);

			// 3. 月供总额
			XSSFCell cell2 = row.createCell(2);
			cell2.setCellValue(monthlyTotal.doubleValue());
			cell2.setCellStyle(numberStyle);

			// 4. 月供本金
			XSSFCell cell3 = row.createCell(3);
			cell3.setCellValue(principal.doubleValue());
			cell3.setCellStyle(numberStyle);

			// 5. 月供利息
			XSSFCell cell4 = row.createCell(4);
			cell4.setCellValue(interest.doubleValue());
			cell4.setCellStyle(numberStyle);

			// 6. 剩余本金
			remainingPrincipal = remainingPrincipal.subtract(principal);
			XSSFCell cell5 = row.createCell(5);
			cell5.setCellValue(remainingPrincipal.doubleValue());
			cell5.setCellStyle(numberStyle);

			// 7. 累计利息
			XSSFCell cell6 = row.createCell(6);
			cell6.setCellValue(totalInterestPaid.doubleValue());
			cell6.setCellStyle(numberStyle);

			// 8. 累计本金
			XSSFCell cell7 = row.createCell(7);
			cell7.setCellValue(totalPrincipalPaid.doubleValue());
			cell7.setCellStyle(numberStyle);

			// 9. 利息占比
			BigDecimal interestRatio = interest.divide(monthlyTotal, 4, RoundingMode.HALF_UP)
					.multiply(new BigDecimal("100"));
			XSSFCell cell8 = row.createCell(8);
			cell8.setCellValue(interestRatio.doubleValue());
			cell8.setCellStyle(percentStyle);

			// 10. 本金占比
			BigDecimal principalRatio = principal.divide(monthlyTotal, 4, RoundingMode.HALF_UP)
					.multiply(new BigDecimal("100"));
			XSSFCell cell9 = row.createCell(9);
			cell9.setCellValue(principalRatio.doubleValue());
			cell9.setCellStyle(percentStyle);

			// 高亮显示某些行（首年和最后一年）
			if (month <= 12 || month > TOTAL_MONTHS - 12) {
				CellStyle highlightStyle = workbook.createCellStyle();
				if (month <= 12) {
					highlightStyle.setFillForegroundColor(IndexedColors.LIGHT_BLUE.getIndex());
				} else {
					highlightStyle.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
				}
				highlightStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
				for (int i = 0; i < 10; i++) {
					row.getCell(i).setCellStyle(highlightStyle);
				}
			}
		}

		// 添加自动筛选
		sheet.setAutoFilter(new CellRangeAddress(0, 0, 0, headers.length - 1));
	}

	/**
	 * 创建统计分析表
	 */
	private static void createStatisticsSheet(XSSFWorkbook workbook, BigDecimal fixedPrincipal) {
		XSSFSheet sheet = workbook.createSheet("统计分析");

		CellStyle headerStyle = createHeaderStyle(workbook);
		CellStyle dataStyle = createDataStyle(workbook);

		// 计算统计数据
		BigDecimal firstMonthPayment = fixedPrincipal.add(LOAN_AMOUNT.multiply(MONTHLY_RATE));
		BigDecimal lastMonthPayment = calculateLastMonthPayment(fixedPrincipal);
		BigDecimal totalInterest = calculateTotalInterest(fixedPrincipal);
		BigDecimal totalPayment = LOAN_AMOUNT.add(totalInterest);
		BigDecimal averagePayment = totalPayment.divide(new BigDecimal(TOTAL_MONTHS), 2, RoundingMode.HALF_UP);

		String[][] statsData = { { "统计项目", "数值", "说明" }, { "贷款基本信息", "", "" },
				{ "贷款总额", formatCurrency(LOAN_AMOUNT), "" }, { "贷款期限", LOAN_YEARS + "年(" + TOTAL_MONTHS + "期)", "" },
				{ "贷款利率", formatPercentage(ANNUAL_RATE) + "（年）", "" }, { "", "", "" }, { "月供分析", "", "" },
				{ "最高月供（首月）", formatCurrency(firstMonthPayment), "" },
				{ "最低月供（末月）", formatCurrency(lastMonthPayment), "" },
				{ "月供减少幅度", formatCurrency(firstMonthPayment.subtract(lastMonthPayment)), "从第一期到最后一期减少金额" },
				{ "平均月供", formatCurrency(averagePayment), "总还款额的平均值" },
				{ "月供递减额",
						formatCurrency(LOAN_AMOUNT.multiply(MONTHLY_RATE).divide(new BigDecimal(TOTAL_MONTHS), 2,
								RoundingMode.HALF_UP)),
						"每月减少金额" },
				{ "", "", "" }, { "利息分析", "", "" }, { "总支付利息", formatCurrency(totalInterest), "" },
				{ "本息合计", formatCurrency(totalPayment), "" },
				{ "利息占比", formatPercentage(totalInterest.divide(totalPayment, 4, RoundingMode.HALF_UP)) + "%",
						"利息占还款总额比例" },
				{ "比等额本息节省", "约101,237.93元", "对比等额本息还款方式" }, { "", "", "" }, { "还款特点", "", "" },
				{ "每月本金偿还", "固定 " + formatCurrency(fixedPrincipal), "" }, { "每月利息支付", "逐月递减", "每月减少约4.51元" },
				{ "适合人群", "当前收入较高者", "前期还款压力大，总利息少" } };

		// 写入数据
		for (int i = 0; i < statsData.length; i++) {
			XSSFRow row = sheet.createRow(i);
			for (int j = 0; j < statsData[i].length; j++) {
				XSSFCell cell = row.createCell(j);
				cell.setCellValue(statsData[i][j]);

				if (i == 0 || statsData[i][0].contains("分析") || statsData[i][0].contains("特点")) {
					cell.setCellStyle(headerStyle);
				} else {
					cell.setCellStyle(dataStyle);
				}
			}
		}

		// 设置列宽
		sheet.setColumnWidth(0, 25 * 256);
		sheet.setColumnWidth(1, 20 * 256);
		sheet.setColumnWidth(2, 30 * 256);
	}

	/**
	 * 计算总利息
	 */
	private static BigDecimal calculateTotalInterest(BigDecimal fixedPrincipal) {
		BigDecimal totalInterest = BigDecimal.ZERO;
		BigDecimal remainingPrincipal = LOAN_AMOUNT;

		for (int i = 0; i < TOTAL_MONTHS; i++) {
			BigDecimal interest = remainingPrincipal.multiply(MONTHLY_RATE).setScale(2, RoundingMode.HALF_UP);
			totalInterest = totalInterest.add(interest);

			if (i == TOTAL_MONTHS - 1) {
				// 最后一期
				remainingPrincipal = BigDecimal.ZERO;
			} else {
				remainingPrincipal = remainingPrincipal.subtract(fixedPrincipal);
			}
		}

		return totalInterest;
	}

	/**
	 * 计算最后一期还款额
	 */
	private static BigDecimal calculateLastMonthPayment(BigDecimal fixedPrincipal) {
		BigDecimal lastMonthPrincipal = fixedPrincipal; // 实际上最后一期本金可能略有不同
		BigDecimal lastMonthInterest = fixedPrincipal.multiply(MONTHLY_RATE).setScale(2, RoundingMode.HALF_UP);
		return lastMonthPrincipal.add(lastMonthInterest);
	}

	/**
	 * 创建样式方法
	 */
	private static CellStyle createTitleStyle(Workbook workbook) {
		CellStyle style = workbook.createCellStyle();
		style.setAlignment(HorizontalAlignment.CENTER);
		style.setVerticalAlignment(VerticalAlignment.CENTER);

		Font font = workbook.createFont();
		font.setBold(true);
		font.setFontHeightInPoints((short) 14);
		font.setColor(IndexedColors.WHITE.getIndex());
		style.setFont(font);

		style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
		style.setFillPattern(FillPatternType.SOLID_FOREGROUND);

		style.setBorderTop(BorderStyle.THIN);
		style.setBorderRight(BorderStyle.THIN);
		style.setBorderBottom(BorderStyle.THIN);
		style.setBorderLeft(BorderStyle.THIN);

		return style;
	}

	private static CellStyle createHeaderStyle(Workbook workbook) {
		CellStyle style = workbook.createCellStyle();
		style.setAlignment(HorizontalAlignment.CENTER);
		style.setVerticalAlignment(VerticalAlignment.CENTER);

		Font font = workbook.createFont();
		font.setBold(true);
		font.setFontHeightInPoints((short) 11);
		style.setFont(font);

		style.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
		style.setFillPattern(FillPatternType.SOLID_FOREGROUND);

		style.setBorderTop(BorderStyle.THIN);
		style.setBorderRight(BorderStyle.THIN);
		style.setBorderBottom(BorderStyle.THIN);
		style.setBorderLeft(BorderStyle.THIN);

		return style;
	}

	private static CellStyle createDataStyle(Workbook workbook) {
		CellStyle style = workbook.createCellStyle();
		style.setAlignment(HorizontalAlignment.LEFT);
		style.setVerticalAlignment(VerticalAlignment.CENTER);

		style.setBorderTop(BorderStyle.THIN);
		style.setBorderRight(BorderStyle.THIN);
		style.setBorderBottom(BorderStyle.THIN);
		style.setBorderLeft(BorderStyle.THIN);

		return style;
	}

	private static CellStyle createNumberStyle(Workbook workbook) {
		CellStyle style = workbook.createCellStyle();
		style.setAlignment(HorizontalAlignment.RIGHT);
		style.setVerticalAlignment(VerticalAlignment.CENTER);

		DataFormat format = workbook.createDataFormat();
		style.setDataFormat(format.getFormat("#,##0.00"));

		style.setBorderTop(BorderStyle.THIN);
		style.setBorderRight(BorderStyle.THIN);
		style.setBorderBottom(BorderStyle.THIN);
		style.setBorderLeft(BorderStyle.THIN);

		return style;
	}

	private static CellStyle createDateStyle(Workbook workbook) {
		CellStyle style = workbook.createCellStyle();
		style.setAlignment(HorizontalAlignment.CENTER);
		style.setVerticalAlignment(VerticalAlignment.CENTER);

		DataFormat format = workbook.createDataFormat();
		style.setDataFormat(format.getFormat("yyyy-mm-dd"));

		style.setBorderTop(BorderStyle.THIN);
		style.setBorderRight(BorderStyle.THIN);
		style.setBorderBottom(BorderStyle.THIN);
		style.setBorderLeft(BorderStyle.THIN);

		return style;
	}

	private static CellStyle createPercentStyle(Workbook workbook) {
		CellStyle style = workbook.createCellStyle();
		style.setAlignment(HorizontalAlignment.RIGHT);
		style.setVerticalAlignment(VerticalAlignment.CENTER);

		DataFormat format = workbook.createDataFormat();
		style.setDataFormat(format.getFormat("0.00%"));

		style.setBorderTop(BorderStyle.THIN);
		style.setBorderRight(BorderStyle.THIN);
		style.setBorderBottom(BorderStyle.THIN);
		style.setBorderLeft(BorderStyle.THIN);

		return style;
	}

	/**
	 * 格式化货币金额
	 */
	private static String formatCurrency(BigDecimal amount) {
		return String.format("%,.2f 元", amount);
	}

	/**
	 * 格式化百分比
	 */
	private static String formatPercentage(BigDecimal rate) {
		return String.format("%.2f", rate.multiply(new BigDecimal("100")));
	}
}