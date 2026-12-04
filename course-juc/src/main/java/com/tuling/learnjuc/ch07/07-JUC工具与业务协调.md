# 07 · JUC工具与业务协调

这一章按四步读。内容依据图灵讲义《JUC 并发同步工具类在大厂中应用实战》。先看业务是在独占、限流、等一组任务，还是在分阶段汇合，再选工具。

## 承上启下

**先读锁。** 已经会用 `synchronized`，也知道 CAS。新问题是：进不去的线程不能方便地只等 50 毫秒，也不能在等待时响应中断。为了把互斥做成可超时、可中断的锁，引出 `ReentrantLock`。这一遍读完就去看 AQS，不要接着读下面的工具。

**AQS 之后再读后半。** 已经知道 `state` 和等待队列。新问题是：业务并不总是独占，有时要限制同时人数，有时要等一组任务，有时要等这一轮人到齐。为了表达这些不同条件，引出信号量、门闩、栅栏、Exchanger 和 Phaser。

## 业务问题

讲义用电商里的几件真事区分工具。抢票要独占库存。数据库连接和在线用户数要限制同时进入的人数，超过就拒绝或等待。查询一个品类的最终价格时，活动规则、会员等级、商品套餐可以分头查，全部结束后再汇总。对账或批量计算则要同一轮的人到齐后再一起往下走。

本项目的图片网关是限流的缩小版：同一时刻只做一件事，第二个请求最多等 30 毫秒。地图坐标示例则是另一种协调，读的人很多，但经纬度必须来自同一次写入。

## 1. 是什么

### 先用白话说

这些类都在 `java.util.concurrent` 里，用来表达一种已经固定的协作，而不是每次都手写 `wait/notify`。

### 它到底是什么

| 工具 | 讲义中的问题 | 用完以后 |
| --- | --- | --- |
| `ReentrantLock` | 独占共享资源，可重入 | 必须 `unlock`，次数归零才给别人 |
| `Semaphore` | 同时只允许若干个许可 | 归还许可后别人可以再取 |
| `CountDownLatch` | 等一组子任务结束 | 减到 0 后一直开着 |
| `CyclicBarrier` | 固定人数到齐再一起出发 | 这一轮放开后可以进入下一轮 |
| `Exchanger` | 两个线程交换一份数据 | 必须成对到达 |
| `Phaser` | 每一阶段人数可以注册和注销 | 按阶段推进 |

`ReentrantLock` 可以公平或不公平。非公平允许新来的线程先试一次，讲义用买票插队来解释。`tryLock` 可以不等或只等一段时间。`lockInterruptibly` 在等待时响应中断。

### 它解决什么问题

管程里的 `synchronized` 能互斥，但不直接表达“最多 100 个在线用户”“等三个价格查询都返回”“这一批人到齐再提交”。工具把这些条件做成现成的等待。

```mermaid
flowchart TD
    A["先写业务句子"] --> B{"在限制什么"}
    B -->|"独占"| C["ReentrantLock"]
    B -->|"同时 N 个"| D["Semaphore"]
    B -->|"等这一批结束"| E["CountDownLatch"]
    B -->|"每轮到齐"| F["CyclicBarrier"]
```

## 2. 为什么

### 没有它会怎样

抢票如果只用普通字段，会出现超卖。在线用户如果没有许可数，请求会无限进入。商品价格如果主线程逐个查询活动、会员和套餐，三段耗时加在一起。用错工具也会错：把门闩当成每一批都能重置的栅栏，第二批会发现门已经开着。

### 它是怎么来的

这些工具大多建立在 AQS 上。这一遍先把 `ReentrantLock` 用会，下一篇再看队列和重入次数。信号量、门闩和栅栏等 AQS 看完再学，它们的源码用来追状态怎么变化。

### 和项目示例的关系

图片网关用一个许可表示“只能做一件事”。坐标读取不是讲义这章的主线，项目里用 `StampedLock` 先抄经纬度再校验，避免把两次定位拼成一个不存在的点。学完六个工具后，再把这个示例当成“读多写少时如何少用独占锁”。

