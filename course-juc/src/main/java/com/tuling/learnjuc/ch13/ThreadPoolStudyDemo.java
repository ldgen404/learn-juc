package com.tuling.learnjuc.ch13;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * <p><strong>需求背景</strong> 下单后要发送确认邮件。模拟邮件网关变慢时，如果接口内同步发送，下单响应一起变慢。转到后台后，还需要能识别任务堆积。</p>
 * <p><strong>设计理由</strong> 明确设置核心线程 1、最大线程 2 和队列容量 1。用门闩模拟持续阻塞的网关，固定住两个任务后观察第 4 次提交。采用 AbortPolicy 提醒调用方容量不足。</p>
 * <p><strong>直接写的后果</strong> 无界积压会逐渐拖延已接收任务。捕获拒绝后仍回复发送成功，调用者无法知道邮件任务没被接收。直接关停 worker 也可能打断已接收任务。</p>
 * <p><strong>适用场景</strong> 适合进程内、允许进程退出时丢失的后台通知。确认邮件必须可靠投递时，需要把待发送任务持久化，再由消费者投递。先测网关吞吐和延迟，再定生产参数。</p>
 */
public class ThreadPoolStudyDemo {
    public static void main(String[] args) throws InterruptedException {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 2, 10, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1), Executors.defaultThreadFactory(), new ThreadPoolExecutor.AbortPolicy());
        CountDownLatch workersStarted = new CountDownLatch(2);
        CountDownLatch gatewayRecovered = new CountDownLatch(1);
        CountDownLatch queuedEmailSent = new CountDownLatch(1);
        try {
            // 第一封邮件启动核心线程，第二封先进队列。
            pool.execute(() -> sendMail(101, workersStarted, gatewayRecovered));
            pool.execute(() -> {
                System.out.println("已发送订单 102 的确认邮件");
                queuedEmailSent.countDown();
            });
            // 队列已满，第三封邮件触发扩容。
            pool.execute(() -> sendMail(103, workersStarted, gatewayRecovered));
            if (!workersStarted.await(2, TimeUnit.SECONDS) || pool.getQueue().size() != 1) {
                throw new IllegalStateException("应有两个运行线程和一个排队任务");
            }
            try {
                // 线程和队列均达到上限，第四封邮件触发拒绝。
                pool.execute(() -> System.out.println("已发送订单 104 的确认邮件"));
                throw new IllegalStateException("第四个任务应被拒绝");
            } catch (RejectedExecutionException expected) {
                System.out.println("两个 worker 在运行，一个任务排队，订单 104 的邮件被拒绝");
            }

            // 优雅关闭停止接收新任务，已经入队的任务仍能在 worker 空闲后运行。
            pool.shutdown();
            gatewayRecovered.countDown();
            if (!pool.awaitTermination(2, TimeUnit.SECONDS) || queuedEmailSent.getCount() != 0) {
                throw new IllegalStateException("关闭时应排空队列");
            }
            System.out.println("线程池关闭，排队邮件已发送");
        } finally {
            gatewayRecovered.countDown();
            pool.shutdownNow();
        }
    }

    private static void sendMail(int orderId, CountDownLatch workersStarted, CountDownLatch gatewayRecovered) {
        workersStarted.countDown();
        try {
            gatewayRecovered.await(); // 模拟邮件网关迟迟未响应。
            System.out.println("已发送订单 " + orderId + " 的确认邮件");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
