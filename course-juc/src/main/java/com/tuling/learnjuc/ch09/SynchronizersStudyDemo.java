package com.tuling.learnjuc.ch09;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * <p><strong>需求背景</strong> 一次批量入库涉及三种协调。限制同时使用扫描仪的人数，等一批货物检查结束，安排每轮对账人员一起提交。</p>
 * <p><strong>设计理由</strong> 扫描仪用 Semaphore 管可借许可，批次结束用 CountDownLatch 看剩余数量，重复对账用 CyclicBarrier 记录轮次。用三个短实验分别观察状态变化。</p>
 * <p><strong>直接写的后果</strong> 用门闩为扫描仪计数时，归零后无法再关上。用固定栅栏替代单向结束通知时，协调者也容易被错误地算入参与者。</p>
 * <p><strong>适用场景</strong> 这三种工具用于单进程线程协调。提前约定超时、中断和失败后的收尾。等待多轮时要明确参与者是否一直固定。</p>
 */
public class SynchronizersStudyDemo {
    public static void main(String[] args) throws Exception {
        Semaphore scannerPermits = new Semaphore(1);
        scannerPermits.acquire();
        try {
            // Semaphore 的共享状态是可用许可数。拿走唯一许可后，其他获取就失败。
            if (scannerPermits.tryAcquire()) {
                throw new IllegalStateException("许可不应剩余");
            }
        } finally {
            scannerPermits.release();
        }
        if (scannerPermits.availablePermits() != 1) {
            throw new IllegalStateException("许可未归还");
        }
        System.out.println("Semaphore 归还后可用许可 " + scannerPermits.availablePermits());

        CountDownLatch inspectionFinished = new CountDownLatch(1);
        if (inspectionFinished.await(0, TimeUnit.MILLISECONDS)) {
            throw new IllegalStateException("门闩提前打开");
        }
        // 共享释放只在计数首次减到零时打开门闩。之后的 await 立即通过。
        inspectionFinished.countDown();
        inspectionFinished.countDown();
        if (!inspectionFinished.await(0, TimeUnit.MILLISECONDS) || inspectionFinished.getCount() != 0) {
            throw new IllegalStateException("门闩应保持打开");
        }
        System.out.println("CountDownLatch 剩余计数 " + inspectionFinished.getCount());

        AtomicInteger rounds = new AtomicInteger();
        // 每轮由最后到达者执行动作，随后创建下一代供相同的两个参与者复用。
        CyclicBarrier reconciliationBarrier = new CyclicBarrier(2, rounds::incrementAndGet);
        FutureTask<Void> worker = new FutureTask<>(() -> {
            for (int i = 0; i < 2; i++) {
                reconciliationBarrier.await(2, TimeUnit.SECONDS);
            }
            return null;
        });
        new Thread(worker, "reconciliationBarrier-worker").start();
        for (int i = 0; i < 2; i++) {
            reconciliationBarrier.await(2, TimeUnit.SECONDS);
        }
        worker.get(2, TimeUnit.SECONDS);
        if (rounds.get() != 2) {
            throw new IllegalStateException("栅栏应通过两轮");
        }
        System.out.println("CyclicBarrier 完成轮数 " + rounds.get());
    }
}
