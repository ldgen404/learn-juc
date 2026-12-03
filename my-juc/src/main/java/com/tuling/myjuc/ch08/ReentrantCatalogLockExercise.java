package com.tuling.myjuc.ch08;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.FutureTask;
import java.util.concurrent.locks.AbstractQueuedSynchronizer;

public class ReentrantCatalogLockExercise {
    private static class CatalogLock extends AbstractQueuedSynchronizer {
        @Override
        protected boolean tryAcquire(int acquires) {
            int count = getState();
            if (count == 0) {
                if (!compareAndSetState(0, acquires)) {
                    return false;
                }
                setExclusiveOwnerThread(Thread.currentThread());
                return true;
            }
            if (getExclusiveOwnerThread() != Thread.currentThread()) {
                return false;
            }
            // TODO 1 同一线程重入，维护持有次数。用 Math.addExact 保护溢出。
            throw new UnsupportedOperationException("TODO 1 处理重入");
        }

        @Override
        protected boolean tryRelease(int releases) {
            if (getExclusiveOwnerThread() != Thread.currentThread()) {
                throw new IllegalMonitorStateException("当前线程未持锁");
            }
            // TODO 2 递减次数。归零才清除持有者并告诉 AQS 唤醒后继。
            throw new UnsupportedOperationException("TODO 2 处理锁释放");
        }
    }

    public static void main(String[] args) throws Exception {
        CatalogLock lock = new CatalogLock();
        lock.acquire(1);  // 更新商品目录。
        lock.acquire(1);  // 同线程进入也持锁的索引更新方法。
        ExerciseChecks.equal(false, anotherThreadCanEnter(lock));
        ExerciseChecks.equal(false, lock.release(1));
        ExerciseChecks.equal(false, anotherThreadCanEnter(lock));
        ExerciseChecks.equal(true, lock.release(1));
        ExerciseChecks.equal(true, anotherThreadCanEnter(lock));
        System.out.println("验收通过，内层退出时继续持锁，外层退出后别的线程可以更新");
    }

    private static boolean anotherThreadCanEnter(CatalogLock lock) throws Exception {
        FutureTask<Boolean> attempt = ExerciseChecks.background(() -> {
            if (!lock.tryAcquire(1)) {
                return false;
            }
            lock.release(1);
            return true;
        });
        return ExerciseChecks.result(attempt);
    }
}
