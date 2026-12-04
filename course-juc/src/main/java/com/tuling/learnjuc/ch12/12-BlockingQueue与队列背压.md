# 12 · BlockingQueue与队列背压

这一章按四步读。内容依据图灵讲义《阻塞队列 BlockingQueue 实战及其原理分析》。先分清普通队列和阻塞队列，再按容量、顺序和是否存放元素选择实现。

## 承上启下

已经会用条件等待，也会用并发容器保存数据。新问题是：容器不管一串任务的先后，也不管缓冲区只剩两个位置时，后来的请求应该等待还是立刻失败。为了把空、满、等待和拒绝收成队列方法，引出 BlockingQueue。

## 业务问题

仓库扫码比标签打印快。内存里只预留有限个等待位置，已经放满时，后面的扫码必须知道是等待、等一小会儿，还是立刻失败。讲义把这种生产者和消费者之间的缓冲区叫做阻塞队列：消费者来早了就等生产，生产者来多了就等消费。

## 1. 是什么

### 先用白话说

队列从一端放入、另一端取出，通常先放入的先取出。阻塞队列在空或满的时候不马上失败，而是让线程等，直到条件变化、超时或被中断。

### 它到底是什么

普通 `Queue` 的方法按失败方式分成两组。`add`、`remove`、`element` 失败时抛异常。`offer`、`poll`、`peek` 失败时返回 `false` 或 `null`。`BlockingQueue` 再增加会等待的方法：

| 动作 | 抛异常 | 返回特殊值 | 一直等 | 等一段时间 |
| --- | --- | --- | --- | --- |
| 放入 | `add` | `offer` | `put` | 限时 `offer` |
| 取出 | `remove` | `poll` | `take` | 限时 `poll` |
| 只看队首 | `element` | `peek` | 不支持 | 不支持 |

讲义里的实现各有约定：

- `ArrayBlockingQueue`：数组，容量固定，一把锁和两个条件。
- `LinkedBlockingQueue`：链表。默认上限非常大，需要背压时要自己传入容量。
- `SynchronousQueue`：没有存放元素的槽，生产者和消费者必须碰面。
- `PriorityBlockingQueue`：按优先级而不是到达顺序取出。
- `DelayQueue`：队首到期才能取出。

### 它解决什么问题

它把管程里的检查、等待和通知收进队列。生产者和消费者不用互相看见，只对着队列放和取。容量有限时，满队列会把压力传回生产者，这就是背压。

```mermaid
flowchart LR
    P["生产者"] --> Q{"还有空位吗"}
    Q -->|"有"| A["按顺序放入"]
    Q -->|"没有"| B["等待、超时或拒绝"]
    A --> C["消费者按规则取出"]
```

## 2. 为什么

### 没有它会怎样

用普通 `List` 同时放和取，要自己加锁、自己叫醒等待者。用无界队列，生产者会一直成功，内存先被占满。线程池如果选错队列，也会推迟扩容或把任务堆进内存，这是下一层执行器要接上的问题。

### 它是怎么来的

`ArrayBlockingQueue` 用环形数组。头尾下标绕回来以后，单靠两个下标分不清满和空，所以还要记录元素个数。空的消费者等“不是空的”，满的生产者等“不是满的”。检查、修改、通知都在同一把锁里，醒来后要再检查。

### 和线程池的关系

讲义专门比较线程池怎么选队列。固定容量的池子常配有界或无界队列；`SynchronousQueue` 不存元素，适合任务直接交给线程。选队列之前先决定满了以后调用方应该等待还是失败。

## 3. 怎么做

### 实现步骤

1. 先定容量和顺序。要先进先出并且必须背压，用有界 `ArrayBlockingQueue` 或显式容量的 `LinkedBlockingQueue`。
2. 前台请求不能停住时用 `offer`。可以等空位再用 `put`，并处理中断。
3. 消费者要一直处理用 `take`。空等也要有上限时用限时 `poll`。
4. 要按优先级或延迟时间取出，分别选 `PriorityBlockingQueue` 和 `DelayQueue`，不要再假设它是 FIFO。
5. 队列没有统一的关闭方法。退出用中断、毒丸对象或外层生命周期。

### 最小代码

```java
BlockingQueue<String> labels = new ArrayBlockingQueue<>(2);
boolean accepted = labels.offer("A-001");
String next = labels.poll(30, TimeUnit.MILLISECONDS);
```

`accepted == false` 表示这次没放进去。`next == null` 表示等到超时仍是空队列。

### 在本项目里看哪里

运行 [BlockingQueueStudyDemo.java](BlockingQueueStudyDemo.java)。先放满，看下一次 `offer` 失败；消费者取出一张后，等待中的生产者才能继续。原示例按每种实现分开演示满、空和优先级。

### 先避开的坑

