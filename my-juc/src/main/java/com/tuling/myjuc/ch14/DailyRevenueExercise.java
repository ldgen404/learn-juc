package com.tuling.myjuc.ch14;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;
import java.util.concurrent.TimeUnit;

public class DailyRevenueExercise {
    private static class Sum extends RecursiveTask<Long> {
        private final int[] cents;
        private final int from;
        private final int to;

        Sum(int[] cents, int from, int to) {
            this.cents = cents;
            this.from = from;
            this.to = to;
        }

        @Override
        protected Long compute() {
            if (to - from <= 2) {
                long total = 0;
                for (int i = from; i < to; i++) {
                    total += cents[i];
                }
                return total;
            }
            // TODO 拆成两段，fork 一段、直接算另一段，再合并结果。
            throw new UnsupportedOperationException("TODO 拆分并汇总金额");
        }
    }

    public static void main(String[] args) throws Exception {
        ForkJoinPool pool = new ForkJoinPool(2);
        int[] cents = {2_000_000_000, 2_000_000_000, -70, 20, 50};
        try {
            ExerciseChecks.equal(0L, pool.submit(new Sum(new int[0], 0, 0)).get(3, TimeUnit.SECONDS));
            ExerciseChecks.equal(4_000_000_000L, pool.submit(new Sum(cents, 0, cents.length)).get(3, TimeUnit.SECONDS));
            System.out.println("验收通过，空输入、退款和超过 int 的汇总金额都符合预期");
        } finally {
            pool.shutdownNow();
        }
    }
}
