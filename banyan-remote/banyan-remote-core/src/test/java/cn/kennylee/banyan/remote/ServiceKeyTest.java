package cn.kennylee.banyan.remote;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 服务标识截取规则的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ServiceKeyTest {

    /**
     * 按深度保留前若干段，并把点换成短横线。
     */
    @Test
    void truncatesByDepth() {
        // when
        String key = ServiceKey.of("com.example.order.service.api.client.query", 6);

        // then
        assertEquals("com-example-order-service-api-client", key);
    }

    /**
     * 深度大于包名的段数时取完整包名。
     */
    @Test
    void keepsFullPackageWhenDepthExceedsSegments() {
        // when
        String key = ServiceKey.of("com.example.api", 6);

        // then
        assertEquals("com-example-api", key);
    }

    /**
     * 深度为一时只取第一段。
     */
    @Test
    void keepsFirstSegmentWhenDepthIsOne() {
        // when
        String key = ServiceKey.of("com.example.api", 1);

        // then
        assertEquals("com", key);
    }

    /**
     * 深度必须为正数。
     */
    @Test
    void rejectsNonPositiveDepth() {
        // when / then
        assertThrows(IllegalArgumentException.class, () -> ServiceKey.of("com.example", 0));
    }
}
