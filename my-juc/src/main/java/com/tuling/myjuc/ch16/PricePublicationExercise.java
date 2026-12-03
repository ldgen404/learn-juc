package com.tuling.myjuc.ch16;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public class PricePublicationExercise {
    private int listPrice;
    private int discount;
    private volatile boolean ready;

    private void publish(int listPrice, int discount) {
        // TODO 1 写入同一版价格和优惠，再发布就绪状态。
        throw new UnsupportedOperationException("TODO 1 发布价格");
    }

    private Integer tryPayable() {
        // TODO 2 先检查就绪状态，再读取本次发布的两个普通字段。
        throw new UnsupportedOperationException("TODO 2 读取已发布价格");
    }

    public static void main(String[] args) throws Exception {
        PricePublicationExercise price = new PricePublicationExercise();
        ExerciseChecks.equal(null, price.tryPayable());
        FutureTask<Integer> reader = ExerciseChecks.background(price::awaitPayable);
        price.publish(199, 20); // 约定只发布一次，之后两个字段保持不变。
        ExerciseChecks.equal(179, ExerciseChecks.result(reader));
        System.out.println("验收通过，读线程看到一次完整的价格发布");
    }

    private int awaitPayable() {
        long start = System.nanoTime();
        while (System.nanoTime() - start < TimeUnit.SECONDS.toNanos(2)) {
            Integer payable = tryPayable();
            if (payable != null) {
                return payable;
            }
            Thread.yield();
        }
        throw new AssertionError("读线程未观察到本次发布");
    }
}
