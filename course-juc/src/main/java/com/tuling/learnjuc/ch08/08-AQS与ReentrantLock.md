# 08 · AQS与ReentrantLock

这一章按四步读。内容依据图灵讲义《深入理解 AQS 之独占锁 ReentrantLock 源码分析》。显式锁那一层先会用这把锁，这一篇再看它为什么能排队、重入和唤醒。

## 承上启下

已经会用 `ReentrantLock`，也知道 CAS 失败后要重试。新问题是：超时、重入和唤醒靠什么排队，被叫醒为什么还不等于已经拿到锁。为了把「改一个整数」和「失败了去睡觉」分成框架，引出 AQS。

## 业务问题

商品目录刷新只能有一条任务在处理。刷新方法内部还要调用索引更新，索引更新也要求当前线程持有同一把锁。后来的任务可以等一段时间，但不能插进前一条任务的中间。手写一个“谁拿到了锁”的布尔值，解决不了等待者如何睡觉、被叫醒后如何再试。

## 1. 是什么

### 先用白话说

管程是 Java 同步的设计思想：用状态和条件把线程的等待收进一个对象。AQS 是实现这种同步器的框架。它管一个整数 `state` 和一条等待队列；具体的锁自己解释 `state` 是什么意思。

### 它到底是什么

- **AQS**：`AbstractQueuedSynchronizer`。独占模式一次只让一个线程成功，共享模式可以让多个线程同时成功。
- **`state`**：原子整数。`ReentrantLock` 里 0 表示没人持有，大于 0 表示当前持有者加锁的次数。
- **CLH 队列**：获取失败的线程包装成节点，排成双向队列，然后挂起。
- **两种队列**：同步队列等锁，条件队列等 `Condition`。`await` 时线程会从持有锁变成在条件上等待。

`tryAcquire` 和 `tryRelease` 由子类实现。AQS 负责失败后的入队、`park`、唤醒和再次竞争。

### 它解决什么问题

它把“抢状态”和“抢不到就排队”分开。目录锁只需要用 CAS 把 0 改成 1，并记住持有者；其余等待交给 AQS。

```mermaid
flowchart TD
    A["请求锁"] --> B{"CAS 能否改到 state"}
    B -->|"能"| C["记录持有者"]
    B -->|"不能，但是我自己"| D["state 加一，重入"]
    B -->|"不能，是别人"| E["进入队列并挂起"]
    F["释放到 0"] --> G["唤醒后继，后继再抢"]
```

## 2. 为什么

### 没有它会怎样

只用管程里的 `synchronized`，进不去的线程会堵在监视器上，业务不容易写“最多等 50 毫秒”。自己用 `wait/notify` 写公平队列，要重新处理中断、唤醒丢失和节点顺序。AQS 把等候室做成框架，`ReentrantLock`、信号量和门闩都复用它。

### 它是怎么来的

讲义从管程讲到 AQS：状态用 `volatile` 的整数表达，修改靠原子类那一层的 CAS，失败后的线程用 `LockSupport.park/unpark` 休息和醒来。`ReentrantLock` 内部有公平和非公平两种同步器，差别主要在获取前要不要先看队列里有没有人。

### 和目录刷新的关系

第一层获取成功后记录当前线程。索引更新发现持有者就是自己，只把 `state` 加一。两次释放回到 0，下一条目录任务才可能进入。非持有者调用 `unlock` 应失败。

## 3. 怎么做

### 实现步骤

1. 同一份目录使用同一把 `ReentrantLock`。
2. 外层和内层都锁这把锁，利用重入把整段刷新包住。
3. 可以放弃的请求用带超时的 `tryLock`。没拿到就告诉调用方已有刷新在进行。
4. 每次成功的 `lock` 配一次 `unlock`，放在 `finally`。重入几次就释放几次。
5. 需要“目录已经刷新完”这种条件时，用这把锁新建 `Condition`，不要和别的锁混用。

### 最小代码

```java
if (!lock.tryLock(50, TimeUnit.MILLISECONDS)) {
    return false;
}
try {
    refreshCatalog();
    return true;
} finally {
    lock.unlock();
}
```

### 在本项目里看哪里

运行 [AqsStudyDemo.java](AqsStudyDemo.java)，看 `state` 怎样表示占用。`lock` 包里的 `ReentrantLockDemo` 对照普通加锁、`tryLock`、可中断加锁和 `Condition`。

### 先避开的坑

- 被 `unpark` 不等于已经拿到锁。醒来的节点还要再走一次获取。
- `state` 从 2 减到 1 时去唤醒别人。当前线程仍持有锁，要减到 0 才算释放。
- 不带时间的 `tryLock()` 会先抢一次，语义上允许插队，不能把它当成公平获取。

