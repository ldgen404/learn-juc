# 06 · synchronized与共享状态

## 从业务问题出发

两条导入线程处理同一个门店的订单。每次导入都记录两条处理计数，两条线程对同一个数写 `++` 会互相覆盖。

## 核心知识点

- **先找必须一起成立的条件。** 对 `i++` 来说，读、加、写必须保护成一组。对发券来说，检查库存、检查是否已领、扣减和登记也属于一次提交。
- **再确认锁对象是谁。** 实例同步方法锁 `this`，静态同步方法锁 `Class`，同步块锁表达式得到的对象。读写同一状态的路径需要约定同一个锁对象。
- **锁同时处理互斥和可见性。** 退出同一监视器先行发生于随后进入。线程能反复取得自己已持有的监视器，退出最外层后其他线程才可进入。
- **实现细节按 JDK 版本读。** 同步块字节码使用 `monitorenter` 和 `monitorexit`，同步方法带标记。课程用 JDK 8 和 JOL 看 Mark Word、偏向与膨胀，具体布局和策略受 HotSpot 版本与启动参数影响。JIT 还能消除无法被其他线程观察到的锁。

## 业务学习代码

**怎么做**  给计数器一把私有且固定的监视器锁。外层导入动作在锁内完成，内部复用同样持锁的计数方法，顺便观察同一线程重入。

**会踩的坑**  直接使用 `value++` 会把旧值的读取、加一和写回拆开。每条路径用不同的锁时，两条线程仍然可以一起改同一份数据。

**什么时候用**  用于同一 JVM 内保护短小的读改写和多字段不变量。把数据库、HTTP 或耗时计算放在临界区外，缩短其他线程等锁的时间。

**运行与观察**  在 IDEA 运行 `main`。两条线程各处理 1000 次，每次写入 2 条，最终计数为 4000。外层进入监视器后，内层仍可进入同一把锁。 [SynchronizedStudyDemo.java](SynchronizedStudyDemo.java)

**改一处再运行**  把三个同步块的锁表达式临时改成 `Thread.currentThread()`。画出两条线程持有的不同锁，找出两次自增可能读到同一个旧值的时机。

## 原有课程代码怎么读

- 先定位各自的同步方法或同步块，再写下它们锁的是 this、Class 还是显式对象。用各线程的共享对象对照，判断会不会争同一把锁。 [SyncDemo](sync/SyncDemo.java)、[SyncDemo1](sync/SyncDemo1.java)、[SyncDemo2](sync/SyncDemo2.java)、[SyncDemo3](sync/SyncDemo3.java)

- 在同步边界内调用 wait 并观察其他线程是否能进入。wait 期间释放对应监视器，返回前重新获取。 [SyncWaitTest](sync/SyncWaitTest.java)、[WaitDemo](sync/WaitDemo.java)

- 用竞争线程观察内置监视器的进入顺序。一次输出仅反映该次调度，synchronized 的 API 不承诺公平 FIFO。 [SyncQModeDemo](sync/SyncQModeDemo.java)

- 围绕 JOL 对象头输出比较加锁前后和竞争下的状态，User 充当观察对象。适用 JDK 8 的相应锁配置。 [LockUpgrade](sync/LockUpgrade.java)、[LockEscalationDemo](sync/LockEscalationDemo.java)、[BiasedLockingTest](sync/BiasedLockingTest.java)、[User](sync/User.java)

- 分别观察对象布局和字节序。阅读对象头十六进制时，先弄清输出按哪种次序解释。 [ObjectTest](sync/ObjectTest.java)、[EndianTest](sync/EndianTest.java)

- 对照局部 StringBuffer 或可能逃逸的对象。先判断其他线程能否观察到对象，再结合 JIT 预热看锁消除的条件。 [EscapeTest](sync/EscapeTest.java)、[LockEliminationTest](sync/LockEliminationTest.java)

## 动手练习

活动发放两张优惠券，每个用户只能领一次。一个用户可能同时用 App 和网页点击领取。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch06/06-synchronized%E4%B8%8E%E5%85%B1%E4%BA%AB%E7%8A%B6%E6%80%81-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
