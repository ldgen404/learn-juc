package com.tuling.myjuc.ch09;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.AbstractQueuedSynchronizer;

public class UploadCompletionExercise {
    private static class UploadLatch extends AbstractQueuedSynchronizer {
        UploadLatch(int files) {
            setState(files);
        }

        @Override
        protected int tryAcquireShared(int ignored) {
            return getState() == 0 ? 1 : -1;
        }

        @Override
        protected boolean tryReleaseShared(int ignored) {
            // TODO CAS 递减剩余文件数。仅首次归零时让 AQS 唤醒等待者。
            throw new UnsupportedOperationException("TODO 处理一个文件完成");
        }
    }

    public static void main(String[] args) throws Exception {
        UploadLatch batch = new UploadLatch(2);
        FutureTask<Boolean> index = waitForBatch(batch);
        FutureTask<Boolean> receipt = waitForBatch(batch);
        ExerciseChecks.equal(false, batch.tryAcquireSharedNanos(1, 0));
        ExerciseChecks.equal(false, batch.releaseShared(1));
        ExerciseChecks.equal(false, batch.tryAcquireSharedNanos(1, 0));
        ExerciseChecks.equal(true, batch.releaseShared(1));
        ExerciseChecks.equal(true, ExerciseChecks.result(index));
        ExerciseChecks.equal(true, ExerciseChecks.result(receipt));
        ExerciseChecks.equal(false, batch.releaseShared(1));
        ExerciseChecks.equal(true, batch.tryAcquireSharedNanos(1, 0));
        System.out.println("验收通过，最后一个文件开放门闩，之后保持开放");
    }

    private static FutureTask<Boolean> waitForBatch(UploadLatch batch) {
        return ExerciseChecks.background(() -> batch.tryAcquireSharedNanos(1, TimeUnit.SECONDS.toNanos(3)));
    }
}
