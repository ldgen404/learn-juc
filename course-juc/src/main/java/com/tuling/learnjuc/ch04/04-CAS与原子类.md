# 04 · CAS与原子类

这一章按四步读。内容依据图灵讲义《深入理解 CAS & Atomic 原子操作类详解》。CAS 不只出现在计数器里，AQS 和 `ConcurrentHashMap` 也用它竞争状态。

## 承上启下

已经知道 `volatile` 只管别人看得见，ThreadLocal 只管各记各的数据。新问题是：库存这个数大家要一起改，`i++` 仍会互相覆盖，而把整段业务都放进锁里又太重。为了让「还是不是刚才的旧值」和「写成新值」成为一步，引出 CAS 和原子类。

## 业务问题

多个线程同时给一个计数加一，或者同时扣座位。`count++` 实际是读旧值、加一、写回。两个线程读到同一个旧值，再各写一次，其中一次更新就丢了。票务里两个人都按“还剩 3 张”去扣，也可能把另一次扣减覆盖掉。

## 1. 是什么

### 先用白话说

CAS 是比较并交换。提交时先看内存里的值是不是仍等于刚才读到的预期值；是，才换成新值。这三步要一次完成，中间不能插入别人的成功修改。

### 它到底是什么

- **CAS**：Compare And Swap。输入是预期旧值和新值，成功返回真，失败表示预期已经过期。
- **Unsafe 与字段偏移**：`AtomicInteger` 里的 `valueOffset` 是 `value` 字段的内存偏移。静态代码块通过 `Unsafe.objectFieldOffset` 得到它，CAS 才能定位到这个整数。
- **原子类**：讲义分成基本类型、数组、引用、字段更新器和累加器。`AtomicInteger`、`AtomicLong`、`AtomicBoolean` 改一个值；数组类只保证一个下标；`AtomicReference` 替换整个引用；`AtomicIntegerFieldUpdater` 更新对象里符合条件的 `volatile int` 字段。

失败不是抛异常。调用方要重读当前值，重新计算，再决定试一次还是放弃。

### 它解决什么问题

它让一个变量上的读改写不再被拆开。两个线程不能都基于同一个旧余量写出各自的新值。

```mermaid
flowchart TD
    A["读到预期值"] --> B["算出新值"]
    B --> C{"内存里仍是预期值吗"}
    C -->|"是"| D["交换成功"]
    C -->|"否"| E["失败，重读"]
```

## 2. 为什么

### 没有它会怎样

普通自增在多线程下结果不稳定。用 `synchronized` 可以包住整段加一，但一个热点计数也会让所有线程在同一把锁上排队。讲义把 CAS 当作很多并发类的底层动作，而不是只给业务写一个 `synchronized`。

### 它是怎么来的

CPU 提供把比较和写入连在一起的原子指令。Java 用 `Unsafe` 调用它，原子类再把偏移、循环和失败处理包起来。业务代码优先用原子类，而不是到处写 `Unsafe`。

### 和前后章节的关系

ThreadLocal 那一层隔离的是每条线程自己的数据，不保护共享余量。管程保护一组必须一起成立的条件。这里先把「预期值不对就失败」学清楚，下一层 AQS 才会用同一种 CAS 去改 `state`。

## 3. 怎么做

### 实现步骤

1. 共享整数用 `AtomicInteger`，不要用普通 `int` 再自己加锁，除非一次业务要改多个字段。
2. 读出旧值，判断业务是否还成立，再用 `compareAndSet(oldValue, newValue)`。
3. 返回 `false` 就重读。库存不够时停止，不要无限用第一次的旧值重试。
4. 发消息、记审计放在成功之后。CAS 循环可能算多次。
5. 需要知道值曾经被改过又改回来时，用 `AtomicStampedReference` 同时比较引用和版本号。

### 最小代码

```java
int oldValue = seats.get();
if (oldValue >= 2 && seats.compareAndSet(oldValue, oldValue - 2)) {
    return true;
}
```

真实扣减要把读、判断、CAS 放进循环。`incrementAndGet` 这类方法内部已经带了重试。

### 在本项目里看哪里

运行 [CasStudyDemo.java](CasStudyDemo.java)。过期提交失败，重读后扣减成功。引用从 A 变到 B 再变回 A 时，旧版本不能再提交。`atomic` 包里还有 `AtomicInteger`、数组、字段更新器、ABA 和 `LongAdder` 的原示例。

### 先避开的坑

