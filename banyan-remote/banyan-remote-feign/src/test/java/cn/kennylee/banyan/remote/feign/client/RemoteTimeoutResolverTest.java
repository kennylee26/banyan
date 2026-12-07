package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.NameSource;
import cn.kennylee.banyan.remote.RemoteClientDefinition;
import cn.kennylee.banyan.remote.TriState;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.FeignClientProperties;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 超时取值的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteTimeoutResolverTest {

    /**
     * 注解填写了超时时，连接与读取都取注解值。
     */
    @Test
    void usesAnnotationValues() {
        // given
        RemoteClientDefinition definition = definition(3000, 5000);

        // when
        RemoteTimeoutResolver.Timeouts timeouts = resolve(definition, new FeignClientProperties());

        // then
        assertEquals(3000, timeouts.connectTimeout());
        assertEquals(5000, timeouts.readTimeout());
    }

    /**
     * 注解未填写时取 OpenFeign 原生按客户端配置的值。
     */
    @Test
    void fallsBackToNativeClientConfig() {
        // given
        FeignClientProperties properties = new FeignClientProperties();
        FeignClientProperties.FeignClientConfiguration config = new FeignClientProperties.FeignClientConfiguration();
        config.setConnectTimeout(2000);
        config.setReadTimeout(4000);
        properties.getConfig().put("sample-service", config);
        RemoteClientDefinition definition = definition(-1, -1);

        // when
        RemoteTimeoutResolver.Timeouts timeouts = resolve(definition, properties);

        // then
        assertEquals(2000, timeouts.connectTimeout());
        assertEquals(4000, timeouts.readTimeout());
    }

    /**
     * 注解与原生配置都没有时取本模块的全局配置。
     */
    @Test
    void fallsBackToGlobalConfig() {
        // when
        RemoteTimeoutResolver.Timeouts timeouts = resolve(definition(-1, -1), null);

        // then
        assertEquals(10000, timeouts.connectTimeout());
        assertEquals(60000, timeouts.readTimeout());
    }

    /**
     * 两个超时分别独立取值。
     */
    @Test
    void resolvesEachTimeoutIndependently() {
        // given
        FeignClientProperties properties = new FeignClientProperties();
        FeignClientProperties.FeignClientConfiguration config = new FeignClientProperties.FeignClientConfiguration();
        config.setReadTimeout(4000);
        properties.getConfig().put("sample-service", config);

        // when
        RemoteTimeoutResolver.Timeouts timeouts = resolve(definition(3000, -1), properties);

        // then
        assertEquals(3000, timeouts.connectTimeout());
        assertEquals(4000, timeouts.readTimeout());
    }

    private RemoteTimeoutResolver.Timeouts resolve(RemoteClientDefinition definition,
                                                   FeignClientProperties properties) {
        return RemoteTimeoutResolver.resolve(definition, properties, 10000, 60000);
    }

    private RemoteClientDefinition definition(int connectTimeout, int readTimeout) {
        return new RemoteClientDefinition(ClientType.class, "sample-service", "sample", "",
                "", connectTimeout, readTimeout, "", TriState.FOLLOW, NameSource.ANNOTATION);
    }

    /**
     * 测试用的客户端接口。
     *
     * @author kennylee
     * @since 0.1.0
     */
    interface ClientType {
    }
}
