# 08 · AQS与ReentrantLock

## 从业务问题出发

商品目录刷新任务有时同时提交，针对同一份目录只允许一条任务在处理。后来的任务可以在一段时间内等待前一条释放。

## 核心知识点

- **`state` 由具体同步器解释。** AQS 提供队列和等待机制。简单独占锁用 0 和 1。`ReentrantLock` 的非零状态是当前持有者持锁的次数。
- **获取和释放会驱动等待队列。** `tryAcquire` 失败时 AQS 可让线程排队、挂起和重试。`tryRelease` 报告完全释放后，框架才有机会唤醒后继。被唤醒的线程还需竞争。
- **同线程可重入。** 第一层获取成功后记录持有者，内部再次加锁只增加次数。配对解锁，次数归零才交给别人。非持有者解锁应报告错误。
- **看清 API 承诺。** `lockInterruptibly()` 可响应中断，带超时 `tryLock` 控制最长等待，未限时 `tryLock()` 允许插队。`Condition.await()` 会释放独占锁，醒来并重新拿到锁后才继续。

## 业务学习代码

**怎么做**  示例把占用情况表示为 AQS 的 `state`，并通过 CAS 推选出一个持有者。AQS 负责竞争失败后的入队、等待与唤醒。释放时先清持有者，再让其他线程看到空闲。

**会踩的坑**  先读空闲再做普通写入时，多个竞争者可能同时以为自己拿到了锁。循环空转会让等待者一直消耗 CPU。发布空闲后再清持有者可能擦掉下一位刚写入的所有者。

**什么时候用**  需要理解锁组件为何能等待、超时和取消时适合读 AQS。业务代码直接使用成熟锁，只有同步状态或语义有明确特化需求时才考虑实现同步器。

**运行与观察**  在 IDEA 运行 `main`。先看到另一个线程排入 AQS 队列。释放后，它在超时前成功获取独占权。先理解这个流程，再读重入计数和 Condition。 [AqsStudyDemo.java](AqsStudyDemo.java)

**改一处再运行**  让持有者不释放，预测等待方何时结束。顺着 `tryAcquireNanos` 的超时值跟踪等待者的退出。

## 原有课程代码怎么读

- 用 LockSupport 的两步配对观察线程停车和唤醒，这是 AQS 等待路径的底层机制之一。使用许可时仍要检查业务条件。 [ParkAndUnparkDemo](lock/ParkAndUnparkDemo.java)

- 示例锁把获取和释放策略交给 AQS，入口用它触发实际竞争。对照 getState、CAS 与唤醒返回值。 [TulingLock](lock/TulingLock.java)、[ReentrantLockDemo1](lock/ReentrantLockDemo1.java)

- 用可重入锁保护共享操作，观察持锁线程能否再次进入。锁住整个业务修改，并在 finally 配对释放。 [ReentrantLockDemo](lock/ReentrantLockDemo.java)、[ReentrantLockDemo2](lock/ReentrantLockDemo2.java)

- 用两个 Condition 分别等待队列非空与非满。把同一批等待者按条件分组，减少无效唤醒。 [ReentrantLockDemo3](lock/ReentrantLockDemo3.java)

- 比对普通获取、限时获取和竞争情况。检查获取成功分支，拿到锁才进临界区，失败或超时交给业务返回或重试。 [ReentrantLockDemo5](lock/ReentrantLockDemo5.java)、[ReentrantLockDemo6](lock/ReentrantLockDemo6.java)、[ReentrantLockDemo7](lock/ReentrantLockDemo7.java)、[ReentrantLockTryLockDemo](lock/ReentrantLockTryLockDemo.java)

- 观察 await、signal 与重新获取锁的顺序。通知发出后，如果发送方仍持锁，等待者要等对方退出才能继续。 [ConditionDemo](lock/ConditionDemo.java)、[ConditionDemo2](lock/ConditionDemo2.java)

## 动手练习

目录更新会调用索引更新，两个方法都要求当前线程持有同一把锁。其他线程不能在中间插进来。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch08/08-AQS%E4%B8%8EReentrantLock-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