- 需要立刻知道满了，却调用 `put`。调用线程会停住。
- 使用链表队列的默认大上限，以为已经有背压。
- `PriorityBlockingQueue` 是无界的。优先级解决不了内存无限增长。
- 保存队列里对象的引用后又修改它。取出方会看见你后来的修改。

## 4. 深入理解

### 执行流程

数组队列入队前看计数是否等于容量，出队前看计数是否为 0。放入后 `signal` 非空条件，取出后 `signal` 非满条件。被叫醒的线程重新拿锁，因为位置可能又被别人拿走。链表队列常把放入和取出分成两把锁，提高两端同时操作的并行度，计数更新仍然要原子。

### 原理讲到能用的深度

`SynchronousQueue` 的容量可以看成 0。`offer` 必须等一个正在 `take` 的消费者，数据从生产者手里直接交到消费者手里。`DelayQueue` 内部使用优先级队列，排序依据是剩余延迟，只有队首到期，`take` 才返回。构造优先级时要保证比较规则稳定，否则顺序会不符合业务。

### 优点和代价

生产者和消费者解耦，满和空有明确 API。代价是选错方法就会把“拒绝”写成“无限等待”。这些队列都在进程内存里，进程退出后任务不会自己恢复。

### 和相近写法对比

| 队列 | 讲义中的特点 | 适合 |
| --- | --- | --- |
| `ArrayBlockingQueue` | 固定数组，一把锁 | 容量明确的标签缓冲 |
| `LinkedBlockingQueue` | 链表，默认上限很大 | 需要大缓冲，但要自己设上限 |
| `SynchronousQueue` | 不存元素 | 直接交接给工作线程 |
| `PriorityBlockingQueue` | 按优先级 | 可以接受无界 |
| `DelayQueue` | 等队首到期 | 定时任务、缓存过期 |

### 常见问题

**`offer` 失败后任务在队列里吗？** 不在。返回 `false` 就没有入队。

**数组队列为什么不用头等于尾判断满？** 头尾重合时，空队列和满队列长得一样。必须再看元素个数，或者留一个空槽。

**什么时候不用阻塞队列？** 只有一个布尔条件、没有一串数据时，用管程里的等待通知。要跨进程保存任务时，用消息中间件。

## 学完这一章

能按业务选择抛异常、立刻返回失败、一直等或只等一段时间。能说明上限很大的队列为什么把压力推迟成内存问题。

下一层：[线程池与任务拒绝](../ch13/13-线程池与任务拒绝.md)

## 对照原课程代码

- 观察有限容量下的生产与消费。跟踪 offer/poll 超时，以及起停或结束标记如何避免线程一直等。 [QueueDemo](blockingqueue/QueueDemo.java)、[BlockingQueueExample](blockingqueue/BlockingQueueExample.java)

- 将生产者和消费者配成握手。流过的数据在双方碰面时交接，没有给未匹配的数据保留数组槽位。 [BlockingQueueDemo](blockingqueue/BlockingQueueDemo.java)、[SynchronousQueueDemo](blockingqueue/SynchronousQueueDemo.java)、[SynchronousQueueProducer](blockingqueue/SynchronousQueueProducer.java)、[SynchronousQueueConsumer](blockingqueue/SynchronousQueueConsumer.java)

- 对照需要配对的 put/take 和调用线程的执行顺序，找出为什么生产方会等不到消费方。故意演示阻塞。 [SynchronousQueueDeadlockDemo](blockingqueue/SynchronousQueueDeadlockDemo.java)

- 对比放入顺序和取得顺序，解释为什么实际先处理高优先级元素。等优先级需要自己定义第二比较键才能稳定排序。 [PriorityBlockingQueueDemo](blockingqueue/PriorityBlockingQueueDemo.java)

- 从延时数据对象到订单超时，顺着 getDelay 和排序比较找出何时可取。内存延时队列随进程退出而丢失。 [DelayQueueDemo](blockingqueue/DelayQueueDemo.java)、[DelayQueueExample](blockingqueue/DelayQueueExample.java)、[OrderDemo](blockingqueue/OrderDemo.java)

- 把请求放到有限缓冲内，用后续线程处理。先看入队失败会如何反馈，再看处理结果如何交回调用方。 [KillDemo](blockingqueue/KillDemo.java)、[FlowControl](blockingqueue/FlowControl.java)

- 按方法分别观察 API 的失败语义。`add` 在满队列时报异常，`put` 会等到有位置。课程测试里有刻意抛异常与等待的反例，逐个挑选运行。 [BlockingQueueTest](../../../../../../test/java/com/tuling/learnjuc/ch12/blockingqueue/BlockingQueueTest.java)

## 动手练习

标签打印机按顺序处理标签，缓冲区最多存两张。第三条打印请求需要等待。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch12/12-BlockingQueue%E4%B8%8E%E9%98%9F%E5%88%97%E8%83%8C%E5%8E%8B-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
