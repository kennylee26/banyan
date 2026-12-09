package cn.kennylee.banyan.thirdparty.transport;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 默认传输的底层客户端实例缓存测试：三元组键、上限与 LRU 淘汰。
 *
 * @author kennylee
 * @since 0.1.0
 */
class JdkTransportInstanceCacheTest {

    /** 缓存上限为 8。 */
    @Test
    void cacheLimitIsEight() {
        assertEquals(8, HttpClientCache.DEFAULT_LIMIT);
    }

    /** 相同配置复用同一实例。 */
    @Test
    void sameConfigurationReusesInstance() {
        HttpClientCache cache = new HttpClientCache(8);

        Object first = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true);
        Object second = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true);

        assertSame(first, second);
        assertEquals(1, cache.size());
    }

    /** 连接超时不同则不同实例。 */
    @Test
    void differentConnectTimeoutGivesDifferentInstance() {
        HttpClientCache cache = new HttpClientCache(8);

        Object first = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true);
        Object second = cache.get(Duration.ofSeconds(5), HttpClientVersion.HTTP_2, true);

        assertNotSame(first, second);
        assertEquals(2, cache.size());
    }

    /** HTTP 版本不同则不同实例。 */
    @Test
    void differentVersionGivesDifferentInstance() {
        HttpClientCache cache = new HttpClientCache(8);

        Object first = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true);
        Object second = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_1_1, true);

        assertNotSame(first, second);
        assertEquals(2, cache.size());
    }

    /** 是否跟随重定向不同则不同实例。 */
    @Test
    void differentRedirectPolicyGivesDifferentInstance() {
        HttpClientCache cache = new HttpClientCache(8);

        Object first = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true);
        Object second = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, false);

        assertNotSame(first, second);
        assertEquals(2, cache.size());
    }

    /** 缓存数量不超过上限。 */
    @Test
    void cacheSizeNeverExceedsLimit() {
        HttpClientCache cache = new HttpClientCache(3);

        for (int i = 1; i <= 10; i++) {
            cache.get(Duration.ofSeconds(i), HttpClientVersion.HTTP_2, true);
            assertTrue(cache.size() <= 3, "缓存数量应不超过上限，当前 " + cache.size());
        }
    }

    /** 超出上限时淘汰旧实例（LRU）。 */
    @Test
    void oldestInstanceIsEvicted() {
        HttpClientCache cache = new HttpClientCache(2);

        Object first = cache.get(Duration.ofSeconds(1), HttpClientVersion.HTTP_2, true);
        Object second = cache.get(Duration.ofSeconds(2), HttpClientVersion.HTTP_2, true);
        // 访问 first 使其成为最近使用
        cache.get(Duration.ofSeconds(1), HttpClientVersion.HTTP_2, true);
        Object third = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true);

        assertEquals(2, cache.size());
        assertSame(first, cache.get(Duration.ofSeconds(1), HttpClientVersion.HTTP_2, true));
        assertSame(third, cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true));
        assertNotSame(second, cache.get(Duration.ofSeconds(2), HttpClientVersion.HTTP_2, true));
    }

    /** 每个传输实例有自己的缓存。 */
    @Test
    void eachTransportHasItsOwnCache() {
        JdkHttpClientTransport first = new JdkHttpClientTransport();
        JdkHttpClientTransport second = new JdkHttpClientTransport();

        assertNotSame(first.cache(), second.cache());
    }

    /** 缓存可清空。 */
    @Test
    void cacheCanBeCleared() {
        HttpClientCache cache = new HttpClientCache(8);
        cache.get(Duration.ofSeconds(1), HttpClientVersion.HTTP_2, true);
        cache.get(Duration.ofSeconds(2), HttpClientVersion.HTTP_2, true);

        cache.clear();

        assertEquals(0, cache.size());
    }

    /** 上限为 0 时不缓存。 */
    @Test
    void zeroLimitDoesNotCache() {
        HttpClientCache cache = new HttpClientCache(0);

        Object first = cache.get(Duration.ofSeconds(1), HttpClientVersion.HTTP_2, true);
        Object second = cache.get(Duration.ofSeconds(1), HttpClientVersion.HTTP_2, true);

        assertNotSame(first, second);
        assertEquals(0, cache.size());
    }

    /** 缓存命中不改变已有实例。 */
    @Test
    void cacheHitReturnsSameInstance() {
        HttpClientCache cache = new HttpClientCache(8);
        Object first = cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true);

        for (int i = 0; i < 5; i++) {
            assertSame(first, cache.get(Duration.ofSeconds(3), HttpClientVersion.HTTP_2, true));
        }
        assertEquals(1, cache.size());
    }

    /** 显式传入的传输实例不参与默认缓存。 */
    @Test
    void explicitTransportDoesNotShareCache() {
        JdkHttpClientTransport explicit = JdkHttpClientTransport.withConnectTimeout(Duration.ofSeconds(9));
        JdkHttpClientTransport other = JdkHttpClientTransport.withConnectTimeout(Duration.ofSeconds(9));

        assertNotSame(explicit, other);
        assertEquals(Duration.ofSeconds(9), explicit.getConnectTimeout());
    }
}