- 先 `get()`，最后用普通 `set()` 覆盖。这已经不是 CAS。
- 字段更新器修改的字段必须是目标对象里可见的 `volatile` 字段，类型也要匹配。它不能改静态字段或任意类型。
- 只替换对象引用，随后又改对象内部字段。引用交换是原子的，内部后来的修改不是。

## 4. 深入理解

### 执行流程

线程把预期值交给 CAS。底层保证检查和写入之间，别的线程不能插进一次成功修改。失败线程不会因此睡在一把锁上，它立刻知道失败。冲突很高时，大量线程反复重试会占 CPU。

### 原理讲到能用的深度

ABA 是值从 A 变成 B，又变回 A。只比较数值时，CAS 仍会成功，中间的变化被藏起来。讲义的解决办法是带上版本号：`AtomicStampedReference` 同时看引用和戳记。只需要“是否动过”时用 `AtomicMarkableReference`。

`LongAdder` 用来缓解高并发下 `AtomicLong` 自旋在同一个格子上的瓶颈。它把写入分散到多个 cell，最后 `sum()`。写入还没结束时，求和看到的是各格当时的进度，适合统计，不适合做严格扣库存。

### 优点和代价

竞争不激烈时，失败方直接重试，不必让所有线程排队。代价是 CAS 一次只覆盖放进同一次比较的那个值。“库存够并且这个用户没领过”要用锁或一次替换整个不可变快照，单次整数 CAS 表达不了。

### 和相近写法对比

| 类 | 讲义中的用途 |
| --- | --- |
| `AtomicInteger` | 单个计数的原子更新 |
| `AtomicIntegerArray` | 某个下标上的原子更新 |
| `AtomicReference` | 整体替换一个对象 |
| `AtomicIntegerFieldUpdater` | 更新已有类里的 volatile 整数字段 |
| `LongAdder` | 高并发累加，降低同一个值上的自旋 |

### 常见问题

**`volatile` 能代替 CAS 吗？** 不能。它保证读到发布后的值，不把读、改、写粘成一步。那是前面 `volatile` 那一层的边界。

**CAS 失败要抛异常吗？** 座位竞争失败通常是“这次没订到”或再读一次，不是程序写错。

**为什么原子类里能看到 Unsafe？** 因为 Java 需要字段偏移才能对指定内存做 CAS。业务层停在 `compareAndSet` 即可。

## 学完这一章

能在 `compareAndSet` 失败后重读，能说明一次 CAS 只管一个值。一组条件仍然要退回锁。

下一层：[显式锁 ReentrantLock](../ch07/07-JUC工具与业务协调.md)。先只读这把锁，信号量和门闩先不要读。

## 对照原课程代码

- 从 Unsafe 的字段位置和 CAS 调用观察底层比较更新。业务优先使用 Atomic 类表达原子操作，避免与 JVM 内部实现绑定。 [CASTest](atomic/CASTest.java)

- 比较原子自增与普通读改写，并观察原子操作读回的是旧值还是新值。用总量和单次返回值区分两类验证。 [AtomicDemo](atomic/AtomicDemo.java)、[AtomicIntegerTest](atomic/AtomicIntegerTest.java)

- 分别更新单个数组位置和对象字段。应用在状态分布于多个位置或大量对象时，仍需明确每次原子更新的边界。 [AtomicIntegerArrayTest](atomic/AtomicIntegerArrayTest.java)、[AtomicIntegerFieldUpdaterTest](atomic/AtomicIntegerFieldUpdaterTest.java)

- 交换 User 引用。适合整体发布对象状态，引用原子更新不负责保护对象内部后来发生的修改。 [AtomicReferenceTest](atomic/AtomicReferenceTest.java)

- 先观察值回到原样时单值比较可能成功，再看版本号怎么揭示中间更新。对照每次 CAS 使用的期望版本。 [ABATest](atomic/ABATest.java)、[AtomicStampedReferenceTest](atomic/AtomicStampedReferenceTest.java)

- 比较多线程竞争下分散写入和直接更新同一计数器。LongAccumulator 用指定累积规则做归约，结果在任务收尾后读取较容易校验。 [LongAdderTest](atomic/LongAdderTest.java)、[LongAccumulatorTest](atomic/LongAccumulatorTest.java)

## 动手练习

活动还剩三张票。网页和 App 分别发来一个请求，各想订两张。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch04/04-CAS%E4%B8%8E%E5%8E%9F%E5%AD%90%E7%B1%BB-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
