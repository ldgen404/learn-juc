package com.tuling.learnjuc.ch17;

import com.lmax.disruptor.BlockingWaitStrategy;
import com.lmax.disruptor.RingBuffer;
import com.lmax.disruptor.dsl.Disruptor;
import com.lmax.disruptor.dsl.ProducerType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * <p><strong>需求背景</strong> 订单事件进入进程内的流水线。每条消息都分配和回收新对象会增加内存开销，所以希望循环复用少量槽位。</p>
 * <p><strong>设计理由</strong> 用容量为 4 的 Disruptor 环。先领取递增序号，写入已经分配的事件，再公开序号。消费端每次读值并推进处理进度，生产端凭进度判断槽位能否复用。</p>
 * <p><strong>直接写的后果</strong> 只用数组下标无法区分转了第几圈。发布后才填字段会让消费者拿到旧数据。在别处长期保存复用对象的引用，会观察到后续事件覆盖它。</p>
 * <p><strong>适用场景</strong> 用于吞吐和分配都值得优化的进程内事件交接。根据 CPU 预算选择等待策略。任务要跨进程或要持久化时，按可靠性要求选消息基础设施。</p>
 */
public class DisruptorStudyDemo {
    private static final int CAPACITY = 4;

    private static class OrderEvent {
        int orderId;
    }

    public static void main(String[] args) throws Exception {
        ThreadFactory threads = task -> new Thread(task, "disruptor-consumer");
        // 工厂在启动前为每个槽位预分配对象。单生产者使用对应的序号协调器。
        Disruptor<OrderEvent> disruptor = new Disruptor<>(OrderEvent::new, CAPACITY, threads,
                ProducerType.SINGLE, new BlockingWaitStrategy());
        ConcurrentLinkedQueue<Integer> seen = new ConcurrentLinkedQueue<>();
        disruptor.handleEventsWith((event, sequence, endOfBatch) -> {
            // 只保留值。事件槽位会被之后的生产轮次复用。
            seen.add(event.orderId);
        });
        RingBuffer<OrderEvent> ring = disruptor.start();
        try {
            for (int value = 1; value <= 8; value++) {
                // next 领取逻辑序号，并根据消费进度避免覆盖尚未处理的槽位。
                long sequence = ring.next();
                try {
                    ring.get(sequence).orderId = value;
                } finally {
                    // 写完才发布，消费者随后才能读到这个序号对应的数据。
                    ring.publish(sequence);
                }
                System.out.println("sequence=" + sequence + "，数组下标=" + (sequence & (CAPACITY - 1)));
            }
            disruptor.shutdown(2, TimeUnit.SECONDS);
        } finally {
            disruptor.halt();
        }
        List<Integer> values = new ArrayList<>(seen);
        if (!values.equals(Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8))) {
            throw new IllegalStateException("消费顺序有误 " + values);
        }
        System.out.println("订单消费顺序 " + values);
    }
}
