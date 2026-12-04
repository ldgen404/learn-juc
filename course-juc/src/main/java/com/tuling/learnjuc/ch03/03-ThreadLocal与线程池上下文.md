# 03 · ThreadLocal与线程池上下文

这一章按四步读。内容依据图灵讲义《导致 JVM 内存泄露的 ThreadLocal 详解》。重点不是“用它存一个变量”，而是它放在哪条线程上、为什么线程池里会串数据、为什么不 `remove` 会泄漏。

## 承上启下

已经知道锁保护共享数据，`volatile` 负责把准备好的结果发布出去。新问题是：请求 ID 根本不该被别的线程看见，用锁只会让请求互相排队，而且这条线程稍后还会拿去处理下一个请求。为了让每条线程只看见自己的上下文，引出 `ThreadLocal`。

## 业务问题

日志、请求 ID、租户编号只想跟随当前这次调用，不想加到每一个方法参数上。如果把它们放进对象的普通字段，所有线程看见的是同一份。线程池里的工人会连续处理请求 A 和请求 B；A 留下的 ID 还会出现在 B 的日志里。

## 1. 是什么

### 先用白话说

`ThreadLocal` 不是一个共享箱子。它是钥匙。真正的值放在每条线程自己的 `ThreadLocalMap` 里。线程 A 用这把钥匙放进去的值，线程 B 用同一把钥匙也打不开 A 的格子。

### 它到底是什么

讲义先纠正一个常见误解：值并不是存在 `ThreadLocal` 对象里。现在的设计是：

`Thread` 持有 `ThreadLocalMap`，`ThreadLocal` 只是 Map 的 key。`set`、`get`、`remove` 都先找到当前线程，再操作这张表。

- **`set`**：把当前线程和这个 key 绑定到一个值。
- **`get`**：读取当前线程的绑定。第一次可以走 `initialValue()`。
- **`remove`**：删除当前线程上的这一项。
- **`initialValue`**：当前线程还没有条目时，提供默认值。

同一个可变对象如果被两个线程都放进自己的 Map，对象里面的内容仍然共享。分开的是引用所在的格子，不是自动复制对象。

### 它解决什么问题

它让同一条调用链不必层层传递上下文，也不必为了这个上下文把所有请求用 `synchronized` 串起来。讲义拿它和 `synchronized` 对比：锁是让多个人排队改同一份数据；`ThreadLocal` 是让每个人拿自己的数据。

```mermaid
flowchart TB
    K["ThreadLocal 这个 key"] --> A["线程 A 的 Map"]
    K --> B["线程 B 的 Map"]
```

## 2. 为什么

### 没有它会怎样

用普通字段保存请求 ID，后一个请求会覆盖前一个。用锁保护这个字段，请求之间会互相等待，而且锁一放开，值就不再属于上一个请求。这解决不了“每条线程各记各的”。

### 它是怎么来的

第 1 章的线程本地存储模式说的就是它：没有共享，就没有这场共享带来的并发问题。JDK 把表放在 `Thread` 上，是因为线程结束时，这张表可以跟着线程一起回收。如果表放在 `ThreadLocal` 上，大量线程的条目会堆在同一个对象里。

### 和线程池的关系

普通线程结束，Map 通常跟着回收。线程池的工人长期活着，任务结束不等于格子被清空。所以池化线程必须在任务结束时 `remove()`。讲义还指出，把任务再提交到另一条线程时，父线程的值不会自动出现在执行线程上。

## 3. 怎么做

### 实现步骤

1. 声明一个 `ThreadLocal` 作为某一类上下文的 key，例如请求 ID。
2. 在真正执行任务的那条线程上 `set`。提交任务的线程和执行任务的线程经常不是同一个。
3. 业务代码只 `get`，不要把值再放进共享字段。
4. 用 `try/finally`，无论是否抛异常都 `remove()`。
5. 有嵌套上下文时，先记住旧值，内层结束再恢复；原来没有值才删除。

### 最小代码

```java
REQUEST_ID.set(requestId);
try {
    work.run();
} finally {
    REQUEST_ID.remove();
}
```

### 在本项目里看哪里

