package com.tuling.myjuc.ch17;

import com.tuling.myjuc.ExerciseChecks;
import java.util.Objects;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public class MetricRingExercise {
    private final Integer[] samples = new Integer[4];
    private final int mask = samples.length - 1;
    private volatile long nextWrite;
    private volatile long nextRead;

    private boolean offer(Integer sample) {
        Objects.requireNonNull(sample);
        // TODO 1 满时返回 false。有位时先存样本，再发布写序号。
        throw new UnsupportedOperationException("TODO 1 写入指标样本");
    }

    private Integer poll() {
        // TODO 2 空时返回 null。有样本时先取出并清槽，再发布读序号。
        throw new UnsupportedOperationException("TODO 2 读取指标样本");
    }

    public static void main(String[] args) throws Exception {
        MetricRingExercise ring = new MetricRingExercise();
        for (int i = 0; i < 4; i++) {
            ExerciseChecks.equal(true, ring.offer(i));
        }
        ExerciseChecks.equal(false, ring.offer(4));
        for (int i = 0; i < 4; i++) {
            ExerciseChecks.equal(i, ring.poll());
        }
        ExerciseChecks.equal(null, ring.poll());

        // 每个方向在同一段运行中只有一个线程负责，传递 1000 条会多次回绕。
        FutureTask<Void> producer = ExerciseChecks.background(() -> {
            for (int i = 0; i < 1000; i++) {
                long start = System.nanoTime();
                while (!ring.offer(i)) {
                    checkDeadline(start);
                }
            }
            return null;
        });
        long start = System.nanoTime();
        for (int expected = 0; expected < 1000; expected++) {
            Integer sample;
            while ((sample = ring.poll()) == null) {
                checkDeadline(start);
            }
            ExerciseChecks.equal(expected, sample);
        }
        ExerciseChecks.result(producer);
        System.out.println("验收通过，容量可用满，多轮复用后 1000 条样本仍顺序正确");
    }

    private static void checkDeadline(long start) {
        if (System.nanoTime() - start >= TimeUnit.SECONDS.toNanos(2)) {
            throw new AssertionError("等待指标传输超时");
        }
        Thread.yield();
    }
}
