# 03 · ThreadLocal与线程池上下文

## 从业务问题出发

服务用固定工作线程处理不同请求，希望日志自动带请求 ID。第二次任务恰好拿到上一次用过的线程时，日志可能沿用上一请求的 ID。

## 核心知识点

- **每条线程保存自己的绑定。** `ThreadLocal` 是键，`get()` 从当前线程的表中查值。线程 A 调用 `set` 不会改变线程 B 的条目。同一个可变对象交给两个线程后，对象本身仍然共享。
- **线索在 `Thread → ThreadLocalMap → Entry`。** Entry 对 key 用弱引用，对 value 仍用强引用。key 被回收后旧 value 可能还在，清理由后续 Map 操作机会式触发。线程池还可能在 key 始终存活时产生串号。
- **把清理放在绑定之后的 `finally` 中。** 普通任务结束时用 `remove()`。支持嵌套时先保存旧值，再恢复外层，原来没有值才删除。`get()` 第一次访问可从 `initialValue` 初始化。
- **跨线程要显式交接。** `InheritableThreadLocal` 在子线程创建时复制初值。线程池通常提前创建并复用子线程，提交新任务要按任务重新传递上下文。

## 业务学习代码

**怎么做**  在实际工作的线程设置 ID，并在 `finally` 清理。示例故意留一次旧绑定，再在同一条线程上演示清理的结果。

**会踩的坑**  没有清理时，工作线程会保留旧请求的上下文。线程活得越久，残留对象也可能活得越久。异常路径漏清理同样会污染之后的任务。

**什么时候用**  用于同一线程调用链上传递请求 ID、租户标识等上下文。跨线程时需要明确在提交方捕获，在执行方绑定并恢复。

**运行与观察**  在 IDEA 运行 `main`。先在普通任务里读到 `request-A` 残留，处理 `request-B` 后再提交一个普通任务，应读到 `null`。 [ThreadLocalStudyDemo.java](ThreadLocalStudyDemo.java)

**改一处再运行**  暂时注释掉处理 B 后的 `remove()`，观察单线程池下一次读到的值。运行后恢复该行。

## 原有课程代码怎么读

- 多个线程共用同一个对象及其普通 content 字段。代码用 synchronized 把设置、等待、读取围在一个同步块里，防止别的线程在中间覆盖值。它也会让其他线程在休眠期间等锁。 [ThreadLocalDemo](threadlocal/ThreadLocalDemo.java)

- 依旧共用同一个 demo 对象，但 setContent 和 getContent 改为访问当前线程的 ThreadLocal 绑定。每条线程读回自己的值，可以与上一例的串行访问对照。 [ThreadLocalDemo2](threadlocal/ThreadLocalDemo2.java)

- 用强引用和 WeakReference 对照可达性。System.gc() 只发出 GC 请求，输出用于观察，不应当作断言。联系 ThreadLocalMap 的弱 key 与强 value。 [ReferenceDemo](threadlocal/ReferenceDemo.java)

## 动手练习

审计任务需要区分租户 A 和租户 B。在处理 A 的任务期间，一个嵌套审计临时切到 B。 [打开本章动手练习](../../../../../../../../my-juc/src/main/java/com/tuling/myjuc/ch03/03-ThreadLocal%E4%B8%8E%E7%BA%BF%E7%A8%8B%E6%B1%A0%E4%B8%8A%E4%B8%8B%E6%96%87-%E5%8A%A8%E6%89%8B%E7%BB%83%E4%B9%A0.md)
