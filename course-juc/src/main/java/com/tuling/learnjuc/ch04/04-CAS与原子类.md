# 04 · CAS与原子类

## 从业务问题出发

票务服务维护活动剩余座位数。两个购票请求基于同一个旧余量更新时，普通赋值可能覆盖另一笔扣减。

## 核心知识点

- **CAS 只让比较和更新成为一步。** 提交前先校验当前值是否仍等于预期。失败说明快照旧了，循环里要重读、重新检查，再计算新值。
- **副作用等成功以后再执行。** CAS 循环可能算多次。将发消息、记审计等动作放到成功分支，避免一次业务尝试产生多份副作用。
- **ABA 会隐藏变化历史。** A 被改为 B 再改回同一个 A 后，单值 CAS 仍可能成功。`AtomicStampedReference` 同时比较引用与版本号，`AtomicMarkableReference` 有一个布尔标志。
- **计数器按读取承诺选。** `AtomicInteger` 或 `AtomicLong` 适合单值原子更新。数组原子类管的是单个下标，字段更新器更新合规的 `volatile` 字段。`LongAdder` 分散高竞争写入，写入期间 `sum()` 可能看见各条更新进度不同的结果。

## 业务学习代码

**怎么做**  先记录读到的值，再让 `compareAndSet` 验证提交时仍然是这个值。失败后重读。示例还安排 A → B → A，用版本号识别这段历史。

**会踩的坑**  普通读改写可能覆盖别人的结果。只比较对象引用时，引用恢复到旧值会让旧操作看起来仍然有效。业务需要区分变化历史时，可把版本和引用一起更新。

**什么时候用**  适用于热点计数、单一状态和一个可整体替换的不可变快照。多个状态要一起成立时，选择能覆盖全部不变量的同步方式。

**运行与观察**  在 IDEA 运行 `main`。先用过期值尝试提交，返回 `false`。重读后扣减成功，两笔预订完成后剩余 1 个座位。引用再次是 A 时，用旧版本提交应失败。 [CasStudyDemo.java](CasStudyDemo.java)

**改一处再运行**  在第一次 CAS 前，写下预期余量和实际余量。运行后比较失败分支与最后的库存，理解为什么要重读再尝试。

## 原有课程代码怎么读

- 从 Unsafe 的字段位置和 CAS 调用观察底层比较更新。业务优先使用 Atomic 类表达原子操作，避免与 JVM 内部实现绑定。 [CASTest](atomic/CASTest.java)

- 比较原子自增与普通读改写，并观察原子操作读回的是旧值还是新值。用总量和单次返回值区分两类验证。 [AtomicDemo](atomic/AtomicDemo.java)、[AtomicIntegerTest](atomic/AtomicIntegerTest.java)

- 分别更新单个数组位置和对象字段。应用在状态分布于多个位置或大量对象时，仍需明确每次原子更新的边界。 [AtomicIntegerArrayTest](atomic/AtomicIntegerArrayTest.java)、[AtomicIntegerFieldUpdaterTest](atomic/AtomicIntegerFieldUpdaterTest.java)

- 交换 User 引用。适合整体发布对象状态，引用原子更新不负责保护对象内部后来发生的修改。 [AtomicReferenceTest](atomic/AtomicReferenceTest.java)

- 先观察值回到原样时单值比较可能成功，再看版本号怎么揭示中间更新。对照每次 CAS 使用的期望版本。 [ABATest](atomic/ABATest.java)、[AtomicStampedReferenceTest](atomic/AtomicStampedReferenceTest.java)

- 比较多线程竞争下分散写入和直接更新同一计数器。LongAccumulator 用指定累积规则做归约，结果在任务收尾后读取较容易校验。 [LongAdderTest](atomic/LongAdderTest.java)、[LongAccumulatorTest](atomic/LongAccumulatorTest.java)

## 动手练习

活动还剩三张票。网页和 App 分别发来一个请求，各想订两张。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch04/04-CAS%E4%B8%8E%E5%8E%9F%E5%AD%90%E7%B1%BB-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
