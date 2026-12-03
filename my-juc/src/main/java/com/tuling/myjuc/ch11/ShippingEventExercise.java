package com.tuling.myjuc.ch11;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;

public class ShippingEventExercise {
    private final ConcurrentMap<String, String> registered = new ConcurrentHashMap<>();

    private boolean register(String eventId, String source) {
        // TODO 单次原子操作登记 eventId。仅第一位登记者返回 true。
        throw new UnsupportedOperationException("TODO 登记发货事件");
    }

    public static void main(String[] args) throws Exception {
        ShippingEventExercise shipping = new ShippingEventExercise();
        CountDownLatch start = new CountDownLatch(1);
        FutureTask<Boolean> first = attempt(shipping, start, "webhook");
        FutureTask<Boolean> second = attempt(shipping, start, "retry");
        start.countDown();
        boolean fromWebhook = ExerciseChecks.result(first);
        boolean fromRetry = ExerciseChecks.result(second);
        ExerciseChecks.equal(true, fromWebhook ^ fromRetry);
        ExerciseChecks.equal(fromWebhook ? "webhook" : "retry", shipping.registered.get("shipment-1"));
        ExerciseChecks.equal(true, shipping.register("shipment-2", "webhook"));
        System.out.println("验收通过，同一事件只登记一次，另一个事件可独立处理");
    }

    private static FutureTask<Boolean> attempt(ShippingEventExercise shipping, CountDownLatch start, String source) {
        return ExerciseChecks.background(() -> {
            ExerciseChecks.await(start);
            return shipping.register("shipment-1", source);
        });
    }
}
