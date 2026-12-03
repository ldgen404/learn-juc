package com.tuling.myjuc.ch12;

import com.tuling.myjuc.ExerciseChecks;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class LabelQueueExercise {
    private final String[] labels = new String[2];
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition notEmpty = lock.newCondition();
    private final Condition notFull = lock.newCondition();
    private int readIndex;
    private int writeIndex;
    private int size;

    private void put(String label) throws InterruptedException {
        Objects.requireNonNull(label);
        lock.lockInterruptibly();
        try {
            // TODO 1 满时等空位。填槽、移动写下标、更新数量，再通知消费者。
            throw new UnsupportedOperationException("TODO 1 入队标签");
        } finally {
            lock.unlock();
        }
    }

    private String take() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            // TODO 2 空时等标签。取出并清槽、移动读下标、更新数量，再通知生产者。
            throw new UnsupportedOperationException("TODO 2 出队标签");
        } finally {
            lock.unlock();
        }
    }

    public static void main(String[] args) throws Exception {
        ExerciseChecks.result(ExerciseChecks.background(() -> {
            runChecks();
            return null;
        }));
        System.out.println("验收通过，满时等空位，空时等标签，回绕后仍按顺序取出");
    }

    private static void runChecks() throws Exception {
        LabelQueueExercise queue = new LabelQueueExercise();
        queue.put("A");
        queue.put("B");
        CountDownLatch producerReady = new CountDownLatch(1);
        FutureTask<Void> produce = ExerciseChecks.background(() -> {
            producerReady.countDown();
            queue.put("C");
            return null;
        });
        ExerciseChecks.await(producerReady);
        ExerciseChecks.equal(false, produce.isDone());
        ExerciseChecks.equal("A", queue.take());
        ExerciseChecks.result(produce);
        ExerciseChecks.equal("B", queue.take());
        ExerciseChecks.equal("C", queue.take());
        CountDownLatch consumerReady = new CountDownLatch(1);
        FutureTask<String> consume = ExerciseChecks.background(() -> {
            consumerReady.countDown();
            return queue.take();
        });
        ExerciseChecks.await(consumerReady);
        ExerciseChecks.equal(false, consume.isDone());
        queue.put("D");
        ExerciseChecks.equal("D", ExerciseChecks.result(consume));
    }
}
