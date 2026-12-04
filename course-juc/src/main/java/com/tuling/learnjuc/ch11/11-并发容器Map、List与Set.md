# 11 · 并发容器Map、List与Set

这一章按四步读。内容依据图灵讲义《并发容器（Map、List、Set）实战及其原理分析》。容器只保证它声明的那一次操作，不保证整个业务方法，也不保证遍历时看见所有最新写入。

## 承上启下

已经会用 CAS、锁和同步器。新问题是：同步器协调的是线程，商品计数、访客去重和监听器列表是一批数据，整张表加一把锁会让不相干的商品也排队。为了让一次键更新或一次遍历快照变成容器自己的操作，引出并发 Map、跳表和写时复制 List。

## 业务问题

商品页同时做访问计数、访客去重，还要遍历事件监听器。遍历的同时可能有人注册新监听器。普通 `ArrayList` 一边遍历一边修改会触发 fail-fast。先 `containsKey` 再 `put`，两个请求也会同时以为自己是第一次登记。

## 1. 是什么

### 先用白话说

JUC 提供了几组用来替换旧式同步容器的类。旧式做法是 `Vector`、`Collections.synchronizedList` 这类整表加锁。新的容器按读写比例选择策略：写很少时可以复制，不同 key 则尽量分开竞争。

### 它到底是什么

讲义对照的是：

| 并发容器 | 对应的普通容器 | 讲义中的目标 |
| --- | --- | --- |
| `CopyOnWriteArrayList` | `ArrayList` | 代替整表同步的 List |
| `CopyOnWriteArraySet` | `HashSet` | 代替 `synchronizedSet` |
| `ConcurrentHashMap` | `HashMap` | 并发的键值表 |
| `ConcurrentSkipListMap` | `TreeMap` | 代替同步的有序 Map |

- **写时复制**：修改时复制底层数组，改完再发布新数组。旧迭代器继续拿着旧数组。
- **fail-fast**：普通集合发现遍历期间结构被改，立刻失败。
- **fail-safe**：写时复制这类迭代器看的是快照，不因为并发修改立刻失败。
- **`putIfAbsent` 和 `merge`**：一次调用完成“没有才放入”或“按 key 合并”，不要拆成两次调用。

### 它解决什么问题

访问计数只争自己的商品 key。监听器写得少，读者可以不加锁地遍历一份稳定快照。跳表则在需要按 key 有序时提供并发查找。

```mermaid
flowchart LR
    A["旧数组"] --> I["迭代器继续读旧数组"]
    B["注册监听器"] --> C["复制并修改新数组"]
    C --> D["发布新数组"]
```

## 2. 为什么

### 没有它会怎样

整张商品表共用一把锁时，不同商品的计数也要排队。普通 `HashMap` 并发放入可能丢更新或破坏结构。监听器如果和注册者共用一把互斥锁，一次慢遍历会挡住全部注册。

### 它是怎么来的

原子类那一层的 CAS 在这里变成空桶安装节点的方式。JDK 8 的 `ConcurrentHashMap` 在空桶上 CAS，冲突桶用局部同步，扩容时其他线程可以帮忙迁移。早期实现按段加锁，讲义如果拿默认并发级别 16 做对比，那是旧结构；项目使用 JDK 8，读源码时以桶和节点为准。

### 和业务边界的关系

容器保证单次调用。商品计数和访客去重要一起成功时，两个集合不会自动形成事务，仍要外层规则。

## 3. 怎么做

### 实现步骤

1. 单 key 计数用 `merge`，首次登记用 `putIfAbsent` 的返回值分出赢家。
2. 访客去重用并发 Set，添加是否成功表示是不是第一次。
3. 监听器写少读多，用 `CopyOnWriteArrayList`。接受遍历期间看不到刚注册的监听器。
4. 需要 key 有序，用 `ConcurrentSkipListMap`，不要为了有序把所有操作改回同步 `TreeMap`。
5. 元素对象自己还能改的话，给元素另定规则。容器不保护对象内部字段。

### 最小代码

```java
visits.merge(productId, 1, Integer::sum);
boolean firstVisitor = visitors.add(userId);
for (Listener listener : listeners) {
    listener.onVisit(productId);
}
```

讲义里的词频示例是同一用法：多个线程各读一份文件，把单词计数合并进共享 Map。

### 在本项目里看哪里

