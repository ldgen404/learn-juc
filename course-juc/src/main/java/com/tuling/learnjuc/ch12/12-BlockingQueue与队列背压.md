# 12 · BlockingQueue与队列背压

## 从业务问题出发

仓库扫码比标签处理快。内存里只预留一个等待位置，已经有一张标签在等时，后续扫码需要明确的退让规则。

## 核心知识点

- **先选满或空时的行为。** `add/remove/element` 用异常表达失败。`offer/poll/peek` 返回特殊值。`put/take` 等待且能响应中断，限时 `offer/poll` 给等待一个上限。
- **环形数组有两个条件。** 空时消费者等 `notEmpty`，满时生产者等 `notFull`。在同一把锁里完成检查、修改、通知。醒来后重新检查。元素数区分下标相同的满与空。
- **不同队列做不同承诺。** ArrayBlockingQueue 容量固定。LinkedBlockingQueue 默认上限很大，业务可手动指定。SynchronousQueue 没有槽位，双方要碰面。PriorityBlockingQueue 按优先级，DelayQueue 等队首到期。
- **背压要传到调用者。** 先确定等待上限和饱和对策，再决定用哪个 API。阻塞队列没有统一的关闭方法，任务退出还要用中断、结束标记或外部生命周期管理。

## 业务学习代码

**怎么做**  用固定容量 `ArrayBlockingQueue`。希望立刻知道能否放入时用 `offer`。可以等待空位时用 `put`。消费者可以通过带超时的 `poll` 限制空等。

**会踩的坑**  让队列持续变长会提高等待时间和内存占用。遇到满队列却忽略 `offer` 的返回值，调用方可能误认为标签已被接收。

**什么时候用**  用于生产者和消费者速率不同、需要约束内存和等待时间的场景。业务可根据代价选限时等待、拒绝或限速。

**运行与观察**  在 IDEA 运行 `main`。队列满时立即 `offer` 失败，消费者取走 A 后，写者的 `put` 才能放入 B。空队列限时 `poll` 得到 `null`。 [BlockingQueueStudyDemo.java](BlockingQueueStudyDemo.java)

**改一处再运行**  让扫码接口改用限时 `offer`，在消费者取走旧标签前到达超时时间，预测调用方应该如何处理返回值。

## 原有课程代码怎么读

- 观察有限容量下的生产与消费。跟踪 offer/poll 超时，以及起停或结束标记如何避免线程一直等。 [QueueDemo](blockingqueue/QueueDemo.java)、[BlockingQueueExample](blockingqueue/BlockingQueueExample.java)

- 将生产者和消费者配成握手。流过的数据在双方碰面时交接，没有给未匹配的数据保留数组槽位。 [BlockingQueueDemo](blockingqueue/BlockingQueueDemo.java)、[SynchronousQueueDemo](blockingqueue/SynchronousQueueDemo.java)、[SynchronousQueueProducer](blockingqueue/SynchronousQueueProducer.java)、[SynchronousQueueConsumer](blockingqueue/SynchronousQueueConsumer.java)

- 对照需要配对的 put/take 和调用线程的执行顺序，找出为什么生产方会等不到消费方。故意演示阻塞。 [SynchronousQueueDeadlockDemo](blockingqueue/SynchronousQueueDeadlockDemo.java)

- 对比放入顺序和取得顺序，解释为什么实际先处理高优先级元素。等优先级需要自己定义第二比较键才能稳定排序。 [PriorityBlockingQueueDemo](blockingqueue/PriorityBlockingQueueDemo.java)

- 从延时数据对象到订单超时，顺着 getDelay 和排序比较找出何时可取。内存延时队列随进程退出而丢失。 [DelayQueueDemo](blockingqueue/DelayQueueDemo.java)、[DelayQueueExample](blockingqueue/DelayQueueExample.java)、[OrderDemo](blockingqueue/OrderDemo.java)

- 把请求放到有限缓冲内，用后续线程处理。先看入队失败会如何反馈，再看处理结果如何交回调用方。 [KillDemo](blockingqueue/KillDemo.java)、[FlowControl](blockingqueue/FlowControl.java)

- 按方法分别观察 API 的失败语义。`add` 在满队列时报异常，`put` 会等到有位置。课程测试里有刻意抛异常与等待的反例，逐个挑选运行。 [BlockingQueueTest](../../../../../../test/java/com/tuling/learnjuc/ch12/blockingqueue/BlockingQueueTest.java)

## 动手练习

标签打印机按顺序处理标签，缓冲区最多存两张。第三条打印请求需要等待。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch12/12-BlockingQueue%E4%B8%8E%E9%98%9F%E5%88%97%E8%83%8C%E5%8E%8B-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
