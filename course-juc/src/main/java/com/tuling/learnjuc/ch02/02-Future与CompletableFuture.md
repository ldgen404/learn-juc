# 02 · Future与CompletableFuture

这一章按四步读。内容依据图灵讲义《Future & CompletableFuture 实战》。讲义的完整例子是“烧水泡茶”：洗水壶、烧水、洗茶壶、拿茶叶这些步骤里，谁可以同时做，谁必须等上一步。

## 承上启下

已经知道线程池怎样接收任务。新问题是：任务交出去以后，烧水完成才能泡茶，商品金额和运费却可以同时查；调用线程如果每个结果都先 `get()`，又会把自己堵成串行。为了表示「以后来取的结果」，以及「结果到了再做什么」，引出 Future 和 CompletableFuture。

## 业务问题

泡茶不能把所有动作排成一条线。烧水的时候可以洗茶壶、拿茶叶，但泡茶必须等水开并且茶叶已经就绪。电商结算也是同一种形状：商品金额、运费、优惠有的可以同时查，有的要等前一个结果才能发起下一次查询。

如果每个异步结果都马上 `get()`，调用线程会停在那里，后面本来可以同时开始的步骤又变成串行。

## 1. 是什么

### 先用白话说

`Callable` 是能交出结果的任务。`Future` 是取这个结果的凭据。`CompletableFuture` 是一张可以继续安排下一步的凭据：结果到了就转换、消费或和另一张凭据合并，不用自己守着取。

### 它到底是什么

讲义先分三层：

- **`Callable`**：有返回值，也可以抛异常。`Runnable` 只执行，没有业务返回值。
- **`Future`**：查询是否完成、取消、阻塞获取结果。`get()` 会等待；任务异常包在 `ExecutionException` 里。
- **`FutureTask`**：既是 `Runnable` 又是 `Future`，可以交给 `Thread` 或线程池执行。

`CompletableFuture` 把“创建、取值、处理、转换、消费、组合、多任务交互”分成几组 API：

| 讲义里的类别 | 方法 | 作用 |
| --- | --- | --- |
| 创建 | `runAsync`、`supplyAsync` | 没有返回值，或有返回值 |
| 取值 | `get`、`join` | 等到结束；`join` 不强制处理受检异常 |
| 处理 | `whenComplete`、`exceptionally`、`handle` | 看结果、给失败兜底、同时处理成功和失败 |
| 转换 | `thenApply`、`thenCompose` | 把结果变成新值，或接上另一个异步任务 |
| 消费 | `thenAccept`、`thenRun` | 用掉结果，或不关心上一步的值 |
| 组合 | `thenCombine`、`thenAcceptBoth` | 两路都完成后合并 |
| 交互 | `allOf`、`anyOf`、`applyToEither` | 等全部、等最快的一个，或用先完成的那个 |

### 它解决什么问题

`Future` 只能事后取一次结果。烧水完成以后要自动去泡茶，优惠查询要等商品 ID，这种“下一步是什么”写不进普通 `Future`。`CompletableFuture` 让依赖关系留在凭据上。

```mermaid
flowchart LR
    A["烧水"] --> C["泡茶"]
    B["洗茶壶并拿茶叶"] --> C
```

## 2. 为什么

### 没有它会怎样

讲义把 `Future` 的局限概括成：只能阻塞等待，不能登记完成之后的回调，多个 `Future` 的组合也要自己写。于是调用方会在每个 `get()` 上停住，烧水没好就无法把洗茶壶安排出去。

### 它是怎么来的

线程那一层的 `join()` 只能等整条线程结束，不能表示“水开了”这个业务结果。`FutureTask` 把任务完成、等待和异常收进一个对象。步骤变多以后，JDK 8 的 `CompletableFuture` 用阶段把这些对象接起来。

### 和项目练习的关系

本项目的结算练习是同一套依赖：商品和运费互不依赖，用组合；最终报价要等三路都成功。讲义用泡茶把“哪些步骤能并行”画出来，练习再用金额把同一规则写成代码。

## 3. 怎么做

### 实现步骤

1. 每个可以独立完成的动作返回一个 `CompletableFuture`，不要在创建下一阶段之前 `get()`。
2. 上一步的结果只是普通值，用 `thenApply`。下一步本身又是异步任务，用 `thenCompose`，避免出现凭据套凭据。
3. 两路都要成功才继续，用 `thenCombine`。烧水和洗茶壶就是这样汇合到泡茶。
4. 全部阶段都要结束用 `allOf`，它自己的结果是 `Void`，业务值仍回到原来的凭据上取。谁先完成用 `anyOf` 或 `applyToEither`。
5. 失败用 `exceptionally` 给兜底，或用 `handle` 同时看到值和异常。只观察、不改变结果时用 `whenComplete`。

### 最小代码

```java
CompletableFuture<String> tea = boilWater.thenCombine(prepareTea, (water, leaf) -> "泡茶");
String result = tea.join();
```

商品金额和运费相加、再减优惠，也是连续两次 `thenCombine`。只有把最终金额交给页面时才限时 `get()`。

### 在本项目里看哪里

运行 [CompletableFutureStudyDemo.java](CompletableFutureStudyDemo.java)，对照 100、运费 8、优惠 10，实付 98。`future` 包里的 `FutureTaskDemo`、`CFDemo` 到 `CFDemo7` 分别对应创建、异常、转换和组合。

