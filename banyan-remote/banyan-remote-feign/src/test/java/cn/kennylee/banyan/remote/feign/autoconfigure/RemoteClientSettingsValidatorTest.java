package cn.kennylee.banyan.remote.feign.autoconfigure;

import cn.kennylee.banyan.remote.NameSource;
import cn.kennylee.banyan.remote.RemoteClientDefinition;
import cn.kennylee.banyan.remote.TriState;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.FilteredClassLoader;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 超时与连接池配置校验的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteClientSettingsValidatorTest {

    private static final ClassLoader FULL_CLASSPATH = RemoteClientSettingsValidatorTest.class.getClassLoader();

    /**
     * 全局超时不是正整数时启动失败。
     */
    @Test
    void rejectsNonPositiveGlobalTimeout() {
        // given
        RemoteFeignProperties properties = new RemoteFeignProperties();
        properties.setConnectTimeout(0);

        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(properties, FULL_CLASSPATH).validateGlobal());

        // then
        assertTrue(exception.getMessage().contains("connect-timeout"));
        assertTrue(exception.getMessage().contains("0"));
    }

    /**
     * 全局默认的连接池取值不合法时启动失败。
     */
    @Test
    void rejectsUnknownGlobalConnectionPool() {
        // given
        RemoteFeignProperties properties = new RemoteFeignProperties();
        properties.setConnectionPool("netty");

        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(properties, FULL_CLASSPATH).validateGlobal());

        // then
        assertTrue(exception.getMessage().contains("netty"));
        assertTrue(exception.getMessage().contains("none"));
        assertTrue(exception.getMessage().contains("okhttp"));
    }

    /**
     * 注解的超时填写 0 时启动失败，提示用 -1 表示未设置。
     */
    @Test
    void rejectsZeroAnnotationTimeout() {
        // given
        RemoteClientDefinition definition = definition(0, -1, "", TriState.FOLLOW);

        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(new RemoteFeignProperties(), FULL_CLASSPATH).validate(definition));

        // then
        assertTrue(exception.getMessage().contains(definition.clientType().getName()));
        assertTrue(exception.getMessage().contains("connectTimeout"));
        assertTrue(exception.getMessage().contains("-1"));
    }

    /**
     * 注解的超时小于 -1 时启动失败。
     */
    @Test
    void rejectsNegativeAnnotationTimeout() {
        // given
        RemoteClientDefinition definition = definition(-1, -5, "", TriState.FOLLOW);

        // when / then
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(new RemoteFeignProperties(), FULL_CLASSPATH).validate(definition));
        assertTrue(exception.getMessage().contains("readTimeout"));
    }

    /**
     * 关闭连接池的同时填写了池名，两者矛盾。
     */
    @Test
    void rejectsDisabledWithPoolName() {
        // given
        RemoteClientDefinition definition = definition(-1, -1, "order-pool", TriState.DISABLED);

        // when / then
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(new RemoteFeignProperties(), FULL_CLASSPATH).validate(definition));
        assertTrue(exception.getMessage().contains(definition.clientType().getName()));
        assertTrue(exception.getMessage().contains("connectionPoolEnabled"));
        assertTrue(exception.getMessage().contains("connectionPool"));
    }

    /**
     * 强制开启连接池但全局为 none，又没有填写池名。
     */
    @Test
    void rejectsForcedPoolWithoutPool() {
        // given
        RemoteClientDefinition definition = definition(-1, -1, "", TriState.ENABLED);

        // when / then
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(new RemoteFeignProperties(), FULL_CLASSPATH).validate(definition));
        assertTrue(exception.getMessage().contains(definition.clientType().getName()));
        assertTrue(exception.getMessage().contains("connectionPool"));
    }

    /**
     * 池名未定义时启动失败，错误信息列出已有的池名。
     */
    @Test
    void rejectsUnknownPoolName() {
        // given
        RemoteFeignProperties properties = new RemoteFeignProperties();
        properties.getPools().put("a-pool", hc5Pool());
        properties.getPools().put("b-pool", hc5Pool());
        RemoteClientDefinition definition = definition(-1, -1, "missing", TriState.FOLLOW);

        // when / then
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(properties, FULL_CLASSPATH).validate(definition));
        assertTrue(exception.getMessage().contains("missing"));
        assertTrue(exception.getMessage().contains("a-pool"));
        assertTrue(exception.getMessage().contains("b-pool"));
    }

    /**
     * OkHttp 的池填写每个不支持的属性时都启动失败。
     */
    @Test
    void rejectsAttributesUnsupportedByOkHttp() {
        // given
        RemoteFeignProperties.Pool pool = new RemoteFeignProperties.Pool();
        pool.setType("okhttp");
        pool.setMaxConnectionsPerRoute(10);

        // when / then
        assertUnsupported(pool, "max-connections-per-route");
    }

    /**
     * OkHttp 的池不能填写等待空闲连接超时。
     */
    @Test
    void rejectsConnectionRequestTimeoutOnOkHttp() {
        // given
        RemoteFeignProperties.Pool pool = new RemoteFeignProperties.Pool();
        pool.setType("okhttp");
        pool.setConnectionRequestTimeout(10);

        // when / then
        assertUnsupported(pool, "connection-request-timeout");
    }

    /**
     * OkHttp 的池不能填写连接复用策略。
     */
    @Test
    void rejectsPoolReusePolicyOnOkHttp() {
        // given
        RemoteFeignProperties.Pool pool = new RemoteFeignProperties.Pool();
        pool.setType("okhttp");
        pool.setPoolReusePolicy("lifo");

        // when / then
        assertUnsupported(pool, "pool-reuse-policy");
    }

    /**
     * OkHttp 的池不能填写连接池并发策略。
     */
    @Test
    void rejectsPoolConcurrencyPolicyOnOkHttp() {
        // given
        RemoteFeignProperties.Pool pool = new RemoteFeignProperties.Pool();
        pool.setType("okhttp");
        pool.setPoolConcurrencyPolicy("lax");

        // when / then
        assertUnsupported(pool, "pool-concurrency-policy");
    }

    /**
     * 池没有写 type 时不做属性校验，即使属性对最终实现不适用。
     */
    @Test
    void skipsAttributeCheckWhenTypeMissing() {
        // given
        RemoteFeignProperties.Pool pool = new RemoteFeignProperties.Pool();
        pool.setPoolReusePolicy("lifo");
        RemoteFeignProperties properties = new RemoteFeignProperties();
        properties.setConnectionPool("okhttp");
        properties.getPools().put("a-pool", pool);
        RemoteClientDefinition definition = definition(-1, -1, "a-pool", TriState.FOLLOW);

        // when / then
        assertDoesNotThrow(() -> validator(properties, FULL_CLASSPATH).validate(definition));
    }

    /**
     * 选择了 OkHttp 但 classpath 中没有 OkHttp 时启动失败。
     */
    @Test
    void rejectsMissingOkHttpDependency() {
        // given
        RemoteFeignProperties properties = new RemoteFeignProperties();
        properties.setConnectionPool("okhttp");
        RemoteClientDefinition definition = definition(-1, -1, "", TriState.FOLLOW);

        // when / then
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(properties, new FilteredClassLoader("okhttp3")).validate(definition));
        assertTrue(exception.getMessage().contains("okhttp"));
        assertTrue(exception.getMessage().contains("com.squareup.okhttp3:okhttp"));
    }

    /**
     * 选择了 HttpClient 5 但 classpath 中没有它时启动失败。
     */
    @Test
    void rejectsMissingHttpClient5Dependency() {
        // given
        RemoteFeignProperties properties = new RemoteFeignProperties();
        properties.getPools().put("a-pool", hc5Pool());
        RemoteClientDefinition definition = definition(-1, -1, "a-pool", TriState.FOLLOW);

        // when / then
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(properties, new FilteredClassLoader("org.apache.hc.client5")).validate(definition));
        assertTrue(exception.getMessage().contains("a-pool"));
        assertTrue(exception.getMessage().contains("http-client5"));
        assertTrue(exception.getMessage().contains("org.apache.httpcomponents.client5:httpclient5"));
    }

    /**
     * 默认配置不使用连接池时，缺少任何一种实现都能正常启动。
     */
    @Test
    void acceptsDefaultConfigurationWithoutAnyClient() {
        // given
        RemoteClientDefinition definition = definition(-1, -1, "", TriState.FOLLOW);

        // when / then
        assertDoesNotThrow(() -> validator(new RemoteFeignProperties(),
                new FilteredClassLoader("okhttp3", "org.apache.hc.client5")).validate(definition));
    }

    /**
     * 合法配置全部通过。
     */
    @Test
    void acceptsValidConfiguration() {
        // given
        RemoteFeignProperties properties = new RemoteFeignProperties();
        properties.getPools().put("a-pool", hc5Pool());
        RemoteClientDefinition definition = definition(3000, 5000, "a-pool", TriState.FOLLOW);

        // when / then
        assertDoesNotThrow(() -> validator(properties, FULL_CLASSPATH).validate(definition));
    }

    private void assertUnsupported(RemoteFeignProperties.Pool pool, String attribute) {
        RemoteFeignProperties properties = new RemoteFeignProperties();
        properties.getPools().put("a-pool", pool);
        RemoteClientDefinition definition = definition(-1, -1, "a-pool", TriState.FOLLOW);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> validator(properties, FULL_CLASSPATH).validate(definition));
        assertTrue(exception.getMessage().contains("a-pool"));
        assertTrue(exception.getMessage().contains(attribute));
        assertTrue(exception.getMessage().contains("http-client5"));
    }

    private RemoteFeignProperties.Pool hc5Pool() {
        RemoteFeignProperties.Pool pool = new RemoteFeignProperties.Pool();
        pool.setType("http-client5");
        return pool;
    }

    private RemoteClientSettingsValidator validator(RemoteFeignProperties properties, ClassLoader classLoader) {
        return new RemoteClientSettingsValidator(properties, classLoader);
    }

    private RemoteClientDefinition definition(int connectTimeout, int readTimeout, String connectionPool,
                                              TriState connectionPoolEnabled) {
        return new RemoteClientDefinition(ClientType.class, "sample-service", "sample", "",
                "", connectTimeout, readTimeout, connectionPool, connectionPoolEnabled, NameSource.ANNOTATION);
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
