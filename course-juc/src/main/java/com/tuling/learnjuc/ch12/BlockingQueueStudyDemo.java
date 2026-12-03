package com.tuling.learnjuc.ch12;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * <p><strong>需求背景</strong> 仓库扫码比标签处理快。内存里只预留一个等待位置，已经有一张标签在等时，后续扫码需要明确的退让规则。</p>
 * <p><strong>设计理由</strong> 用固定容量 ArrayBlockingQueue。希望立刻知道能否放入时用 offer。可以等待空位时用 put。消费者可以通过带超时的 poll 限制空等。</p>
 * <p><strong>直接写的后果</strong> 让队列持续变长会提高等待时间和内存占用。遇到满队列却忽略 offer 的返回值，调用方可能误认为标签已被接收。</p>
 * <p><strong>适用场景</strong> 用于生产者和消费者速率不同、需要约束内存和等待时间的场景。业务可根据代价选限时等待、拒绝或限速。</p>
 */
public class BlockingQueueStudyDemo {
    public static void main(String[] args) throws Exception {
        BlockingQueue<String> labelBuffer = new ArrayBlockingQueue<>(1);
        labelBuffer.put("A"); // 第一张待打印标签。
        boolean offered = labelBuffer.offer("B");
        if (offered) {
            throw new IllegalStateException("满队列的 offer 应返回 false");
        }

        CountDownLatch attempting = new CountDownLatch(1);
        FutureTask<Void> producer = new FutureTask<>(() -> {
            attempting.countDown();
            // put 会等空槽。消费者成功取出 A 后，生产者才能放入 B。
            labelBuffer.put("B");
            return null;
        });
        Thread producerThread = new Thread(producer, "producer");
        producerThread.start();
        try {
            if (!attempting.await(2, TimeUnit.SECONDS) || producer.isDone()) {
                throw new IllegalStateException("腾出空位前，生产者的写入应尚未完成");
            }
            String first = labelBuffer.take();   // A 已由主线程放入，取出后释放空位。
            producer.get(2, TimeUnit.SECONDS);
            String second = labelBuffer.poll();
            // 队列已空。限时 poll 在截止时返回 null，调用方可以决定重试或退出。
            String noMore = labelBuffer.poll(20, TimeUnit.MILLISECONDS);
            if (!"A".equals(first) || !"B".equals(second) || noMore != null) {
                throw new IllegalStateException("出队顺序有误");
            }
            System.out.println("满队列 offer " + offered + "，出队顺序 " + first + " → " + second
                    + "，空队列 poll " + noMore);
        } finally {
            producerThread.interrupt();
            producerThread.join(2000);
        }
    }
}
