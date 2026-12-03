# 14 · ForkJoinPool与分治

## 从业务问题出发

监控页从一批已收集的仓库温度里求最大值。每段数据可以独立计算，最后合并区间的最大值。

## 核心知识点

- **把问题拆成可独立计算的子区间。** `RecursiveTask<T>` 返回结果，`RecursiveAction` 做无返回操作。子区间用半开范围表示，避免重复计算中点。
- **一个 worker 可以先干活。** 一支 `fork`，另一支直接 `compute`，最后 `join`。空闲 worker 可以从别人的队列窃取任务，通常取另一端较早入队的任务以减少争用。
- **先定叶子大小，再测吞吐。** 小任务直接循环开销低，任务够大时再并行。和串行结果对照，多测几种规模与阈值，区分预热和真实收益。
- **算得快依赖 worker 可用。** 阻塞等待会占住 worker。并行流和公共池中的其他任务可能互相影响。长时间阻塞时评估专用执行器或 `ManagedBlocker`。

## 业务学习代码

**怎么做**  使用半开区间 `[from, to)`。小于阈值的区间直接遍历，较大的区间一分为二。把一支 `fork` 到可被窃取的队列，当前 worker 处理另一支，再 `join` 合并。

**会踩的坑**  只拆任务却让当前线程一直等待，会浪费它能继续计算的时间。切得过细会把总时间花在任务对象和调度上。用 0 当最大值初始值会算错全为负数的输入。

**什么时候用**  适合大数据量且可独立拆分的 CPU 计算。阻塞 I/O 留给合适的执行器。阈值应先通过串行正确性校验，再用真实数据测量。

**运行与观察**  在 IDEA 运行 `main`。全负数输入得到 `-2`。把阈值改成大于输入长度，可以看到同一个问题走串行叶子分支。 [ForkJoinStudyDemo.java](ForkJoinStudyDemo.java)

**改一处再运行**  把阈值从 2 提高到 5。比较最大值与调用 `fork` 的次数，分辨正确性和并行开销。

## 原有课程代码怎么读

- 入口准备数组，求和任务按区间递归，Utils 提供数据。追踪阈值、左右边界和结果怎样回到父任务。 [LongSumMain](forkjoin/recursivetask/LongSumMain.java)、[LongSum](forkjoin/recursivetask/LongSum.java)、[Utils](forkjoin/util/Utils.java)

- 对照串行归并排序和 Fork/Join 任务。两段可以独立排序，合并前要等待两段完成。 [ArrayToSortMain](forkjoin/recursiveaction/ArrayToSortMain.java)、[MergeSort](forkjoin/recursiveaction/MergeSort.java)、[MergeSortTask](forkjoin/recursiveaction/MergeSortTask.java)

- 用递归 Fibonacci 观察每个分支继续拆的小任务开销。重复子问题多时，优先改算法，再测并行是否有效。 [FibonacciDemo](forkjoin/FibonacciDemo/FibonacciDemo.java)、[FibonacciDemo2](forkjoin/FibonacciDemo/FibonacciDemo2.java)

- 通过并行流观察多个 worker 处理数据。测试关注是否共享可变容器，以及公共池被其他任务占用时会发生什么。 [ParallelStreamDemo](forkjoin/recursivetask/ParallelStreamDemo.java)

- 观察阻塞任务怎样占住 ForkJoinPool 的 worker。并行度有限时，等待的任务会拖慢能直接计算的任务。 [BlockingTaskDemo](forkjoin/blocktask/BlockingTaskDemo.java)

## 动手练习

日终汇总一批已从数据库取出的结算明细。金额按分存储，退款以负数表示。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch14/14-ForkJoinPool%E4%B8%8E%E5%88%86%E6%B2%BB-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
