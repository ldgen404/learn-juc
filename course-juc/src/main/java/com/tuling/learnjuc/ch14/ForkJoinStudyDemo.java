package com.tuling.learnjuc.ch14;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;
import java.util.concurrent.TimeUnit;

/**
 * <p><strong>需求背景</strong> 监控页从一批已收集的仓库温度里求最大值。每段数据可以独立计算，最后合并区间的最大值。</p>
 * <p><strong>设计理由</strong> 使用半开区间 [from, to)。小于阈值的区间直接遍历，较大的区间一分为二。把一支 fork 到可被窃取的队列，当前 worker 处理另一支，再 join 合并。</p>
 * <p><strong>直接写的后果</strong> 只拆任务却让当前线程一直等待，会浪费它能继续计算的时间。切得过细会把总时间花在任务对象和调度上。用 0 当最大值初始值会算错全为负数的输入。</p>
 * <p><strong>适用场景</strong> 适合大数据量且可独立拆分的 CPU 计算。阻塞 I/O 留给合适的执行器。阈值应先通过串行正确性校验，再用真实数据测量。</p>
 */
public class ForkJoinStudyDemo {
    private static class FindMaxTemperature extends RecursiveTask<Integer> {
        private static final int LEAF_SIZE = 2;
        private final int[] temperatures;
        private final int from;
        private final int to;

        FindMaxTemperature(int[] temperatures, int from, int to) {
            this.temperatures = temperatures;
            this.from = from;
            this.to = to;
        }

        @Override
        protected Integer compute() {
            // 到达阈值后顺序处理。阈值过小会创建过多的任务对象。
            if (to - from <= LEAF_SIZE) {
                int max = Integer.MIN_VALUE;
                for (int i = from; i < to; i++) {
                    max = Math.max(max, temperatures[i]);
                }
                return max;
            }
            int middle = from + (to - from) / 2;
            FindMaxTemperature left = new FindMaxTemperature(temperatures, from, middle);
            left.fork(); // 左分支可以由当前 worker 执行，也可以被其他 worker 窃取。
            int rightMax = new FindMaxTemperature(temperatures, middle, to).compute(); // 当前 worker 继续做右分支。
            return Math.max(left.join(), rightMax);
        }
    }

    public static void main(String[] args) throws Exception {
        int[] temperatures = {-10, -3, -30, -2, -20};
        ForkJoinPool pool = new ForkJoinPool(2);
        try {
            int max = pool.submit(new FindMaxTemperature(temperatures, 0, temperatures.length)).get(2, TimeUnit.SECONDS);
            if (max != -2) {
                throw new IllegalStateException("最大值有误 " + max);
            }
            System.out.println("并行查找到最大值 " + max);
        } finally {
            pool.shutdownNow();
        }
    }
}
