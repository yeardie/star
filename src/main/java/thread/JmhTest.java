package thread;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

/**
 * Java基准测试
 */
// 使用单线程模式
@BenchmarkMode(Mode.Throughput) // 基准测试模式: 吞吐量
@OutputTimeUnit(TimeUnit.MILLISECONDS) // 输出时间单位: 毫秒
@State(Scope.Thread) // 每个线程一个实例
public class JmhTest {
    private int[] numbers;

    @Setup(Level.Iteration) // 每次迭代前执行
    public void setup() {
        numbers = ThreadLocalRandom.current().ints(1_000_000, 0, 100).toArray();
    }

    @Benchmark
    public int sumUsingForLoop() {
        int sum = 0;
        for (int num : numbers) {
            sum += num;
        }
        return sum;
    }

    @Benchmark
    public int sumUsingStream() {
        return java.util.Arrays.stream(numbers).sum();
    }

    public static void main(String[] args) throws RunnerException {
        Options options = new OptionsBuilder().include(JmhTest.class.getSimpleName()) // 运行指定的类
            .forks(1) // Fork 的次数
            .build();
        new Runner(options).run();
    }
}
