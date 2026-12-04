# 09 · Semaphore、CountDownLatch与CyclicBarrier源码

这一章按四步读。内容依据图灵讲义《Semaphore 源码分析》《CountDownLatch 源码分析》和《CyclicBarrier 的源码分析》。第 7 章已经会用它们，这一章只追一个问题：那个整数谁来改，改完谁被叫醒。

## 业务问题

批量入库同时有三种等待。扫描仪只能借出有限个许可；一批货物全部检查完才能汇总；每一轮对账的人都到齐后一起提交，下一轮还要再来。三个 `await` 看起来像，生命周期不一样。

## 1. 是什么

### 先用白话说

`Semaphore` 和 `CountDownLatch` 把条件放进 AQS 的 `state`。`CyclicBarrier` 要区分这一轮和下一轮，所以自己用锁、条件队列和代次，没有直接套用同一个共享获取方法。

### 它到底是什么

- **Semaphore**：`state` 是剩余许可。获取时 CAS 扣减，释放时 CAS 增加。公平和非公平的差别在于获取前要不要先排队。
- **CountDownLatch**：`state` 是还差几个 `countDown`。内部的 `Sync` 使用共享模式。`await` 在计数没到 0 时失败并进入队列；`countDown` 调用 `releaseShared(1)`。
- **CyclicBarrier**：字段里有参与人数、还没到的人数、当前 `Generation` 和一把 `ReentrantLock`。最后到达的线程负责开闸。

共享模式和独占模式不同。独占锁通常只确定一个后继；许可或门闩打开时，可能有多个等待者都满足条件，唤醒要沿着队列传播。

### 它解决什么问题

它解释第 7 章里“用完归还”“打开后一直开着”“放开后进入下一轮”这三句分别对应哪一次状态修改。

```mermaid
flowchart LR
    S["许可减一，用完再加"] --> S2["可以再借"]
    L["门闩减到 0"] --> L2["之后一直通过"]
    B["最后一人到达"] --> B2["换一代，人数重置"]
```

## 2. 为什么

### 没有它会怎样

三个场景都写成第 1 章的 `ready`，就会混掉三种规则。栅栏如果做成门闩，第二轮对账会发现门已经开着，人还没到齐就提交。许可如果减完不增加，扫描仪再也不会被借出。

### 它是怎么来的

第 8 章留下了 AQS 的 `state` 和共享释放。信号量和门闩只是给这个整数不同的含义。栅栏的参与者要整代一起走，还可能在最后一人身上执行汇总，所以讲义单独分析它的 `ReentrantLock` 和 `Condition`。

### 和上一章的关系

读源码时先找 CAS 修改 `state` 的位置，再看成功后有没有 `releaseShared` 或 `signalAll`。不要从线程挂起的那一行开始猜业务。

## 3. 怎么做

### 实现步骤

1. 读 `Semaphore.acquire`：许可够就 CAS 减，不够就入队。再读 `release`：CAS 加，并尝试唤醒。
2. 读门闩的 `countDown`：共享释放 1。只有计数从正数减到 0 的那次，才让等待者通过。
3. 读栅栏的 `await`：先拿锁，剩余人数减一。不是最后一人就在条件上等待；最后一人执行 `barrierAction`，换新的 `Generation`，再唤醒大家。
4. 用三个小例子分别观察，不要在同一个实验里同时改变许可、门闩和轮次。

### 最小代码

```java
public void countDown() {
    sync.releaseShared(1);
}
```

这是门闩把“完成一个任务”交给 AQS 的入口。真正把等待者放走的条件在 `tryReleaseShared`：减到 0 才返回成功。

### 在本项目里看哪里

运行 [SynchronizersStudyDemo.java](SynchronizersStudyDemo.java)，分别看扫描仪、批次门闩和重复对账。然后只对照 JDK 里上述三个方法，不要一次读完整份 AQS。

### 先避开的坑

- 门闩到 0 后继续 `countDown`，不能把已经打开的门重新关上。
- 栅栏人数和实际 `await` 的线程数不一致。少一个，这一代就停住。
- 最后一人的汇总动作抛异常。旧一代被标记为破损，等待者要能看出来这轮没有正常出发。
- 谁都可以 `release` 一个许可。把它当成有持有者的锁，会把别人的许可加乱。

## 4. 深入理解

### 执行流程

信号量获取失败的线程进入 AQS 队列，释放许可后后继重新尝试获取。门闩等待者获取的是共享状态，`state == 0` 时都能通过。栅栏等待者被唤醒后要检查自己记录的代次：代次正常变化就继续，代次已破损就不能把这次汇合当成功。

### 原理讲到能用的深度

讲义把构造函数也算进源码路径。门闩的初始计数在构造时写进 `state`，之后只减不重置。栅栏的构造函数记录 parties，每一轮剩余人数从 parties 重新开始。信号量的构造函数决定初始许可和是否公平。

`releaseShared` 成功后会传播唤醒，这是共享释放和独占释放最直观的差别。独占锁的一次释放通常只让一个后继成为持有者。

### 优点和代价

三个类把协议封装好了，业务不用自己维护队列。代价是状态机不同。只搜索 `await` 会漏掉真正改变生命周期的 `release`、`countDown` 和最后到达者。

### 和相近写法对比

| 工具 | 整数的含义 | 能否用同一个对象循环 |
| --- | --- | --- |
| `Semaphore` | 剩余许可 | 能，许可会加回来 |
| `CountDownLatch` | 剩余任务 | 不能重置 |
| `CyclicBarrier` | 当前轮还差几人 | 能，但要看代次 |
| `ReentrantLock` | 持有次数 | 释放到 0 后别人可获取 |

### 常见问题

**为什么门闩的释放参数是 1？** `countDown` 每次表示一个任务结束，共享释放的数量固定为 1，不是把计数直接设成 0。

**栅栏为什么不实现成 AQS 共享锁？** 它要在最后一人身上先执行业务动作，再整代放行，还要处理破损和换代。用锁加条件更直接。

**公平信号量公平在哪里？** 获取前先看队列里有没有人。非公平版本允许新来的线程直接 CAS，可能插队。

## 对照原课程代码

- 比较两个可同时通过的许可与一个许可模拟互斥。跟踪归还动作，许可本身可以由别的线程归还，业务要明确配对规则。 [SemaphoreDemo](lock/SemaphoreDemo.java)、[SemaphoreByLockDemo](lock/SemaphoreByLockDemo.java)

- 分别用 begin 放行和 end 等待结束。看清每次 countDown 属于哪一个门闩，只有计数到 0 的那个门闩才会开放。 [CountDownLatchDemo](lock/CountDownLatchDemo.java)

- 参与者靠 await 在同一轮汇合。对照 parties 数量和可选汇总动作，理解最后到达者何时触发动作。 [CyclicBarrierDemo](lock/CyclicBarrierDemo.java)

## 动手练习

两个文件上传完成后，系统才生成搜索索引和回执。每个上传线程独立发送完成信号。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch09/09-Semaphore%E3%80%81CountDownLatch%E4%B8%8ECyclicBarrier%E6%BA%90%E7%A0%81-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
