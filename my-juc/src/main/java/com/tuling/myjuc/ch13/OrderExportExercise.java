package com.tuling.myjuc.ch13;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class OrderExportExercise {
    private enum Submission { ACCEPTED, BUSY, CLOSED }
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.AbortPolicy());

    private synchronized Submission submit(Runnable export) {
        // TODO 判断关闭状态，再提交。将拒绝异常转成 BUSY，并在成功时返回 ACCEPTED。
        throw new UnsupportedOperationException("TODO 返回报表提交状态");
    }

    private synchronized void shutdown() {
        pool.shutdown();
    }

    public static void main(String[] args) throws InterruptedException {
        OrderExportExercise exports = new OrderExportExercise();
        CountDownLatch active = new CountDownLatch(1);
        CountDownLatch continueExport = new CountDownLatch(1);
        CountDownLatch queuedFinished = new CountDownLatch(1);
        try {
            ExerciseChecks.equal(Submission.ACCEPTED, exports.submit(() -> exportUntilReleased(active, continueExport)));
            ExerciseChecks.await(active);
            ExerciseChecks.equal(Submission.ACCEPTED, exports.submit(queuedFinished::countDown));
            ExerciseChecks.equal(Submission.BUSY, exports.submit(OrderExportExercise::unexpectedExport));
            exports.shutdown();
            ExerciseChecks.equal(Submission.CLOSED, exports.submit(OrderExportExercise::unexpectedExport));
            continueExport.countDown();
            ExerciseChecks.equal(true, exports.pool.awaitTermination(3, TimeUnit.SECONDS));
            ExerciseChecks.equal(0L, queuedFinished.getCount());
            System.out.println("验收通过，队满时回复忙，关闭后拒收，已接收的导出继续执行");
        } finally {
            continueExport.countDown();
            exports.pool.shutdownNow();
        }
    }

    private static void exportUntilReleased(CountDownLatch active, CountDownLatch continueExport) {
        active.countDown();
        try {
            ExerciseChecks.await(continueExport);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static void unexpectedExport() {
        throw new AssertionError("未接收的导出不应该运行");
    }
}
