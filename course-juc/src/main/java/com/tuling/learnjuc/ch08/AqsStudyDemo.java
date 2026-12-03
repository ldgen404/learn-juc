package com.tuling.learnjuc.ch08;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.AbstractQueuedSynchronizer;

/**
 * <p><strong>需求背景</strong> 商品目录刷新任务有时同时提交，针对同一份目录只允许一条任务在处理。后来的任务可以在一段时间内等待前一条释放。</p>
 * <p><strong>设计理由</strong> 示例把占用情况表示为 AQS 的 state，并通过 CAS 推选出一个持有者。AQS 负责竞争失败后的入队、等待与唤醒。释放时先清持有者，再让其他线程看到空闲。</p>
 * <p><strong>直接写的后果</strong> 先读空闲再做普通写入时，多个竞争者可能同时以为自己拿到了锁。循环空转会让等待者一直消耗 CPU。发布空闲后再清持有者可能擦掉下一位刚写入的所有者。</p>
 * <p><strong>适用场景</strong> 需要理解锁组件为何能等待、超时和取消时适合读 AQS。业务代码直接使用成熟锁，只有同步状态或语义有明确特化需求时才考虑实现同步器。</p>
 */
public class AqsStudyDemo {
    private static class Mutex extends AbstractQueuedSynchronizer {
        @Override
        protected boolean tryAcquire(int ignored) {
            // CAS 的赢家成为唯一持有者。获取失败时，AQS 决定如何排队等待。
            if (!compareAndSetState(0, 1)) {
                return false;
            }
            setExclusiveOwnerThread(Thread.currentThread());
            return true;
        }

        @Override
        protected boolean tryRelease(int ignored) {
            if (getExclusiveOwnerThread() != Thread.currentThread()) {
                throw new IllegalMonitorStateException("只有持有者可以释放锁");
            }
            // 先清除所有者，再发布空闲状态，免得清掉下一位刚登记的持有者。
            setExclusiveOwnerThread(null);
            setState(0);
            return true;
        }
    }

    public static void main(String[] args) throws Exception {
        Mutex catalogMutex = new Mutex();
        FutureTask<Boolean> attempt = new FutureTask<>(() -> {
            boolean acquired = catalogMutex.tryAcquireNanos(1, TimeUnit.SECONDS.toNanos(2));
            if (acquired) {
                catalogMutex.release(1);
            }
            return acquired;
        });
        Thread nextRefresh = new Thread(attempt, "nextRefresh");
        catalogMutex.acquire(1);
        try {
            nextRefresh.start();
            // 等到另一个线程在 AQS 队列中出现，再演示释放锁后的唤醒。
            long start = System.nanoTime();
            while (!catalogMutex.isQueued(nextRefresh)) {
                if (System.nanoTime() - start >= TimeUnit.SECONDS.toNanos(1)) {
                    throw new IllegalStateException("等待线程未进入 AQS 队列");
                }
                Thread.sleep(1);
            }
            System.out.println("等待线程已入队");
        } finally {
            catalogMutex.release(1);
        }
        if (!attempt.get(2, TimeUnit.SECONDS)) {
            throw new IllegalStateException("释放后等待线程未拿到锁");
        }
        System.out.println("第一条刷新任务释放锁，第二条可以更新商品目录");
    }
}
