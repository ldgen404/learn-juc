# 17 · CPU缓存与Disruptor环形队列

## 从业务问题出发

订单事件进入进程内的流水线。每条消息都分配和回收新对象会增加内存开销，所以希望循环复用少量槽位。

## 核心知识点

- **CPU 以缓存行协调共享。** 不同线程写的两个字段落在同一缓存行时，也会导致对方缓存副本失效，形成伪共享。MESI 用四种状态跟踪一条缓存行的共享与修改情况。
- **序号属于逻辑位置，下标属于物理槽位。** 对二次幂容量用 `sequence & (capacity - 1)` 取下标。相同下标对应多个逻辑轮次。
- **写完才发布，读完才归还。** 生产端根据消费进度确认槽位可复用，领取可写序号，数据准备好后发布。消费端先看到发布序号再读取。消费完成后更新进度，允许生产端复用。
- **区分生产端和等待策略。** 单生产者可以简化领号。多个生产者可能按不同顺序领号和发布，消费者只能跨过连续就绪的一段。忙等和阻塞会在 CPU 占用与响应延迟间作取舍。

## 业务学习代码

**怎么做**  用容量为 4 的 Disruptor 环。先领取递增序号，写入已经分配的事件，再公开序号。消费端每次读值并推进处理进度，生产端凭进度判断槽位能否复用。

**会踩的坑**  只用数组下标无法区分转了第几圈。发布后才填字段会让消费者拿到旧数据。在别处长期保存复用对象的引用，会观察到后续事件覆盖它。

**什么时候用**  用于吞吐和分配都值得优化的进程内事件交接。根据 CPU 预算选择等待策略。任务要跨进程或要持久化时，按可靠性要求选消息基础设施。

**运行与观察**  在 IDEA 运行 `main`。8 条订单事件映射到 4 个槽位。生产序号一直递增，实际下标不断回绕，消费者仍依次收到 1 到 8。 [DisruptorStudyDemo.java](DisruptorStudyDemo.java)

**改一处再运行**  用纸算第 4、5 个序号对应的下标，再对照输出。想想消费者还在读第一个事件时，为什么生产者必须等才可以复用对应位置。

## 原有课程代码怎么读

- 多个线程写各自字段，对比布局变化可能产生的缓存行争用。观察受 JVM 参数、CPU 和预热影响，单次速度差需要重复测量。 [FalseSharingTest](jmm/FalseSharingTest.java)

- 比较 RingBuffer、事件消费者和多条处理流水线的组装。先找生产者类型、等待策略、消费者关系，再看关闭流程。 [DisruptorDemo](disruptor/DisruptorDemo.java)、[DisruptorDemo2](disruptor/DisruptorDemo2.java)、[DisruptorDemo3](disruptor/DisruptorDemo3.java)

- 工厂创建复用的事件槽，事件对象只是业务字段载体。消费者如果需要把结果转给其他线程，按需复制值。 [OrderEventFactory](disruptor/event/OrderEventFactory.java)、[OrderEvent](disruptor/event/OrderEvent.java)

- 跟踪领取序号、填写事件、发布、消费四步。处理进度决定生产者何时可以绕回同一个槽。 [OrderEventProducer](disruptor/producer/OrderEventProducer.java)、[OrderEventHandler](disruptor/consumer/OrderEventHandler.java)

## 动手练习

采样线程把应用延迟交给统计线程。容量是 4，仅有一条写线程和一条读线程。满时直接拒收，空时返回空。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch17/17-CPU%E7%BC%93%E5%AD%98%E4%B8%8EDisruptor%E7%8E%AF%E5%BD%A2%E9%98%9F%E5%88%97-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
