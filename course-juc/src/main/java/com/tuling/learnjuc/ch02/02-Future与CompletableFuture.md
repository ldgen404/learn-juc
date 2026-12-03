# 02 · Future与CompletableFuture

## 从业务问题出发

结算页需要商品金额、运费和优惠。金额和运费可以一起查，优惠计算靠商品 ID。同步逐项查会积累等待时间。

## 核心知识点

- **任务和结果句柄分开。** `Callable` 可以返回值和抛异常。`Future` 是结果句柄，`FutureTask` 还可以交给线程执行。`get()` 会等到结束，可设置超时，任务异常以 `ExecutionException` 报告。
- **按依赖画箭头。** 两个独立请求用 `thenCombine`。一个结果决定下一个异步请求用 `thenCompose`。只转换普通结果用 `thenApply`，用掉值而无需返回结果时用 `thenAccept`。
- **先想失败怎么传。** `whenComplete` 观察完成，`exceptionally` 给失败提供兜底，`handle` 可同时处理成功和失败。`allOf` 等一组任务全部完成，结果仍要从各个 Future 读取。`anyOf` 取第一个完成的结果，包括异常。
- **线程池和超时各自负责一件事。** 显式指定执行器可让 I/O 与其他任务独立调度。JDK 8 可以在边界使用带超时的 `get()`。调用者超时和底层任务停止是两个动作，取消是否生效由任务与执行器契约决定。

## 业务学习代码

**怎么做**  把每个可独立完成的查询表示为 Future。用 `thenCombine` 合并已有的两路结果，用 `thenCompose` 平铺一个依赖当前结果的异步查询。只在交付最终结果时限时等待。

**会踩的坑**  在发起下一步之前立刻 `get()`，容易把调用写回串行。把返回 Future 的函数交给 `thenApply` 会得到嵌套 Future，让等待、错误和取消处理变得难读。

**什么时候用**  用于页面聚合、并行调用独立服务和有明确先后关系的异步步骤。I/O 任务量大时用有明确容量和职责的执行器，给整个操作配置可见的超时策略。

**运行与观察**  在 IDEA 运行 `main`。商品 100、运费 8、优惠 10，最终金额为 98。追踪两个组合方法的输入输出类型。 [CompletableFutureStudyDemo.java](CompletableFutureStudyDemo.java)

**改一处再运行**  让运费查询抛异常，观察最终 `get()` 会收到什么，追踪 `ExecutionException` 的 cause。

## 原有课程代码怎么读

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
