package com.tuling.learnjuc.ch06;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * <p><strong>需求背景</strong> 两条导入线程处理同一个门店的订单。每次导入都记录两条处理计数，两条线程对同一个数写 ++ 会互相覆盖。</p>
 * <p><strong>设计理由</strong> 给计数器一把私有且固定的监视器锁。外层导入动作在锁内完成，内部复用同样持锁的计数方法，顺便观察同一线程重入。</p>
 * <p><strong>直接写的后果</strong> 直接使用 value++ 会把旧值的读取、加一和写回拆开。每条路径用不同的锁时，两条线程仍然可以一起改同一份数据。</p>
 * <p><strong>适用场景</strong> 用于同一 JVM 内保护短小的读改写和多字段不变量。把数据库、HTTP 或耗时计算放在临界区外，缩短其他线程等锁的时间。</p>
 */
public class SynchronizedStudyDemo {
    private static class ImportCounter {
        private final Object monitor = new Object();
        private int importedRows;

        void recordTwoImportedRows() {
            synchronized (monitor) {
                // 进入内部方法后再次获取同一个监视器。synchronized 允许持有者重入。
                increment();
                increment();
            }
        }

        private void increment() {
            synchronized (monitor) {
                // 自增包含读、加、写，三个步骤都在锁内。
                importedRows++;
            }
        }

        int importedRows() {
            synchronized (monitor) {
                // 用同一监视器读取，能看见此前解锁的线程写入的值。
                return importedRows;
            }
        }
    }

    public static void main(String[] args) throws Exception {
        ImportCounter counter = new ImportCounter();
        Runnable add = () -> {
            for (int i = 0; i < 1000; i++) {
                counter.recordTwoImportedRows();
            }
        };
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(add);
            Future<?> second = executor.submit(add);
            first.get(2, TimeUnit.SECONDS);
            second.get(2, TimeUnit.SECONDS);
            if (counter.importedRows() != 4000) {
                throw new IllegalStateException("计数有误 " + counter.importedRows());
            }
            System.out.println("两个线程累计 " + counter.importedRows());
        } finally {
            executor.shutdownNow();
        }
    }
}
