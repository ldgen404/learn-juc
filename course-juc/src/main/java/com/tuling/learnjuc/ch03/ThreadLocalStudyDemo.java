package com.tuling.learnjuc.ch03;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * <p><strong>需求背景</strong> 服务用固定工作线程处理不同请求，希望日志自动带请求 ID。第二次任务恰好拿到上一次用过的线程时，日志可能沿用上一请求的 ID。</p>
 * <p><strong>设计理由</strong> 在实际工作的线程设置 ID，并在 finally 清理。示例故意留一次旧绑定，再在同一条线程上演示清理的结果。</p>
 * <p><strong>直接写的后果</strong> 没有清理时，工作线程会保留旧请求的上下文。线程活得越久，残留对象也可能活得越久。异常路径漏清理同样会污染之后的任务。</p>
 * <p><strong>适用场景</strong> 用于同一线程调用链上传递请求 ID、租户标识等上下文。跨线程时需要明确在提交方捕获，在执行方绑定并恢复。</p>
 */
public class ThreadLocalStudyDemo {
    private static final ThreadLocal<String> REQUEST_ID = new ThreadLocal<>();

    public static void main(String[] args) throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            // 刻意省略 remove。后续任务复用工作线程，也就复用了这个绑定。
            executor.submit(() -> REQUEST_ID.set("request-A")).get(2, TimeUnit.SECONDS);
            String stale = executor.submit(REQUEST_ID::get).get(2, TimeUnit.SECONDS);

            String current = executor.submit(() -> {
                REQUEST_ID.set("request-B");
                try {
                    return REQUEST_ID.get();
                } finally {
                    // remove 必须在建立绑定的工作线程执行，异常时也要清理。
                    REQUEST_ID.remove();
                }
            }).get(2, TimeUnit.SECONDS);
            String afterCleanup = executor.submit(REQUEST_ID::get).get(2, TimeUnit.SECONDS);

            if (!"request-A".equals(stale) || !"request-B".equals(current) || afterCleanup != null) {
                throw new IllegalStateException("线程上下文结果不符合预期");
            }
            System.out.println("清理前的旧值 " + stale + "，本次请求 " + current + "，清理后 " + afterCleanup);
        } finally {
            executor.shutdownNow();
        }
    }
}
