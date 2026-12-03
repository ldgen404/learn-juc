package com.tuling.learnjuc.ch02;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * <p><strong>需求背景</strong> 结算页需要商品金额、运费和优惠。金额和运费可以一起查，优惠计算靠商品 ID。同步逐项查会积累等待时间。</p>
 * <p><strong>设计理由</strong> 把每个可独立完成的查询表示为 Future。用 thenCombine 合并已有的两路结果，用 thenCompose 平铺一个依赖当前结果的异步查询。只在交付最终结果时限时等待。</p>
 * <p><strong>直接写的后果</strong> 在发起下一步之前立刻 get()，容易把调用写回串行。把返回 Future 的函数交给 thenApply 会得到嵌套 Future，让等待、错误和取消处理变得难读。</p>
 * <p><strong>适用场景</strong> 用于页面聚合、并行调用独立服务和有明确先后关系的异步步骤。I/O 任务量大时用有明确容量和职责的执行器，给整个操作配置可见的超时策略。</p>
 */
public class CompletableFutureStudyDemo {
    public static void main(String[] args) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<Integer> goodsAmount = CompletableFuture.supplyAsync(() -> 100, executor);
            CompletableFuture<Integer> shippingFee = CompletableFuture.supplyAsync(() -> 8, executor);
            CompletableFuture<String> productId = CompletableFuture.completedFuture("tea");

            // 查优惠需要商品 ID，thenCompose 将后继 Future 展开成同一条异步链。
            CompletableFuture<Integer> discount = productId.thenCompose(id ->
                    CompletableFuture.supplyAsync(() -> "tea".equals(id) ? 10 : 0, executor));

            // 商品价格和运费是独立结果，thenCombine 等两边都成功后再相加。
            CompletableFuture<Integer> payable = goodsAmount.thenCombine(shippingFee, Integer::sum)
                    .thenCombine(discount, (subtotal, coupon) -> subtotal - coupon);

            // 把限时等待留在调用边界，前面的阶段通过 Future 传递结果。
            int amount = payable.get(2, TimeUnit.SECONDS);
            if (amount != 98) {
                throw new IllegalStateException("实付金额有误 " + amount);
            }
            System.out.println("实付金额 " + amount);
        } finally {
            executor.shutdownNow();
        }
    }
}
