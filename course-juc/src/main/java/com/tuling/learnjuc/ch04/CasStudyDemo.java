package com.tuling.learnjuc.ch04;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicStampedReference;

/**
 * <p><strong>需求背景</strong> 票务服务维护活动剩余座位数。两个购票请求基于同一个旧余量更新时，普通赋值可能覆盖另一笔扣减。</p>
 * <p><strong>设计理由</strong> 先记录读到的值，再让 compareAndSet 验证提交时仍然是这个值。失败后重读。示例还安排 A → B → A，用版本号识别这段历史。</p>
 * <p><strong>直接写的后果</strong> 普通读改写可能覆盖别人的结果。只比较对象引用时，引用恢复到旧值会让旧操作看起来仍然有效。业务需要区分变化历史时，可把版本和引用一起更新。</p>
 * <p><strong>适用场景</strong> 适用于热点计数、单一状态和一个可整体替换的不可变快照。多个状态要一起成立时，选择能覆盖全部不变量的同步方式。</p>
 */
public class CasStudyDemo {
    public static void main(String[] args) {
        AtomicInteger remainingSeats = new AtomicInteger(3);
        int observed = remainingSeats.get();
        // 在同一个 main 中安排一次中间更新，稳定模拟旧快照被其他线程抢先修改。
        remainingSeats.decrementAndGet();
        boolean staleUpdate = remainingSeats.compareAndSet(observed, observed - 1);

        int current;
        do {
            // 每次尝试都基于新的快照计算。循环体内的计算可能被重试多次。
            current = remainingSeats.get();
        } while (!remainingSeats.compareAndSet(current, current - 1));

        String a = "A";
        String b = "B";
        AtomicStampedReference<String> seatAssignment = new AtomicStampedReference<>(a, 0);
        seatAssignment.compareAndSet(a, b, 0, 1);
        seatAssignment.compareAndSet(b, a, 1, 2);
        // 引用回到了同一个 A，版本已变。CAS 同时校验引用和版本。
        boolean acceptedOldVersion = seatAssignment.compareAndSet(a, b, 0, 1);

        if (staleUpdate || remainingSeats.get() != 1 || acceptedOldVersion || seatAssignment.getStamp() != 2) {
            throw new IllegalStateException("CAS 校验结果不符合预期");
        }
        System.out.println("过期值更新 " + staleUpdate + "，重试后剩余座位 " + remainingSeats.get()
                + "，ABA 后使用旧版本更新 " + acceptedOldVersion);
    }
}
