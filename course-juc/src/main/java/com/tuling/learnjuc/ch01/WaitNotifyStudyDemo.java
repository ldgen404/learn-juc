package com.tuling.learnjuc.ch01;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * <p><strong>需求背景</strong> 仓库打印机要等拣货清单准备好。工作线程先启动，如果立刻读清单就可能读到空值。如果持续轮询，会在空等时占用 CPU。</p>
 * <p><strong>设计理由</strong> 用一个共享状态记录清单是否就绪。读写这个状态都持有同一个监视器。等待者用 while 检查状态，条件不满足时调用 wait()。备货方先更新状态，再用 notifyAll() 叫醒等待者。</p>
 * <p><strong>直接写的后果</strong> 把检查和等待拆到两个同步边界，可能发生“检查时数据还没好，刚准备去等时通知已经发完”。用 if 代替 while，线程醒来后可能遇到虚假唤醒，或发现条件已经被其他线程改掉。</p>
 * <p><strong>适用场景</strong> 同一 JVM 内少量线程等某个共享条件时，可以用监视器。交接一连串任务时，优先考虑具备容量和等待语义的阻塞队列。</p>
 */
public class WaitNotifyStudyDemo {
    private final Object monitor = new Object();
    private boolean pickListReady;

    /**
     *
     * @param reachedWait
     * @throws InterruptedException
     */private void awaitPickList(CountDownLatch reachedWait) throws InterruptedException {
        synchronized (monitor) {
            reachedWait.countDown();
            // wait 释放 monitor，返回前重新拿锁。醒后复查条件，以应对虚假唤醒。
            while (!pickListReady) {
                monitor.wait();
            }
        }
    }

    /**
     *
     */private void markPickListReady() {
        synchronized (monitor) {
            // 先更新条件，再通知。即使通知早到，后来者也能通过 pickListReady 判断。
            pickListReady = true;
            monitor.notifyAll();
        }
    }

    /**
     *
     * @param args
     * @throws Exception
     */
    public static void main(String[] args) throws Exception {
        WaitNotifyStudyDemo demo = new WaitNotifyStudyDemo();
        CountDownLatch reachedWait = new CountDownLatch(1);
        FutureTask<String> work = new FutureTask<>(() -> {
            demo.awaitPickList(reachedWait);
            return Thread.currentThread().getName() + " 已拿到拣货清单，打印货架 A-03";
        });
        Thread worker = new Thread(work, "worker");
        // start 让 run 在新线程执行。直接调用 run 会占用当前线程。
        worker.start();
        try {
            if (!reachedWait.await(2, TimeUnit.SECONDS) || work.isDone()) {
                throw new IllegalStateException("工作线程应等待开始信号");
            }
            demo.markPickListReady();
            System.out.println(work.get(2, TimeUnit.SECONDS));
        } finally {
            worker.interrupt();
            worker.join(2000);
        }
    }
}
