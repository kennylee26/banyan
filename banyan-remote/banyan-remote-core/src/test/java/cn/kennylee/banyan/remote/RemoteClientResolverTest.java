package cn.kennylee.banyan.remote;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 远程客户端属性解析的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteClientResolverTest {

    private static final String SERVICE_KEY = ServiceKey.of(RemoteClientResolverTest.class.getPackageName(), 4);

    private static final RemoteNameSettings AUTO_NAMING = new RemoteNameSettings(true, 4, Map.of());

    /**
     * 未填写 contextId 时取接口全限定名，点换成短横线。
     */
    @Test
    void derivesContextIdFromTypeName() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(
                NamedClient.class, NamedClient.class.getAnnotation(RemoteClient.class), AUTO_NAMING);

        // then
        assertEquals(NamedClient.class.getName().replace('.', '-'), definition.contextId());
    }

    /**
     * 显式填写的 contextId 优先于默认值。
     */
    @Test
    void keepsExplicitContextId() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(
                ExplicitContextClient.class, ExplicitContextClient.class.getAnnotation(RemoteClient.class), AUTO_NAMING);

        // then
        assertEquals("order-query", definition.contextId());
    }

    /**
     * 手动模式且未填写 name 时启动失败，错误信息带接口名与两种解决办法。
     */
    @Test
    void failsWhenNameMissingInManualMode() {
        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> RemoteClientResolver.resolve(MissingNameClient.class,
                        MissingNameClient.class.getAnnotation(RemoteClient.class),
                        new RemoteNameSettings(false, 4, Map.of())));

        // then
        assertTrue(exception.getMessage().contains(MissingNameClient.class.getName()));
        assertTrue(exception.getMessage().contains("name"));
        assertTrue(exception.getMessage().contains("auto-name"));
    }

    /**
     * 手动模式下显式填写的 name 原样使用，来源记为注解。
     */
    @Test
    void keepsExplicitNameInManualMode() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(NamedClient.class,
                NamedClient.class.getAnnotation(RemoteClient.class), new RemoteNameSettings(false, 4, Map.of()));

        // then
        assertEquals("sample-service", definition.name());
        assertEquals(NameSource.ANNOTATION, definition.nameSource());
    }

    /**
     * 自动模式下未填写 name 时生成按服务配置的占位符，来源记为按包名截取。
     */
    @Test
    void derivesNamePlaceholderInAutoMode() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(AutoNamedClient.class,
                AutoNamedClient.class.getAnnotation(RemoteClient.class), AUTO_NAMING);

        // then
        assertEquals("${" + RemoteClientConfig.PREFIX + ".services." + SERVICE_KEY
                + ".name:" + SERVICE_KEY + "}", definition.name());
        assertEquals(NameSource.PACKAGE, definition.nameSource());
        assertEquals("${" + RemoteClientConfig.PREFIX + ".services." + SERVICE_KEY + ".url:}",
                definition.url());
    }

    /**
     * 自动模式下 yaml 配置了该服务时，来源记为 yaml。
     */
    @Test
    void marksYamlSourceWhenServiceConfigured() {
        // given
        RemoteNameSettings settings = new RemoteNameSettings(true, 4,
                Map.of(SERVICE_KEY, new RemoteNameSettings.ServiceName("sample-service")));

        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(AutoNamedClient.class,
                AutoNamedClient.class.getAnnotation(RemoteClient.class), settings);

        // then
        assertEquals(NameSource.YAML, definition.nameSource());
    }

    /**
     * 自动模式下显式填写的 name 优先，不按包名截取。
     */
    @Test
    void keepsExplicitNameInAutoMode() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(NamedClient.class,
                NamedClient.class.getAnnotation(RemoteClient.class), AUTO_NAMING);

        // then
        assertEquals("sample-service", definition.name());
        assertEquals(NameSource.ANNOTATION, definition.nameSource());
    }

    /**
     * 手动模式下 url 未填写时为空，走注册中心。
     */
    @Test
    void leavesUrlEmptyInManualMode() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(NamedClient.class,
                NamedClient.class.getAnnotation(RemoteClient.class), new RemoteNameSettings(false, 4, Map.of()));

        // then
        assertEquals("", definition.url());
        assertEquals("", definition.path());
    }

    /**
     * 显式填写的 url 与 path 原样保留，等待传输实现解析占位符。
     */
    @Test
    void keepsExplicitUrlAndPath() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(ExplicitUrlClient.class,
                ExplicitUrlClient.class.getAnnotation(RemoteClient.class), AUTO_NAMING);

        // then
        assertEquals("${order.url:}", definition.url());
        assertEquals("/api", definition.path());
    }

    /**
     * 自动模式下包的段数不足深度时，服务标识取完整包名。
     */
    @Test
    void keepsFullPackageWhenDepthExceedsSegments() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(AutoNamedClient.class,
                AutoNamedClient.class.getAnnotation(RemoteClient.class),
                new RemoteNameSettings(true, 10, Map.of()));

        // then
        assertTrue(definition.name().contains(SERVICE_KEY));
    }

    /**
     * 注解上的超时与连接池属性原样写入描述，解析阶段不校验。
     */
    @Test
    void copiesTimeoutAndPoolAttributesToDefinition() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(TimeoutClient.class,
                TimeoutClient.class.getAnnotation(RemoteClient.class), AUTO_NAMING);

        // then
        assertEquals(3000, definition.connectTimeout());
        assertEquals(5000, definition.readTimeout());
        assertEquals("order-pool", definition.connectionPool());
        assertEquals(TriState.DISABLED, definition.connectionPoolEnabled());
    }

    /**
     * 未填写时保持注解默认值，不做任何补齐。
     */
    @Test
    void keepsDefaultTimeoutAndPoolValues() {
        // when
        RemoteClientDefinition definition = RemoteClientResolver.resolve(NamedClient.class,
                NamedClient.class.getAnnotation(RemoteClient.class), AUTO_NAMING);

        // then
        assertEquals(-1, definition.connectTimeout());
        assertEquals(-1, definition.readTimeout());
        assertEquals("", definition.connectionPool());
        assertEquals(TriState.FOLLOW, definition.connectionPoolEnabled());
    }

    /**
     * 显式填写的 name。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @RemoteClient(name = "sample-service")
    interface NamedClient {
    }

    /**
     * 显式填写超时与连接池属性的客户端。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @RemoteClient(name = "sample-service", connectTimeout = 3000, readTimeout = 5000,
            connectionPool = "order-pool", connectionPoolEnabled = TriState.DISABLED)
    interface TimeoutClient {
    }

    /**
     * 未填写 name 的客户端。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @RemoteClient
    interface MissingNameClient {
    }

    /**
     * 未填写 name 的自动命名客户端。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @RemoteClient
    interface AutoNamedClient {
    }

    /**
     * 显式 contextId。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @RemoteClient(name = "sample-service", contextId = "order-query")
    interface ExplicitContextClient {
    }

    /**
     * 显式 url 与 path。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @RemoteClient(name = "sample-service", url = "${order.url:}", path = "/api")
    interface ExplicitUrlClient {
    }
}