运行 [ConcurrentCollectionsStudyDemo.java](ConcurrentCollectionsStudyDemo.java)。再看 [ConcurrentHashMapDemo.java](container/map/ConcurrentHashMapDemo.java) 和 [CopyOnWriteArrayListDemo.java](container/collection/CopyOnWriteArrayListDemo.java)。

### 先避开的坑

- 用 `size()` 当精确库存。统计过程中别的线程仍在写。
- 写时复制用在写很多的列表上。每次写都复制数组，又慢又费内存。
- 把可变商品放进并发 Map 后继续改字段。Map 的原子性不会延伸到字段里。

## 4. 深入理解

### 执行流程

`CopyOnWriteArrayList` 的 `add`、`set`、`remove` 在写锁里复制数组，修改副本，再把内部引用换成新数组。`get` 和迭代读的是当时拿到的数组，所以旧遍历不会看见这次修改。`ConcurrentHashMap` 先根据 hash 找桶；空位 CAS 放入，已有节点则在局部范围内同步。迭代是弱一致的：不因并发写入抛出修改异常，也不保证看见循环期间的每一次更新。

### 原理讲到能用的深度

跳表用多层索引缩短查找，`ConcurrentSkipListMap` 在这个结构上做并发插入和删除。它适合排行榜这种有序 key，不适合拿来替换所有 `ConcurrentHashMap`。

fail-fast 依赖集合记录的修改次数。fail-safe 不是“永远最新”，而是“我看的这份副本保持不变”。监听器要立刻知道刚注册的人，就不能只靠已经开始的那次遍历。

### 优点和代价

不同 key 可以并行，读多写少的列表读者不用等写锁。代价是 Map 的大小不是一个全局瞬间，写时复制的写成本随数组长度上升。

### 和相近写法对比

| 需求 | 讲义中的选择 | 不合适的原因 |
| --- | --- | --- |
| 单 key 计数 | `ConcurrentHashMap.merge` | 先 get 再 put 会覆盖 |
| 是否第一次 | `putIfAbsent` 或并发 Set | 两次调用之间能插入别人 |
| 读多写少列表 | `CopyOnWriteArrayList` | 写频繁时复制太贵 |
| 有序 key | `ConcurrentSkipListMap` | 同步 TreeMap 会整表互斥 |
| 多个集合一起成功 | 外层事务或同一把锁 | 并发容器没有跨容器事务 |

### 常见问题

**弱一致是不是读到了半个节点？** 不是这个意思。它表示没有一个全局快照保证看见所有并发写入，不表示 Map 会交出没发布完的内部指针。

**旧迭代器何时看见新监听器？** 重新开始一次遍历，才会拿到已经发布的新数组。

**电商页面怎么选？** 讲义的结论是按场景选：计数用并发 Map，很少改的配置或监听器用写时复制，要排序再用跳表。

## 学完这一章

能把「没有才放入」「按 key 加一」写成一次容器调用，能说明正在遍历的旧数组看不见后来注册的监听器。跨多个 key 必须一起成功时，知道要退回锁。

下一层：[阻塞队列](../ch12/12-BlockingQueue与队列背压.md)

## 对照原课程代码

- 用普通 ArrayList 观察多线程修改或遍历。运行结果随调度变化，通过调用之间的竞争窗口解释错位、丢失更新或异常。 [ArrayListDemo](container/collection/ArrayListDemo.java)、[ArrayListDemo2](container/collection/ArrayListDemo2.java)

- 换成写时复制的容器。观察旧迭代器和更新后的列表，从已有快照理解读线程为什么能继续遍历。 [CopyOnWriteArrayListDemo](container/collection/CopyOnWriteArrayListDemo.java)

- 观察并发 Map 的操作和样例数据对象。把对象当作值时，Map 对引用的管理与对象内部后来发生的修改需要各自同步。 [ConcurrentHashMapDemo](container/map/ConcurrentHashMapDemo.java)、[User](container/map/User.java)

- 遍历有序映射，观察键的顺序。适用于范围查询或按顺序取键的场景。 [ConcurrentSkipListMapDemo](container/map/ConcurrentSkipListMapDemo.java)

- 从多个任务统计词频。重点看每个词对应的计数如何更新，一个键的原子更新足以防止同一个词丢计数。 [WordTest](container/map/WordTest.java)

## 动手练习

物流服务因超时重试，同一发货事件可能同时走回调和重试任务。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch11/11-%E5%B9%B6%E5%8F%91%E5%AE%B9%E5%99%A8Map%E3%80%81List%E4%B8%8ESet-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
