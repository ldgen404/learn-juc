package com.tuling.myjuc;

import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** 各章共用的验收工具，可从 IDEA 直接运行练习类的 main。 */
public final class ExerciseChecks {
    private ExerciseChecks() {
    }

    public static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("预期 " + expected + "，实际 " + actual);
        }
    }

    public static void await(CountDownLatch latch) throws InterruptedException {
        if (!latch.await(3, TimeUnit.SECONDS)) {
            throw new AssertionError("等待另一个线程到达检查点超时");
        }
    }

    public static <T> FutureTask<T> background(Callable<T> work) {
        FutureTask<T> task = new FutureTask<>(work);
        Thread thread = new Thread(task, "exercise-worker");
        // 出错时，验收程序仍然能在超时后报告并退出。
        thread.setDaemon(true);
        thread.start();
        return task;
    }

    public static <T> T result(FutureTask<T> task) throws Exception {
        return task.get(3, TimeUnit.SECONDS);
    }
}