## 3. 怎么做

### 实现步骤

1. 独占并且可能要超时，用 `ReentrantLock`。成功加锁后放进 `try/finally` 解锁。
2. 限制连接数或在线人数，用 `Semaphore`。`acquire` 成功才访问资源，`finally` 里 `release`。限时获取失败就拒绝，不能释放没拿到的许可。
3. 多个子任务并行，主流程等它们全部结束，用 `CountDownLatch`。每个子任务无论成功失败都要 `countDown`。
4. 固定数量的线程要分轮汇合，用 `CyclicBarrier`。构造时的人数必须等于实际调用 `await` 的人数。最后到达的人可以先执行一个汇总动作。
5. 两个线程交换缓冲区，用 `Exchanger`。一方迟到时要有超时。阶段人数会变化时再看 `Phaser`。

### 最小代码

```java
semaphore.acquire();
try {
    useConnection();
} finally {
    semaphore.release();
}
```

商品价格汇总则是：创建计数为 3 的门闩，三个查询各自结束后 `countDown`，汇总线程 `await`。

### 在本项目里看哪里

运行 [StampedLockStudyDemo.java](StampedLockStudyDemo.java)，看写之前留下的戳记为什么失效。抢票、连接池、门闩和栅栏在 `lock` 包的原示例里。本章练习用限时许可实现图片网关。

### 先避开的坑

- 许可泄漏。异常路径没有 `release`，可用名额会越来越少。
- 门闩已经到 0，还想用它等下一批。要新建门闩，或改用栅栏。
- 栅栏少来一个人。其他人会停在这一轮，直到中断、超时或这一代破损。
- 读锁还没释放就去申请写锁。先按工具的约定放下当前锁，再重试，并重新检查数据。

## 4. 深入理解

### 执行流程

`Semaphore.acquire` 扣减许可，不够就等待。`release` 增加许可并可能叫醒等待者。`CountDownLatch.await` 一直等到计数第一次变成 0。`CyclicBarrier.await` 减少剩余人数，最后一人执行可选动作、重置人数并唤醒同轮的人。`Exchanger` 让两个线程碰面，交换各自带来的数据。`Phaser` 用注册、到达、注销跟踪每一阶段还剩多少参与者。

### 原理讲到能用的深度

讲义把 `CyclicBarrier` 和 `CountDownLatch` 的差别概括成：门闩是一个或多个线程等另外一组任务，等完就结束；栅栏是一组线程互相等，等齐后一起出发，并且可以循环。栅栏的汇总动作抛异常时，这一轮会破损，等待者不能假装已经成功汇合。

`ReentrantLock` 的条件队列可以有多个，`await` 会先释放锁。这和管程里的 `wait` 类似，但锁和条件对象是分开的。公平锁按排队顺序来，非公平锁吞吐可能更高，等待时间不那么稳定。

### 优点和代价

业务句子能直接对应到类，代码比手写等待短。代价是规则不同，外观却都像 `await`。写很多、读也很多时，读写锁不一定比一把普通锁快。

### 和相近写法对比

| 场景 | 选择 | 不要选 |
| --- | --- | --- |
| 抢票、目录独占 | `ReentrantLock` 或 `synchronized` | 只用 volatile 标志 |
| 连接池、限流 | `Semaphore` | 一个不能归还的门闩 |
| 等子任务汇总价格 | `CountDownLatch` | 让主线程依次 `get` 每个任务 |
| 多轮同时出发 | `CyclicBarrier` | 复用已经打开的门闩 |
| 人数随阶段变化 | `Phaser` | 固定人数的栅栏 |

### 常见问题

**许可设成 1，是不是锁？** 很像互斥，但 Semaphore 不记录持有者，谁都可以释放。需要重入和所有权时用锁。

