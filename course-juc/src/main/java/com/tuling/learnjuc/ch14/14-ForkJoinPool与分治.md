# 14 · ForkJoinPool与分治

这一章按四步读。内容依据图灵讲义《线程池 ForkJoinPool 实战及其工作原理分析》。讲义从给两千万个数排序开始：排序算法要高效，还要利用多核，不能只开普通线程池把数组切碎。

## 承上启下

已经会用普通线程池执行彼此独立的任务，也会用 Future 取回结果。新问题是：排序和求和要拆成左右两段再合并，当前工人如果只负责提交然后干等，并行度就被等待占掉。为了让工人自己算一半、空闲的人拿走另一半，引出 ForkJoinPool。

## 业务问题

两千万个元素的排序可以先分成左右两段，各自排序，再合并，这就是归并。温度求最大值、结算金额求和也是同一种形状：小段可以直接算，大段拆开，最后把结果并起来。金额要使用 `long`，退款用负数，最大值的初始值也不能想当然地用 0。

## 1. 是什么

### 先用白话说

分治是把大问题分成同样但更小的问题。小到一个阈值就直接解，再按原问题的规则合并。Fork/Join 是执行这种任务的框架：`fork` 把子任务交给池，`join` 取回子任务的结果。

### 它到底是什么

- **归并**：分解、分别排序、合并两个有序段。段长度小于阈值时，可以直接用 `Arrays.sort`。
- **`ForkJoinPool`**：管理工人和双端队列的池。空闲工人可以从别的队列一端拿任务，这叫工作窃取。
- **`RecursiveTask<T>`**：有返回值的分治任务，例如排序后的数组或一段最大值。
- **`RecursiveAction`**：只做事、不返回结果。
- **半开区间 `[from, to)`**：包含起点，不包含终点。中点归右段，避免同一个下标算两次。

普通线程池负责任务互相独立。这里的任务有父子关系，当前工人在等左半边时还可以做别的任务。

### 它解决什么问题

它让大数组计算用上多个核心，同时避免“每个元素都创建一个任务”把时间花在调度上。

```mermaid
flowchart TD
    A["两千万个数"] --> B["左半段排序"]
    A --> C["右半段排序"]
    B --> D["合并两个有序段"]
    C --> D
```

## 2. 为什么

### 没有它会怎样

单线程归并结果正确，但多核闲着。每两个元素就 `new` 一个任务，任务对象比比较元素还贵。当前线程只 `fork` 两边然后干等，它占住的工人不能继续算，池的并行度被等待耗掉。

### 它是怎么来的

普通线程池用一条等待队列接收外部任务。ForkJoinPool 让每个工人有自己的双端队列：自己拆出的任务从一端放、从同一端拿，后进先出；别的工人从另一端窃取较早放进去、通常也更大的任务，减少抢同一端。

### 和并行流的关系

并行流常常也用公共 ForkJoinPool。一个很慢的并行流会占用公共池里的工人，影响别的分治任务。阻塞 I/O 不适合放进 `compute`，否则工人都在等待，窃取也没有可计算的任务。

## 3. 怎么做

### 实现步骤

1. 先写单线程归并，用阈值控制小段直接排序或循环，得到正确结果。
2. 大段取中点。一支 `fork`，另一支当前线程直接 `compute`，然后 `join` 被 fork 的那一支。
3. 合并时保持区间不重叠。排序是合并两个有序数组，求和是把两个 `long` 相加。
4. 和串行结果对比。正确之后再改阈值，区分 JVM 预热和真正的加速。
5. 长时间阻塞考虑专用池或 `ManagedBlocker`，不要占着公共池的工人。

### 最小代码

```java
if (to - from <= threshold) {
    return sortOrScan(from, to);
}
int mid = from + (to - from) / 2;
Task left = new Task(from, mid);
left.fork();
Result right = new Task(mid, to).compute();
return merge(left.join(), right);
```

### 在本项目里看哪里

运行 [ForkJoinStudyDemo.java](ForkJoinStudyDemo.java)。全负数输入应得到 `-2`。把阈值改得比数组还长，会走叶子分支。 [LongSum.java](forkjoin/recursivetask/LongSum.java) 和 [MergeSortTask.java](forkjoin/recursiveaction/MergeSortTask.java) 分别是求和与归并。

