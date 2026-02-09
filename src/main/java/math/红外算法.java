package math;

import org.apache.commons.math3.analysis.UnivariateFunction;
import org.apache.commons.math3.analysis.solvers.BrentSolver;

public class 红外算法 {

	public static void main(String[] args) throws Exception {
		// 已知值
		double Ks = 500; // 替换为实际 Ks 的值
		double Kt = 400; // 替换为实际 Kt 的值
		double S0 = 0.08; // 替换为实际 S0 的值
		double T0 = 4.7; // 替换为实际 T0 的值

		double T1 = 3.30499; // 替换为实际 T1 的值
		double S1 = 0.20192; // 替换为实际 S1 的值

		// 二分法(Ks, Kt, S0, T0, T1, S1);

		// 牛顿迭代法(Ks, Kt, S0, T0, T1, S1);

		math工具(Ks, Kt, S0, T0, T1, S1);
	}

	private static void math工具(double Ks, double Kt, double S0, double T0, double T1, double S1) {
		// 定义目标函数
		UnivariateFunction function = c -> Math.pow(10, c / Kt) - (S1 * Ks * T0) / (T1 * (c + Ks * S0));

		// 使用 Brent-Dekker 求解器
		BrentSolver solver = new BrentSolver(1e-8, 1e-6); // 精度设置
		double lowerBound = 0.0; // c 的下界
		double upperBound = 100.0; // c 的上界
		double solution = solver.solve(1000, function, lowerBound, upperBound);
		System.out.println(solution);
	}

	private static void 牛顿迭代法(double Ks, double Kt, double S0, double T0, double T1, double S1) {
		// 迭代初始值和容差
		double c = 1.0; // 初始猜测值
		double tolerance = 1e-6; // 容差，控制精度
		int maxIterations = 1000; // 最大迭代次数
		// 牛顿迭代法
		for (int i = 0; i < maxIterations; i++) {
			// 计算 f(c)
			double fc = Math.pow(10, c / Kt) - (S1 * Ks * T0) / (T1 * (c + Ks * S0));

			// 计算 f'(c)
			double fPrimeC = (Math.log(10) * Math.pow(10, c / Kt)) / Kt
					+ (S1 * Ks * T0) / (T1 * Math.pow(c + Ks * S0, 2));

			// 牛顿迭代公式
			double newC = c - fc / fPrimeC;

			// 检查收敛性
			if (Math.abs(newC - c) < tolerance) {
				c = newC;
				break;
			}

			// 更新 c 值
			c = newC;
		}

		System.out.println("牛顿迭代法=c 的值为: " + c);
	}

	private static void 二分法(double Ks, double Kt, double S0, double T0, double T1, double S1) {
		// 目标值
		double target = (S1 * Ks * T0) / T1;

		// 使用二分法求解 c
		double left = 0;
		double right = 1000; // 假设 c 的范围是 [0, 1000]，可以根据实际情况调整
		double epsilon = 1e-6; // 允许误差范围
		double c = 0;

		while (right - left > epsilon) {
			c = (left + right) / 2;
			double lhs = Math.pow(10, c / Kt);
			double rhs = target / (c + Ks * S0);

			if (lhs > rhs) {
				right = c;
			} else {
				left = c;
			}
		}

		System.out.println("二分法=c 的值为: " + c);
	}

}