**公平锁为什么不总是更好？** 讲义用插队说明非公平可能让新线程直接成功，减少唤醒排队线程的开销。业务不能接受插队时才用公平锁。

**子任务失败还要 countDown 吗？** 要。否则汇总线程不知道这批已经结束，会一直等。

## 学完这一章

**只学完 ReentrantLock 时。** 能在 `finally` 里解锁，能说明 `tryLock` 失败就是没拿到锁。

下一层：[AQS 与 ReentrantLock 源码](../ch08/08-AQS与ReentrantLock.md)

**工具也会选了以后。** 能区分许可会归还、门闩打开后一直开着、栅栏按轮次重置。

下一层：[三个同步器的源码](../ch09/09-Semaphore、CountDownLatch与CyclicBarrier源码.md)

## 对照原课程代码

- 把许可和连接池中的可借资源配合。追踪借出、归还两步，避免可用许可与实际连接数不一致。 [SemaphoreDemo2](lock/SemaphoreDemo2.java)

- 比较单许可、公平获取以及登录数限制等用法。逐个找许可在哪取得、何时归还，这决定计数是不是代表实际在途资源。 [SemaphoreDemo3](lock/SemaphoreDemo3.java)、[SemaphoreDemo4](lock/SemaphoreDemo4.java)、[SemaphoreDemo5](lock/SemaphoreDemo5.java)、[SemaphoreDemo6](lock/SemaphoreDemo6.java)、[SemaphoreDemo7](lock/SemaphoreDemo7.java)

- 用门闩等待多个子任务，后一例用在商品相关任务。读 countDown 所在路径，失败也需要正常记录完成并传给汇总方。 [CountDownLatchDemo2](lock/CountDownLatchDemo2.java)、[CountDownLatchDemo3](lock/CountDownLatchDemo3.java)

- 用固定参与人数协调一轮或多轮工作。对照构造时 parties 与实际调用 await 的线程，人数或任务调度不匹配时会卡住这一轮。 [CyclicBarrierDemo2](lock/CyclicBarrierDemo2.java)、[CyclicBarrierDemo3](lock/CyclicBarrierDemo3.java)、[CyclicBarrierBatchProcessorDemo](lock/CyclicBarrierBatchProcessorDemo.java)

- 从交换简单数据到交换批处理缓冲。一个线程调用 exchange 时会等另一方，成对交接能让两个线程交替复用缓冲。 [ExchangerDemo](lock/ExchangerDemo.java)、[ExchangerDemo2](lock/ExchangerDemo2.java)、[ExchangerDemo3](lock/ExchangerDemo3.java)

- 用注册、到达和注销来跨过不同阶段。跟踪每阶段的参与者数量，剩余参与者才能决定下一步何时开始。 [PhaserDemo](lock/PhaserDemo.java)、[PhaserBatchProcessorDemo](lock/PhaserBatchProcessorDemo.java)

- Cache 给 Map 的 get 加读锁，给 put 和 clear 加写锁。ReadWriteLockExample 在持有写锁时调用也会取读锁的 read，运行时可观察这一条受支持的路径。 [Cache](readwritelock/Cache.java)、[ReadWriteLockExample](readwritelock/ReadWriteLockExample.java)

- 观察乐观读 stamp 与写锁。后者用坐标快照表达两个字段一起读，校验失败后要持锁重读。 [CacheStampedLock](readwritelock/CacheStampedLock.java)、[StampedLockTest](readwritelock/StampedLockTest.java)

- 读教学同步器中的 Sync 与 state，比较读、写状态怎么表达。对照 JDK 实现再理解重入、所有权和队列传播。 [TulingReadWriteLock](readwritelock/TulingReadWriteLock.java)

## 动手练习

图片服务把缩略图生成委托给一个只能做一件事的模拟网关。第二个请求最多等 30 毫秒。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch07/07-JUC%E5%B7%A5%E5%85%B7%E4%B8%8E%E4%B8%9A%E5%8A%A1%E5%8D%8F%E8%B0%83-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
