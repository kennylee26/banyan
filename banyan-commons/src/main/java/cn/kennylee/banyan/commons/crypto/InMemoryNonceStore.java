package cn.kennylee.banyan.commons.crypto;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 纯 JDK 的内存 nonce 存储：单实例开箱可用，每写入固定次数清理一次过期条目，
 * 避免每次写入都全表扫描。
 *
 * <p>多实例部署时各实例内存不共享，必须由使用方提供分布式 {@link NonceStore} 实现。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class InMemoryNonceStore implements NonceStore {

    /** 最小存活时间，避免 TTL 为 0 时立即过期。 */
    private static final long MIN_TTL_MILLIS = 1L;

    /** 每写入多少次清理一次过期条目。 */
    private static final int PURGE_INTERVAL = 1024;

    /** 写入计数，用于触发定期清理。 */
    private final AtomicInteger writes = new AtomicInteger();

    /** nonce → 过期时间（毫秒）。 */
    private final ConcurrentHashMap<String, Long> entries = new ConcurrentHashMap<>();

    /** 时钟。 */
    private final Clock clock;

    /**
     * 使用系统时钟构造实例。
     */
    public InMemoryNonceStore() {
        this(Clock.systemUTC());
    }

    /**
     * 构造实例。
     *
     * @param clock 时钟
     */
    public InMemoryNonceStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean putIfAbsent(String nonceKey, long ttlMillis) {
        long now = clock.millis();
        if (writes.incrementAndGet() % PURGE_INTERVAL == 0) {
            purgeExpired(now);
        }
        long expiresAt = now + Math.max(MIN_TTL_MILLIS, ttlMillis);
        // 已过期的条目视为不存在：覆盖它并放行；未过期才拒绝
        boolean[] accepted = {false};
        entries.compute(nonceKey, (key, old) -> {
            if (old == null || old <= now) {
                accepted[0] = true;
                return expiresAt;
            }
            return old;
        });
        return accepted[0];
    }

    /** 清理已过期条目。 */
    private void purgeExpired(long now) {
        entries.entrySet().removeIf(entry -> entry.getValue() <= now);
    }
}
