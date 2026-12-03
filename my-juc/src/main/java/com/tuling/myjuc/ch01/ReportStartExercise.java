package com.tuling.myjuc.ch01;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;

public class ReportStartExercise {
    private final Object monitor = new Object();
    private boolean ready;

    /**
     *
     * @param atMonitor
     * @throws InterruptedException
     */
    private void awaitReady(CountDownLatch atMonitor) throws InterruptedException {
        synchronized (monitor) {
            atMonitor.countDown();
            // TODO 1 等待数据准备完成。条件和等待由同一把锁保护。
            throw new UnsupportedOperationException("TODO 1 等待数据");
        }
    }

    private void markReady() {
        synchronized (monitor) {
            // TODO 2 改变条件，并通知所有报表任务。
            throw new UnsupportedOperationException("TODO 2 发布就绪信号");
        }
    }

    public static void main(String[] args) throws Exception {
        ReportStartExercise gate = new ReportStartExercise();
        CountDownLatch atMonitor = new CountDownLatch(2);
        FutureTask<String> sales = report(gate, atMonitor, "销售日报");
        FutureTask<String> refunds = report(gate, atMonitor, "退款日报");
        ExerciseChecks.await(atMonitor);
        if (sales.isDone()) {
            ExerciseChecks.result(sales); // 若等待代码提前失败，先显示它抛出的具体异常。
        }
        ExerciseChecks.equal(false, sales.isDone());
        if (refunds.isDone()) {
            ExerciseChecks.result(refunds);
        }
        ExerciseChecks.equal(false, refunds.isDone());
        gate.markReady();
        ExerciseChecks.equal("销售日报", ExerciseChecks.result(sales));
        ExerciseChecks.equal("退款日报", ExerciseChecks.result(refunds));
        ExerciseChecks.equal("晚到的日报", ExerciseChecks.result(report(gate, new CountDownLatch(1), "晚到的日报")));
        System.out.println("验收通过，两份报表收到通知，晚到报表也能开始");
    }

    private static FutureTask<String> report(ReportStartExercise gate, CountDownLatch atMonitor, String name) {
        return ExerciseChecks.background(() -> {
            gate.awaitReady(atMonitor);
            return name;
        });
    }
}
