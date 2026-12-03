# 09 · Semaphore、CountDownLatch与CyclicBarrier源码

## 从业务问题出发

一次批量入库涉及三种协调。限制同时使用扫描仪的人数，等一批货物检查结束，安排每轮对账人员一起提交。

## 核心知识点

- **先看等待条件。** Semaphore 要等剩余许可足够。门闩要等计数第一次降到 0。栅栏要等当前这一代最后一人到达。
- **Semaphore 和门闩复用 AQS 共享模式。** 获取许可用 CAS 扣减，释放用 CAS 增加，并可尝试唤醒其他人。门闩只在计数从 1 到 0 时宣告共享释放成功。
- **栅栏要区分轮次。** `CyclicBarrier` 用锁、条件、剩余人数和 Generation。最后到达者执行可选动作，更新轮次并唤醒其他人。等待者要能分辨自己的代是正常结束还是已破损。
- **读源码时找谁改变状态。** 许可归还后可以再取，门闩开放后持续通过，栅栏开放后重置为下一轮。相同的阻塞外观背后有不同的生命周期。

## 业务学习代码

**怎么做**  扫描仪用 `Semaphore` 管可借许可，批次结束用 `CountDownLatch` 看剩余数量，重复对账用 `CyclicBarrier` 记录轮次。用三个短实验分别观察状态变化。

**会踩的坑**  用门闩为扫描仪计数时，归零后无法再关上。用固定栅栏替代单向结束通知时，协调者也容易被错误地算入参与者。

**什么时候用**  这三种工具用于单进程线程协调。提前约定超时、中断和失败后的收尾。等待多轮时要明确参与者是否一直固定。

**运行与观察**  在 IDEA 运行 `main`。归还后可用许可回到 1，门闩计数到零后保持打开，同一栅栏完成两轮。 [SynchronizersStudyDemo.java](SynchronizersStudyDemo.java)

**改一处再运行**  连续多调一次 `countDown()`，再测门闩。归还 Semaphore 许可后再取一次，比较状态能否回到初始阶段。

## 原有课程代码怎么读

- 比较两个可同时通过的许可与一个许可模拟互斥。跟踪归还动作，许可本身可以由别的线程归还，业务要明确配对规则。 [SemaphoreDemo](lock/SemaphoreDemo.java)、[SemaphoreByLockDemo](lock/SemaphoreByLockDemo.java)

- 分别用 begin 放行和 end 等待结束。看清每次 countDown 属于哪一个门闩，只有计数到 0 的那个门闩才会开放。 [CountDownLatchDemo](lock/CountDownLatchDemo.java)

- 参与者靠 await 在同一轮汇合。对照 parties 数量和可选汇总动作，理解最后到达者何时触发动作。 [CyclicBarrierDemo](lock/CyclicBarrierDemo.java)

## 动手练习

两个文件上传完成后，系统才生成搜索索引和回执。每个上传线程独立发送完成信号。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch09/09-Semaphore%E3%80%81CountDownLatch%E4%B8%8ECyclicBarrier%E6%BA%90%E7%A0%81-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
