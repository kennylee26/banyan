package cn.kennylee.banyan.remote.feign.autoconfigure;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 远程客户端配置的绑定测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteFeignPropertiesTest {

    private static final String PREFIX = RemoteClientConfig.PREFIX;

    /**
     * 超时与连接池的默认值。
     */
    @Test
    void hasDefaults() {
        // when
        RemoteFeignProperties properties = RemoteFeignProperties.load(new MockEnvironment());

        // then
        assertEquals(10000, properties.getConnectTimeout());
        assertEquals(60000, properties.getReadTimeout());
        assertEquals("none", properties.getConnectionPool());
        assertTrue(properties.getPools().isEmpty());
    }

    /**
     * 显式配置覆盖默认值。
     */
    @Test
    void bindsExplicitValues() {
        // given
        MockEnvironment environment = new MockEnvironment()
                .withProperty(PREFIX + ".connect-timeout", "3000")
                .withProperty(PREFIX + ".read-timeout", "5000")
                .withProperty(PREFIX + ".connection-pool", "okhttp");

        // when
        RemoteFeignProperties properties = RemoteFeignProperties.load(environment);

        // then
        assertEquals(3000, properties.getConnectTimeout());
        assertEquals(5000, properties.getReadTimeout());
        assertEquals("okhttp", properties.getConnectionPool());
    }

    /**
     * 池的属性全部未填写时为 null，便于判断「有没有填写」。
     */
    @Test
    void leavesUnsetPoolAttributesNull() {
        // given
        MockEnvironment environment = new MockEnvironment()
                .withProperty(PREFIX + ".pools.order-pool.type", "okhttp");

        // when
        RemoteFeignProperties.Pool pool = RemoteFeignProperties.load(environment).getPools().get("order-pool");

        // then
        assertEquals("okhttp", pool.getType());
        assertNull(pool.getMaxConnections());
        assertNull(pool.getMaxConnectionsPerRoute());
        assertNull(pool.getTimeToLive());
        assertNull(pool.getTimeToLiveUnit());
        assertNull(pool.getConnectionRequestTimeout());
        assertNull(pool.getConnectionRequestTimeoutUnit());
        assertNull(pool.getPoolReusePolicy());
        assertNull(pool.getPoolConcurrencyPolicy());
    }

    /**
     * 池的属性显式填写时按配置绑定，时间单位可读。
     */
    @Test
    void bindsExplicitPoolAttributes() {
        // given
        MockEnvironment environment = new MockEnvironment()
                .withProperty(PREFIX + ".pools.order-pool.type", "http-client5")
                .withProperty(PREFIX + ".pools.order-pool.max-connections", "7")
                .withProperty(PREFIX + ".pools.order-pool.max-connections-per-route", "3")
                .withProperty(PREFIX + ".pools.order-pool.time-to-live", "300")
                .withProperty(PREFIX + ".pools.order-pool.time-to-live-unit", "minutes")
                .withProperty(PREFIX + ".pools.order-pool.connection-request-timeout", "30")
                .withProperty(PREFIX + ".pools.order-pool.connection-request-timeout-unit", "seconds")
                .withProperty(PREFIX + ".pools.order-pool.pool-reuse-policy", "lifo")
                .withProperty(PREFIX + ".pools.order-pool.pool-concurrency-policy", "lax");

        // when
        RemoteFeignProperties.Pool pool = RemoteFeignProperties.load(environment).getPools().get("order-pool");

        // then
        assertEquals("http-client5", pool.getType());
        assertEquals(7, pool.getMaxConnections());
        assertEquals(3, pool.getMaxConnectionsPerRoute());
        assertEquals(300L, pool.getTimeToLive());
        assertEquals(TimeUnit.MINUTES, pool.getTimeToLiveUnit());
        assertEquals(30, pool.getConnectionRequestTimeout());
        assertEquals(TimeUnit.SECONDS, pool.getConnectionRequestTimeoutUnit());
        assertEquals("lifo", pool.getPoolReusePolicy());
        assertEquals("lax", pool.getPoolConcurrencyPolicy());
    }
}
