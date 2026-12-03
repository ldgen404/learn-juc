package com.tuling.learnjuc.ch07;

import java.util.concurrent.locks.StampedLock;

/**
 * <p><strong>需求背景</strong> 配送地图需要频繁读取坐标，后台偶尔更新。经纬两个字段来自同一次定位，前端需要一起读取，避免混用两次定位的数据。</p>
 * <p><strong>设计理由</strong> 写入使用 StampedLock 写锁。读取先把两字段拿到局部变量，再校验 stamp。如果读取期间有写入，则重新持读锁读取。</p>
 * <p><strong>直接写的后果</strong> 先校验、后读字段会让写线程插入校验与读取之间。对两个字段分开读取并返回，可能拼成业务上不存在的位置。</p>
 * <p><strong>适用场景</strong> 用于读多写少、待复制数据简单的状态快照。服务调用并发限制可用 Semaphore。等一批独立工作结束用门闩，分阶段汇合看参与者是否固定后再选栅栏或 Phaser。</p>
 */
public class StampedLockStudyDemo {
    private final StampedLock lock = new StampedLock();
    private int longitude;
    private int latitude;

    private void moveTo(int newLongitude, int newLatitude) {
        long stamp = lock.writeLock();
        try {
            // 两个字段构成一组数据，写入时一起持有写锁。
            longitude = newLongitude;
            latitude = newLatitude;
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    private int[] readLocation() {
        return readLocation(lock.tryOptimisticRead());
    }

    private int[] readLocation(long stamp) {
        int observedLongitude = longitude;
        int observedLatitude = latitude;
        // 先读完整快照再校验。返回 false 时，之前取到的字段可能属于不同批次。
        if (!lock.validate(stamp)) {
            stamp = lock.readLock();
            try {
                observedLongitude = longitude;
                observedLatitude = latitude;
            } finally {
                lock.unlockRead(stamp);
            }
        }
        return new int[]{observedLongitude, observedLatitude};
    }

    public static void main(String[] args) {
        StampedLockStudyDemo point = new StampedLockStudyDemo();
        // 先取旧 stamp，再执行一次写入，让校验失败可以稳定复现。
        long beforeWrite = point.lock.tryOptimisticRead();
        point.moveTo(3, 4);
        boolean oldStampValid = point.lock.validate(beforeWrite);
        int[] current = point.readLocation(beforeWrite); // 强制走校验失败后的读锁分支。
        int[] optimistic = point.readLocation();       // 没有新写入时可以直接通过校验。
        if (oldStampValid || current[0] != 3 || current[1] != 4
                || optimistic[0] != 3 || optimistic[1] != 4) {
            throw new IllegalStateException("坐标快照有误");
        }
        System.out.println("旧 stamp 有效 " + oldStampValid + "，当前点 (" + current[0] + ", " + current[1] + ")");
    }
}