## 4. 深入理解

### 执行流程

非公平锁的线程进来先 CAS。失败才入队。公平锁还要看前面有没有节点。头结点表示当前持有者或哨兵，释放时从队列里找后继并 `unpark`。后继被取消时，要沿着队列找到有效节点。`Condition.await` 完全释放重入次数，进入条件队列；被 `signal` 后回到同步队列，重新获取锁，恢复原来的重入次数。

### 原理讲到能用的深度

AQS 不规定 `state` 的业务含义。独占锁用 0 和持有次数；下一层的信号量用它表示剩余许可，门闩用它表示剩余任务。读源码时先看子类的 `tryAcquire`，再看 AQS 的 `acquireQueued`。不要从 `park` 那一行倒着猜业务。

讲义里基于 AQS 实现一把独占锁，核心就是：CAS 把状态从 0 改成 1，记录线程；释放时只有持有者能把状态改回 0。`ReentrantLock` 在此之上增加了重入、公平策略和条件队列。

### 优点和代价

等待可以超时、可以响应中断，条件也可以分成多个。代价是必须手写 `unlock`。`state` 读错就会把“还重入着”误判成“可以唤醒下一个人”。

### 和相近写法对比

| 能力 | `synchronized` | `ReentrantLock` |
| --- | --- | --- |
| 互斥、重入、可见性 | 有 | 有 |
| 超时和等待中断 | 不走这套 API | `tryLock`、`lockInterruptibly` |
| 多个条件 | 一个对象一个等待集合 | 多个 `Condition` |
| 释放 | 离开代码块自动释放 | 必须成对 `unlock` |
| 队列 | JVM 管 Monitor | AQS 的同步队列 |

### 常见问题

**公平锁是不是严格按调用顺序？** 已经在队列里的线程按顺序被唤醒，但每次醒来仍要成功执行获取。线程被中断或超时离开后，顺序会变化。

**为什么用双向队列？** 取消节点和寻找后继时需要看前驱。入队用 CAS 挂到尾部，避免入队本身再加一把锁。

**自己写同步器要改 AQS 的哪些方法？** 独占锁至少实现 `tryAcquire` 和 `tryRelease`。排队和挂起不要重写一遍。

## 学完这一章

能说出 `state` 在这把锁里是持有次数，减到 0 才唤醒别人，醒来的线程还要再抢一次。

下一层：回到 [JUC 工具](../ch07/07-JUC工具与业务协调.md) 读信号量、门闩和栅栏，再读 [同步器源码](../ch09/09-Semaphore、CountDownLatch与CyclicBarrier源码.md)。

## 对照原课程代码

- 用 LockSupport 的两步配对观察线程停车和唤醒，这是 AQS 等待路径的底层机制之一。使用许可时仍要检查业务条件。 [ParkAndUnparkDemo](lock/ParkAndUnparkDemo.java)

- 示例锁把获取和释放策略交给 AQS，入口用它触发实际竞争。对照 getState、CAS 与唤醒返回值。 [TulingLock](lock/TulingLock.java)、[ReentrantLockDemo1](lock/ReentrantLockDemo1.java)

- 用可重入锁保护共享操作，观察持锁线程能否再次进入。锁住整个业务修改，并在 finally 配对释放。 [ReentrantLockDemo](lock/ReentrantLockDemo.java)、[ReentrantLockDemo2](lock/ReentrantLockDemo2.java)

- 用两个 Condition 分别等待队列非空与非满。把同一批等待者按条件分组，减少无效唤醒。 [ReentrantLockDemo3](lock/ReentrantLockDemo3.java)

- 比对普通获取、限时获取和竞争情况。检查获取成功分支，拿到锁才进临界区，失败或超时交给业务返回或重试。 [ReentrantLockDemo5](lock/ReentrantLockDemo5.java)、[ReentrantLockDemo6](lock/ReentrantLockDemo6.java)、[ReentrantLockDemo7](lock/ReentrantLockDemo7.java)、[ReentrantLockTryLockDemo](lock/ReentrantLockTryLockDemo.java)

- 观察 await、signal 与重新获取锁的顺序。通知发出后，如果发送方仍持锁，等待者要等对方退出才能继续。 [ConditionDemo](lock/ConditionDemo.java)、[ConditionDemo2](lock/ConditionDemo2.java)

## 动手练习

目录更新会调用索引更新，两个方法都要求当前线程持有同一把锁。其他线程不能在中间插进来。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch08/08-AQS%E4%B8%8EReentrantLock-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
