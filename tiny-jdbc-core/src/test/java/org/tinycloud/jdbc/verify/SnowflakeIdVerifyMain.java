package org.tinycloud.jdbc.verify;

import org.junit.jupiter.api.Test;
import org.tinycloud.jdbc.id.SnowflakeId;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * SnowflakeId 的测试：parseIdTimestamp 无符号右移、节点 ID 边界校验。
 */
public class SnowflakeIdVerifyMain {

    // 验证：parseIdTimestamp 使用无符号右移，符号位被占（负 ID）时仍能正确反解时间戳
    @Test
    public void testParseIdTimestampWithNegativeId() {
        // TWEPOCH 与 SnowflakeId 一致
        final long TWEPOCH = 1288834974657L;
        // 超出 41 位时间范围，左移 22 位后占用符号位，ID 变为负数
        long ts = TWEPOCH + (1L << 41);
        long id = ((ts - TWEPOCH) << 22) | 1L;
        assertTrue(id < 0, "id should be negative for out-of-range timestamp");
        assertEquals(ts, SnowflakeId.parseIdTimestamp(id));
    }

    // 验证：workerId 超出范围时，构造器显式抛出 IllegalArgumentException
    @Test
    public void testWorkerIdOutOfRangeThrows() {
        try {
            new SnowflakeId(32L, 1L);
            fail("expected IllegalArgumentException for workerId 32");
        } catch (IllegalArgumentException e) {
            // 符合预期
        }
    }

    // 验证：多线程并发调用 nextId() 不产生重复 ID（纯内存，不连数据库）
    @Test
    public void testConcurrentNextIdProducesUniqueIds() throws Exception {
        final SnowflakeId snowflakeId = new SnowflakeId(1L, 1L);
        final int threadCount = 8;
        final int perThread = 500;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        Set<Long> ids = Collections.synchronizedSet(new HashSet<Long>());
        try {
            @SuppressWarnings("unchecked")
            Future<?>[] futures = new Future<?>[threadCount];
            for (int i = 0; i < threadCount; i++) {
                futures[i] = pool.submit(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(e);
                    }
                    for (int j = 0; j < perThread; j++) {
                        ids.add(snowflakeId.nextId());
                    }
                });
            }
            start.countDown();
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(threadCount * perThread, ids.size(), "并发生成的雪花 ID 必须全部唯一");
    }
}
