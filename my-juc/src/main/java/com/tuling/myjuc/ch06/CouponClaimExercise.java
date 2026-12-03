package com.tuling.myjuc.ch06;

import com.tuling.myjuc.ExerciseChecks;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;

public class CouponClaimExercise {
    private final Object monitor = new Object();
    private final Set<String> claimed = new HashSet<>();
    private int remaining = 2;

    private boolean claim(String userId) {
        // TODO 在同一个 synchronized 块内检查重复和余量，再登记并扣减。
        throw new UnsupportedOperationException("TODO 一次提交领券结果");
    }

    public static void main(String[] args) throws Exception {
        CouponClaimExercise campaign = new CouponClaimExercise();
        CountDownLatch start = new CountDownLatch(1);
        FutureTask<Boolean> first = request(campaign, start);
        FutureTask<Boolean> second = request(campaign, start);
        start.countDown();
        int accepted = (ExerciseChecks.result(first) ? 1 : 0) + (ExerciseChecks.result(second) ? 1 : 0);
        ExerciseChecks.equal(1, accepted);
        ExerciseChecks.equal(true, campaign.claim("user-2"));
        ExerciseChecks.equal(false, campaign.claim("user-3"));
        ExerciseChecks.equal(0, campaign.remaining);
        ExerciseChecks.equal(2, campaign.claimed.size());
        System.out.println("验收通过，同一用户只领一次，两份优惠券分给两个用户");
    }

    private static FutureTask<Boolean> request(CouponClaimExercise campaign, CountDownLatch start) {
        return ExerciseChecks.background(() -> {
            ExerciseChecks.await(start);
            return campaign.claim("user-1");
        });
    }
}
