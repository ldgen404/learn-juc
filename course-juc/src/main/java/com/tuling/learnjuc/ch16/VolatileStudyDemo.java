package com.tuling.learnjuc.ch16;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * <p><strong>需求背景</strong> 初始化线程准备一份配置，读线程看到就绪标志后才读取配置。业务把标志和数据放在不同字段，需要规定读写顺序。</p>
 * <p><strong>设计理由</strong> 发布者先写普通数据，再写 volatile 标志。读者先观察标志，再读取普通数据。由线程内顺序和同一个 volatile 变量的写读关系推导数据可见。</p>
 * <p><strong>直接写的后果</strong> 普通就绪标志缺少跨线程的可见性保证。提前设置标志也可能让读者看到一份还未填完的配置。</p>
 * <p><strong>适用场景</strong> 用于一次初始化发布、停止信号等单向状态传播。状态和数据要多次成组更新时，考虑原子发布不可变快照或统一加锁。</p>
 */
public class VolatileStudyDemo {
    private int batchSize;
    private volatile boolean ready;

    private void publishConfig() {
        // 先写数据再写标志。程序顺序把 batchSize 的写入排在 volatile 写入前。
        batchSize = 42;
        ready = true;
    }

    private int readAfterPublication() throws TimeoutException {
        long start = System.nanoTime();
        while (!ready) {
            // 自旋只用于观察语义，设置上限以防示例无限等待。
            if (System.nanoTime() - start >= TimeUnit.SECONDS.toNanos(2)) {
                throw new TimeoutException("尚未收到发布信号");
            }
            Thread.yield();
        }
        // 先读到 ready 为真，再读 batchSize。volatile 的写读规则和传递性保证可见。
        return batchSize;
    }

    public static void main(String[] args) throws Exception {
        VolatileStudyDemo demo = new VolatileStudyDemo();
        FutureTask<Integer> reader = new FutureTask<>(demo::readAfterPublication);
        new Thread(reader, "reader").start();
        // 在 start 之后再写入，读线程依赖 ready 的写读关系观察本次发布。
        demo.publishConfig();
        int batchSize = reader.get(3, TimeUnit.SECONDS);
        if (batchSize != 42) {
            throw new IllegalStateException("发布的数据有误 " + batchSize);
        }
        System.out.println("读线程读取到配置 batchSize=" + batchSize);
    }
}
