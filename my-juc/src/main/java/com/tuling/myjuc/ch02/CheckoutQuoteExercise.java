package com.tuling.myjuc.ch02;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class CheckoutQuoteExercise {
    private static CompletableFuture<Integer> payable(CompletableFuture<Integer> goods,
            CompletableFuture<Integer> delivery, CompletableFuture<Integer> discount) {
        // TODO 返回组合后的 Future，等三项结果齐备后计算 商品金额 + 运费 - 优惠。

        throw new UnsupportedOperationException("TODO 组合结算结果");
    }

    public static void main(String[] args) throws Exception {
        CompletableFuture<Integer> goods = new CompletableFuture<>();
        CompletableFuture<Integer> delivery = new CompletableFuture<>();
        CompletableFuture<Integer> discount = new CompletableFuture<>();
        CompletableFuture<Integer> result = payable(goods, delivery, discount);
        goods.complete(100);
        delivery.complete(12);
        ExerciseChecks.equal(false, result.isDone());
        discount.complete(20);
        ExerciseChecks.equal(92, result.get(3, TimeUnit.SECONDS));

        CompletableFuture<Integer> failed = new CompletableFuture<>();
        CompletableFuture<Integer> failedQuote = payable(goods, failed, discount);
        failed.completeExceptionally(new IllegalStateException("配送不可用"));
        ExerciseChecks.equal(true, failedQuote.isCompletedExceptionally());
        System.out.println("验收通过，完整报价为 92，配送失败会传给调用方");
    }
}