运行 [ThreadLocalStudyDemo.java](ThreadLocalStudyDemo.java)。先看单线程池里 `request-A` 会残留，清理后再读应为 `null`。可以按讲义的实验临时去掉 `remove()`，看下一次任务读到谁的 ID，然后把清理加回去。

### 先避开的坑

- 在 Tomcat 或业务线程池里只 `set` 不 `remove`。线程复用后，下一个请求读到上一个请求的数据。
- key 可以被回收，value 却还被线程强引用着。线程一直运行时，这条条目仍占内存。
- 把 `ThreadLocal` 当成全局缓存。它没有跨线程可见性，也不提供原子更新。

## 4. 深入理解

### 执行流程

`set` 读取 `Thread.currentThread()`，找到或创建 `ThreadLocalMap`，计算 key 的位置并放入 `Entry`。`get` 走同一条路。`remove` 按 key 找到条目并清掉 value。另一个线程没有这条调用，所以看不见这次写入。

### 原理讲到能用的深度

`Entry` 继承弱引用，key 是弱引用，value 仍是强引用。讲义给出泄漏的两个条件：没有手动删除这个 `Entry`，而且当前线程仍在运行。key 被 GC 掉以后，Map 里可能留下 key 为 `null` 的过期条目。`set`、`get`、`remove` 会顺便清理一部分，但这不是即时回收，也不能代替业务上的 `remove()`。

线程池里的 `ThreadLocal` key 通常一直被类静态字段引用着，弱引用帮不上“忘记清理”造成的串号。串号和泄漏要分开看：串号是下个任务读到旧值；泄漏是线程活着，旧 value 也活着。

Map 解决 hash 冲突的方式是线性探测，不是 `HashMap` 那种拉链。所以删除一个条目时不能简单留一个空洞，否则后面的探测会断掉。

### 优点和代价

调用链读上下文很直接，也避免了锁。代价是生命周期不明显。线程活得越久，忘删的对象活得越久。`InheritableThreadLocal` 只在创建子线程时复制初值，线程池提前创建好的工人不会因为你后来提交任务而重新复制。

### 和相近写法对比

| 写法 | 讲义中的差别 |
| --- | --- |
| `synchronized` | 多线程排队访问同一份数据 |
| `ThreadLocal` | 每条线程一份隔离数据 |
| 方法参数 | 显式传递，不会残留，但参数会变多 |
| 继承的 ThreadLocal | 只对新建子线程复制，不自动覆盖线程池复用 |

### 常见问题

**它是不是线程安全的 Map？** 不是共享 Map。每条线程操作自己的表，所以不需要为这张表加锁。表里的 value 如果是可变对象并被别人引用，对象本身仍要另定规则。

**为什么弱引用只包 key？** 线程结束后，如果没有别人再使用这个 `ThreadLocal`，key 可以被回收。value 必须由 `remove` 或后续清理断开，否则线程还在，value 就还在。

## 学完这一章

能说出值放在当前线程自己的 Map 里，能说明线程被复用时为什么必须 `remove()`。还不用会 CAS。

下一层：[CAS 与原子类](../ch04/04-CAS与原子类.md)

## 对照原课程代码

- 多个线程共用同一个对象及其普通 content 字段。代码用 synchronized 把设置、等待、读取围在一个同步块里，防止别的线程在中间覆盖值。它也会让其他线程在休眠期间等锁。 [ThreadLocalDemo](threadlocal/ThreadLocalDemo.java)

- 依旧共用同一个 demo 对象，但 setContent 和 getContent 改为访问当前线程的 ThreadLocal 绑定。每条线程读回自己的值，可以与上一例的串行访问对照。 [ThreadLocalDemo2](threadlocal/ThreadLocalDemo2.java)

- 用强引用和 WeakReference 对照可达性。System.gc() 只发出 GC 请求，输出用于观察，不应当作断言。联系 ThreadLocalMap 的弱 key 与强 value。 [ReferenceDemo](threadlocal/ReferenceDemo.java)

## 动手练习

审计任务需要区分租户 A 和租户 B。在处理 A 的任务期间，一个嵌套审计临时切到 B。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch03/03-ThreadLocal%E4%B8%8E%E7%BA%BF%E7%A8%8B%E6%B1%A0%E4%B8%8A%E4%B8%8B%E6%96%87-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
