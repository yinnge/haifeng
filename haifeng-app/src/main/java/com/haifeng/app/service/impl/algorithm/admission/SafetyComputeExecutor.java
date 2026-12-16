package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.response.ResultCode;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

/**
 * 安全系数并行计算执行器。
 *
 * <p>档位筛选的冷查询要对整个目录（单省数千个组、数万个专业）做纯 CPU 计算，
 * 逐组串行会随数据量线性变慢。这里提供一个<b>有界</b>的并行执行器：</p>
 * <ul>
 *   <li>线程数默认按 CPU 核数自动推导（升配机器后重启即生效，无需改配置）；</li>
 *   <li>同时并行计算的请求数受信号量限制，避免多个请求叠加把 CPU 打满；</li>
 *   <li>拿不到并行额度、或元素很少时自动降级为串行，不做无意义的线程调度；</li>
 *   <li>结果按输入下标回填，保持与串行完全一致的顺序（分页顺序不能乱）。</li>
 * </ul>
 *
 * <p>可选项（不配则全自动）：</p>
 * <pre>
 * haifeng:
 *   safety-compute:
 *     threads: 0          # 0 = 按 CPU 核数自动；固定值会被收敛到 [1, 16]
 *     max-concurrent: 0   # 0 = 1（同一时间只允许一个请求并行计算）；固定值收敛到 [1, 4]
 * </pre>
 */
@Slf4j
@Component
public class SafetyComputeExecutor {

    /** 小于该数量直接串行：线程调度开销比计算本身还大 */
    private static final int MIN_PARALLEL_SIZE = 200;
    /** 每个线程分到的任务块数，块多利于负载均衡 */
    private static final int CHUNKS_PER_THREAD = 4;

    private final ExecutorService pool;
    private final Semaphore requestSlots;
    private final int threads;
    private final int maxConcurrentRequests;

    public SafetyComputeExecutor(
            @Value("${haifeng.safety-compute.threads:0}") int configuredThreads,
            @Value("${haifeng.safety-compute.max-concurrent:0}") int configuredMaxConcurrent) {
        int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
        this.threads = configuredThreads > 0
                ? Math.min(configuredThreads, 16)
                : Math.min(cores, 8);
        this.maxConcurrentRequests = configuredMaxConcurrent > 0
                ? Math.min(configuredMaxConcurrent, 4)
                : 1;
        this.requestSlots = new Semaphore(maxConcurrentRequests);

        AtomicInteger seq = new AtomicInteger();
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "safety-calc-" + seq.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        this.pool = Executors.newFixedThreadPool(threads, threadFactory);
        log.info("安全系数并行计算初始化: cpuCores={}, threads={}, maxConcurrentRequests={}",
                cores, threads, maxConcurrentRequests);
    }

    /**
     * 按下标并行执行，结果顺序与输入下标严格一致。
     *
     * @param size 元素个数
     * @param fn   下标 → 结果
     */
    public <T> List<T> mapOrdered(int size, IntFunction<T> fn) {
        if (size <= 0) {
            return Collections.emptyList();
        }
        if (threads <= 1 || size < MIN_PARALLEL_SIZE || !requestSlots.tryAcquire()) {
            return runSerial(size, fn);
        }
        try {
            Object[] results = new Object[size];
            int chunk = Math.max(1, (size + threads * CHUNKS_PER_THREAD - 1) / (threads * CHUNKS_PER_THREAD));
            List<Callable<Void>> tasks = new ArrayList<>(threads * CHUNKS_PER_THREAD);
            for (int from = 0; from < size; from += chunk) {
                final int start = from;
                final int end = Math.min(from + chunk, size);
                tasks.add(() -> {
                    for (int i = start; i < end; i++) {
                        results[i] = fn.apply(i);
                    }
                    return null;
                });
            }
            for (Future<Void> future : pool.invokeAll(tasks)) {
                future.get();
            }
            return cast(results);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ResultCode.INTERNAL_ERROR);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            log.error("安全系数并行计算失败", cause);
            throw new BusinessException(ResultCode.INTERNAL_ERROR);
        } finally {
            requestSlots.release();
        }
    }

    private <T> List<T> runSerial(int size, IntFunction<T> fn) {
        List<T> results = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            results.add(fn.apply(i));
        }
        return results;
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> cast(Object[] values) {
        List<T> list = new ArrayList<>(values.length);
        for (Object value : values) {
            list.add((T) value);
        }
        return list;
    }

    @PreDestroy
    public void shutdown() {
        pool.shutdownNow();
        log.info("安全系数并行计算线程池已关闭");
    }
}
