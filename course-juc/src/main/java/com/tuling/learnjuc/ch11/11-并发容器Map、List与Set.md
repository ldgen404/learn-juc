# 11 · 并发容器Map、List与Set

## 从业务问题出发

商品页同时处理访问计数、访客去重和事件监听器。业务会一边遍历监听器，一边注册新的监听器。

## 核心知识点

- **识别复合操作。** `containsKey` 后 `put` 是两次调用。用 `putIfAbsent` 决定哪一条请求完成首次登记，用 `merge` 合并一次键级更新。
- **ConcurrentHashMap 的并行粒度和观测粒度不同。** JDK 8 的空桶可 CAS 安装节点，冲突桶有局部同步，扩容时线程可协作迁移。迭代是弱一致的，写入过程中 `size()` 可随时改变。
- **写时复制的旧快照保持不变。** 写线程复制数组再发布新版本，老迭代器继续持有老数组。元素内部如果可变，需要给元素定义自己的同步规则。
- **先明确是否需要顺序和跨键事务。** SkipList 能按键有序查找。并发容器保护各自的操作契约，跨多个键的不变量仍需要更大的同步边界。

## 业务学习代码

**怎么做**  单键计数用 `ConcurrentHashMap.merge`。访客去重用并发集合。监听器的改动少，用 `CopyOnWriteArrayList` 让一次遍历看到固定快照。

**会踩的坑**  `get` 后再 `put` 会让两个线程覆盖彼此的计数。普通 ArrayList 并发修改时既可能丢数据，也可能在迭代期间抛异常。

**什么时候用**  高并发键值访问用 ConcurrentHashMap。有排序或范围查询需要时用 `ConcurrentSkipListMap`。监听器少、读多写少时考虑写时复制，频繁写入会反复复制整个数组。

**运行与观察**  在 IDEA 运行 `main`。同一页面访问计数为 2，重复访客添加失败，旧迭代器只看到原有两个监听器。 [ConcurrentCollectionsStudyDemo.java](ConcurrentCollectionsStudyDemo.java)

**改一处再运行**  先创建迭代器，然后删除一个监听器，预测旧迭代器和新列表各有哪些元素。

## 原有课程代码怎么读

- 用普通 ArrayList 观察多线程修改或遍历。运行结果随调度变化，通过调用之间的竞争窗口解释错位、丢失更新或异常。 [ArrayListDemo](container/collection/ArrayListDemo.java)、[ArrayListDemo2](container/collection/ArrayListDemo2.java)

- 换成写时复制的容器。观察旧迭代器和更新后的列表，从已有快照理解读线程为什么能继续遍历。 [CopyOnWriteArrayListDemo](container/collection/CopyOnWriteArrayListDemo.java)

- 观察并发 Map 的操作和样例数据对象。把对象当作值时，Map 对引用的管理与对象内部后来发生的修改需要各自同步。 [ConcurrentHashMapDemo](container/map/ConcurrentHashMapDemo.java)、[User](container/map/User.java)

- 遍历有序映射，观察键的顺序。适用于范围查询或按顺序取键的场景。 [ConcurrentSkipListMapDemo](container/map/ConcurrentSkipListMapDemo.java)

- 从多个任务统计词频。重点看每个词对应的计数如何更新，一个键的原子更新足以防止同一个词丢计数。 [WordTest](container/map/WordTest.java)

## 动手练习

物流服务因超时重试，同一发货事件可能同时走回调和重试任务。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch11/11-%E5%B9%B6%E5%8F%91%E5%AE%B9%E5%99%A8Map%E3%80%81List%E4%B8%8ESet-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
