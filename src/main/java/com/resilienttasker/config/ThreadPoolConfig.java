package com.resilienttasker.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Configures the fixed-size ThreadPoolExecutor (3 threads) for simulated worker execution.
 * Threads are marked as daemon threads and shut down gracefully on context close.
 */
@Configuration
public class ThreadPoolConfig implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ThreadPoolConfig.class);

    @Value("${resilienttasker.worker.thread-count:3}")
    private int workerThreadCount;

    private ExecutorService workerExecutor;

    @Bean(name = "workerExecutorService")
    public ExecutorService workerExecutorService() {
        AtomicInteger threadNumber = new AtomicInteger(1);
        ThreadFactory threadFactory = r -> {
            Thread thread = new Thread(r, "worker-thread-" + threadNumber.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
        this.workerExecutor = Executors.newFixedThreadPool(workerThreadCount, threadFactory);
        return this.workerExecutor;
    }

    @Override
    public void destroy() {
        log.info("Initiating graceful shutdown of worker executor service...");
        if (workerExecutor != null) {
            workerExecutor.shutdown();
            try {
                if (!workerExecutor.awaitTermination(3, TimeUnit.SECONDS)) {
                    log.warn("Worker tasks still running after timeout; forcing executor shutdown.");
                    workerExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                workerExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        log.info("Worker executor service terminated cleanly.");
    }
}
