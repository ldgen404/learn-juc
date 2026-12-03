package com.tuling.myjuc.ch03;

import com.tuling.myjuc.ExerciseChecks;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class AuditContextExercise {
    private static final ThreadLocal<String> TENANT = new ThreadLocal<>();

    private static Runnable withTenant(String tenant, Runnable audit) {
        return () -> {
            String previous = TENANT.get();
            TENANT.set(tenant);
            try {
                audit.run();
            } finally {
                // TODO 恢复外层绑定或清理线程。无外层绑定时用 remove。
                throw new UnsupportedOperationException("TODO 清理审计上下文");
            }
        };
    }

    public static void main(String[] args) throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            worker.submit(withTenant("tenant-A", () -> {
                try {
                    withTenant("tenant-B", () -> {
                        ExerciseChecks.equal("tenant-B", TENANT.get());
                        throw new IllegalArgumentException("模拟审计失败");
                    }).run();
                    throw new AssertionError("应报告审计失败");
                } catch (IllegalArgumentException expected) {
                    ExerciseChecks.equal("tenant-A", TENANT.get());
                }
            })).get(3, TimeUnit.SECONDS);
            ExerciseChecks.equal(null, worker.submit(TENANT::get).get(3, TimeUnit.SECONDS));
            System.out.println("验收通过，内层失败后恢复外层租户，线程复用时状态干净");
        } finally {
            worker.shutdownNow();
        }
    }
}
