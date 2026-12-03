package com.tuling.myjuc.ch07;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class ImageGatewayExercise {
    private final Semaphore slots = new Semaphore(1);

    private <T> T call(Callable<T> job, long timeoutMillis) throws Exception {
        // 先取得许可，再进入负责归还的 try/finally。
        acquire(timeoutMillis);
        try {
            return job.call();
        } finally {
            // TODO 2 归还本次持有的许可。
            throw new UnsupportedOperationException("TODO 2 归还许可");
        }
    }

    private void acquire(long timeoutMillis) throws InterruptedException, TimeoutException {
        // TODO 1 限时取得许可。超时时抛 TimeoutException。
        throw new UnsupportedOperationException("TODO 1 获取许可");
    }

    public static void main(String[] args) throws Exception {
        ImageGatewayExercise gateway = new ImageGatewayExercise();
        ExerciseChecks.equal("preview", gateway.call(() -> "preview", 1000));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        FutureTask<String> first = ExerciseChecks.background(() -> gateway.call(() -> {
            entered.countDown();
            ExerciseChecks.await(release);
            return "thumbnail";
        }, 1000));
        try {
            ExerciseChecks.await(entered);
            try {
                gateway.call(() -> "extra", 30);
                throw new AssertionError("许可已占满");
            } catch (TimeoutException expected) {
                ExerciseChecks.equal(0, gateway.slots.availablePermits());
            }
        } finally {
            release.countDown();
        }
        ExerciseChecks.equal("thumbnail", ExerciseChecks.result(first));
        try {
            gateway.call(() -> { throw new IllegalArgumentException("文件损坏"); }, 1000);
            throw new AssertionError("应传出缩略图异常");
        } catch (IllegalArgumentException expected) {
            ExerciseChecks.equal(1, gateway.slots.availablePermits());
        }
        ExerciseChecks.equal("retry", gateway.call(() -> "retry", 1000));
        System.out.println("验收通过，占满时超时，异常后许可仍可复用");
    }
}