### 先避开的坑

- 把返回 `Future` 的函数交给 `thenApply`，外层完成只表示任务发出去了。
- `allOf` 完成后直接把组合结果当成业务数字。组合结果并不保存各路的值。
- 调用方超时和底层任务停止不是一件事。`get` 返回或抛超时，任务可能还在跑。

## 4. 深入理解

### 执行流程

`supplyAsync` 立刻返回凭据，任务在别的线程执行。后续的 `thenCombine` 只登记回调。两张输入凭据都正常完成，回调才执行，返回值写进下一张凭据。任何一路异常完成，依赖它的回调默认不按成功路径执行，异常会传到下游。

### 原理讲到能用的深度

`CompletableFuture` 同时是 `Future` 和 `CompletionStage`。前者负责取值和取消，后者负责编排。可以指定线程池，把耗时的 I/O 和 CPU 计算分开。JDK 8 没有后来版本那种直接挂在阶段上的超时方法，讲义场景里仍用带超时的 `get()` 守住最终边界。

`CompletionService` 解决另一个 `Future` 问题：一批任务按提交顺序取结果时，排在前面的慢任务会挡住后面已经完成的快任务。它按完成顺序交回结果。

### 优点和代价

依赖写在凭据之间，调用线程可以继续接请求。代价是链一长，类型和异常路径变绕；全部堆在公共线程池上时，慢 I/O 会拖住别的阶段。

### 和相近写法对比

| 写法 | 讲义中的位置 | 适合 |
| --- | --- | --- |
| `Future.get` | 只有一个结果，稍后再取 | 简单异步 |
| `thenApply` | 结果转换 | 把数值变成另一种普通结果 |
| `thenCompose` | 结果转换 | 下一步还要异步 |
| `thenCombine` | 结果组合 | 烧水和备茶这种两路汇合 |
| `allOf` | 任务交互 | 等一组任务都结束 |

### 常见问题

**`join` 和 `get` 有什么差别？** 都会等。`get` 把异常包成受检的 `ExecutionException`，`join` 用运行时异常表达失败。

**泡茶程序怎样才算最优？** 不是步骤越多越好，而是没有依赖的步骤同时做，有依赖的步骤才汇合。多出来的线程如果只是互相等待，会把并行又做回串行。

## 学完这一章

能按依赖选择 `thenApply`、`thenCompose` 和 `thenCombine`。能说明 `allOf` 自己不保存各路的业务值，也能避免在发起下一步之前就 `get()`。

下一层：[ForkJoinPool 与分治](../ch14/14-ForkJoinPool与分治.md)

## 对照原课程代码

- 从创建 Callable 到执行任务，再用 get 读回结果。结果句柄可以交给其他线程，也可以在提交方稍后等待。 [FutureDemo](future/FutureDemo.java)、[FutureTaskDemo](future/FutureTaskDemo.java)

- 多个 FutureTask 用来组织多个步骤。对照各任务的启动与 get，找哪些步骤能并行、哪些必须等上游。 [FutureTaskDemo2](future/FutureTaskDemo2.java)、[FutureTaskDemo3](future/FutureTaskDemo3.java)

- 用状态、等待和通知模拟任务与结果的交接，帮助读懂 FutureTask 对外的等待语义。检查锁覆盖、异常路径及超时，复杂业务直接用 JDK 实现。 [MyFutureTask](future/MyFutureTask.java)

- 提交多项任务后按完成顺序回收，避免一个慢任务在提交列表里靠前就挡住后面的快结果。 [CompletionServiceDemo](future/CompletionServiceDemo.java)

- 从 supplyAsync 或 runAsync 创建异步任务。比较有返回值与只触发动作时如何等待。 [CFDemo](future/CFDemo.java)、[CompletableFutureDemo01](future/CompletableFutureDemo01.java)

- 用 whenComplete 和 exceptionally 观察异常或给失败兜底。关注 exceptionally 返回的新阶段，兜底结果通过该阶段交付。 [CFDemo2](future/CFDemo2.java)、[CompletableFutureDemo02](future/CompletableFutureDemo02.java)

- 观察 thenApplyAsync 在线程池中转换上一步结果。看转换前后的类型与执行线程。 [CFDemo3](future/CFDemo3.java)

- 并列 thenApply 与 thenCompose。下一步返回 Future 时，thenCompose 把两段连成同一层结果。 [CFDemo4](future/CFDemo4.java)

- 用 thenCombine 汇总两份结果。两个任务先提交，组合阶段会等两路结束。 [CFDemo5](future/CFDemo5.java)

- 用 allOf 等多个 Future。检查组合结果为什么是 Void，以及业务结果如何从原 Future 取回。 [CFDemo6](future/CFDemo6.java)、[CFDemo7](future/CFDemo7.java)

- 把多个异步结果组合成业务结果。沿 thenCombine 看哪些输入独立，再看转换、异常分支和最终等待边界。 [CompletableFutureDemo](future/CompletableFutureDemo.java)、[CompletableFutureDemo2](future/CompletableFutureDemo2.java)

## 动手练习

购物车需要合并商品总额、配送费、营销优惠。三个模拟服务各自持有一个待完成的 Future。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch02/02-Future%E4%B8%8ECompletableFuture-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
