package com.tuling.myjuc.ch04;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;

public class SeatReservationExercise {
    private final AtomicInteger remaining = new AtomicInteger(3);

    private boolean reserve(int seats) {
        if (seats <= 0) {
            throw new IllegalArgumentException("座位数量必须为正数");
        }
        // TODO 读取余量，检查能否满足，再用 CAS 提交。失败后重新计算。
        int i = remaining.get();
        while (i >= seats) {
            if (remaining.compareAndSet(i, i - seats)) {
                return true;
            }
            i = remaining.get();
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        SeatReservationExercise booking = new SeatReservationExercise();
        CountDownLatch start = new CountDownLatch(1);
        FutureTask<Boolean> web = attempt(booking, start);
        FutureTask<Boolean> app = attempt(booking, start);
        start.countDown();
        int accepted = (ExerciseChecks.result(web) ? 1 : 0) + (ExerciseChecks.result(app) ? 1 : 0);
        ExerciseChecks.equal(1, accepted);
        ExerciseChecks.equal(1, booking.remaining.get());
        ExerciseChecks.equal(true, booking.reserve(1));
        ExerciseChecks.equal(false, booking.reserve(1));
        System.out.println("验收通过，两个请求各订两张时只有一个成功");
    }

    private static FutureTask<Boolean> attempt(SeatReservationExercise booking, CountDownLatch start) {
        return ExerciseChecks.background(() -> {
            ExerciseChecks.await(start);
            return booking.reserve(2);
        });
    }
}