### 先避开的坑

- 左右都包含中点，元素被排序或相加两次。
- 叶子仍然继续拆。两千万的数据也会被拆成过细的任务。
- Fibonacci 这种重复子问题很多的递归，先改算法，不要指望换池就变快。
- 在任务里改共享的可变列表。分治假设各段可以独立计算。

## 4. 深入理解

### 执行流程

大任务把左任务放入当前工人的队列，自己计算右半段。右半段还大就继续拆。空闲工人从别人队列对面窃取。`join` 发现左半段还没完成时，当前工人可以先执行别的可运行任务，而不是只睡在那里。两边都有结果后，父任务按归并规则合并。

### 原理讲到能用的深度

工作窃取减少的是工人抢同一端队列，不是让拆分免费。阈值要通过数据规模测量。讲义的排序题先保证归并正确，再把左右两段并行。并行以后还要注意合并阶段本身是串行的，段分得太碎，合并也会变贵。

### 优点和代价

CPU 上的大数组可以铺到多个工人，任务结构也清楚。代价是小数据不划算，合并必须正确，阻塞调用会破坏“工人都在计算”的前提。

### 和相近写法对比

| 写法 | 讲义中的位置 | 适合 |
| --- | --- | --- |
| 单线程归并 | 先得到正确基准 | 小数组、对照结果 |
| `ThreadPoolExecutor` | 上一层的普通线程池 | 邮件、外部调用等独立任务 |
| `RecursiveTask` | 父子拆分并返回结果 | 排序、求和、最大值 |
| 并行流 | 公共池上的数据流 | 简单变换，避开共享可变容器 |

### 常见问题

**两边都 fork 可以吗？** 可以运行，但当前工人可能无事可做。讲义常用的写法是一支交给池，另一支自己算。

**为什么最大值不能从 0 开始？** 数据全是负数时，0 不是数组里的值。空区间的求和才约定为 0。

**结果正确但没有变快，算失败吗？** 不算功能失败。先保持和串行结果一致，再看数据量、阈值和 CPU 核数。

## 学完这一章

能用不重叠的区间拆开任务，能说出一支 `fork`、另一支自己算，再 `join` 合并。能说明它不是一个更快的普通线程池。

下一层：回到 [内存模型](../ch16/16-JMM与volatile安全发布.md) 的「深入理解」，用 happens-before 把前面的锁、发布和线程启动收起来。

## 对照原课程代码

- 入口准备数组，求和任务按区间递归，Utils 提供数据。追踪阈值、左右边界和结果怎样回到父任务。 [LongSumMain](forkjoin/recursivetask/LongSumMain.java)、[LongSum](forkjoin/recursivetask/LongSum.java)、[Utils](forkjoin/util/Utils.java)

- 对照串行归并排序和 Fork/Join 任务。两段可以独立排序，合并前要等待两段完成。 [ArrayToSortMain](forkjoin/recursiveaction/ArrayToSortMain.java)、[MergeSort](forkjoin/recursiveaction/MergeSort.java)、[MergeSortTask](forkjoin/recursiveaction/MergeSortTask.java)

- 用递归 Fibonacci 观察每个分支继续拆的小任务开销。重复子问题多时，优先改算法，再测并行是否有效。 [FibonacciDemo](forkjoin/FibonacciDemo/FibonacciDemo.java)、[FibonacciDemo2](forkjoin/FibonacciDemo/FibonacciDemo2.java)

- 通过并行流观察多个 worker 处理数据。测试关注是否共享可变容器，以及公共池被其他任务占用时会发生什么。 [ParallelStreamDemo](forkjoin/recursivetask/ParallelStreamDemo.java)

- 观察阻塞任务怎样占住 ForkJoinPool 的 worker。并行度有限时，等待的任务会拖慢能直接计算的任务。 [BlockingTaskDemo](forkjoin/blocktask/BlockingTaskDemo.java)

## 动手练习

日终汇总一批已从数据库取出的结算明细。金额按分存储，退款以负数表示。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch14/14-ForkJoinPool%E4%B8%8E%E5%88%86%E6%B2%BB-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
