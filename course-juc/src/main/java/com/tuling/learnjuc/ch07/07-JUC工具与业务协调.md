# 07 · JUC工具与业务协调

## 从业务问题出发

配送地图需要频繁读取坐标，后台偶尔更新。经纬两个字段来自同一次定位，前端需要一起读取，避免混用两次定位的数据。

## 核心知识点

- **先问在限制什么或等什么。** `Semaphore` 管同一时刻有几件事在做。`CountDownLatch` 管还差几件事结束。`CyclicBarrier` 管本轮还有几位没到。
- **许可一定要配对。** 成功取得许可才进入业务，`finally` 负责归还。限时获取让调用方可以在饱和时结束等待。并发上限和每秒次数分别对应不同限流策略。
- **读写锁保护一组数据。** `ReentrantReadWriteLock` 允许多读或一写，读未命中后应释放读锁再尝试拿写锁，并二次检查。`StampedLock` 乐观读先取数据再校验，失败后重读。
- **动态人数和配对交接。** Phaser 允许分阶段注册和注销。Exchanger 让成对的线程交换一份数据或缓冲，一个参与者迟迟不到时要考虑超时或中断。

## 业务学习代码

**怎么做**  写入使用 `StampedLock` 写锁。读取先把两字段拿到局部变量，再校验 stamp。如果读取期间有写入，则重新持读锁读取。

**会踩的坑**  先校验、后读字段会让写线程插入校验与读取之间。对两个字段分开读取并返回，可能拼成业务上不存在的位置。

**什么时候用**  用于读多写少、待复制数据简单的状态快照。服务调用并发限制可用 `Semaphore`。等一批独立工作结束用门闩，分阶段汇合看参与者是否固定后再选栅栏或 Phaser。

**运行与观察**  在 IDEA 运行 `main`。写前留下的 stamp 应失效，当前坐标为 `(3, 4)`。跟踪乐观读取失败后回到读锁的分支。 [StampedLockStudyDemo.java](StampedLockStudyDemo.java)

**改一处再运行**  把 `validate` 放在读取坐标之前，在画出的执行顺序里插入一次写入，找出校验通过但读到变化数据的时机。

## 原有课程代码怎么读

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
