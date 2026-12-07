package cn.kennylee.banyan.remote.feign.client;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.RemoteClientFactory;
import cn.kennylee.banyan.remote.ServiceKey;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteFeignAutoConfiguration;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteFeignMissingClassAutoConfiguration;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteFeignServerMissingClassAutoConfiguration;
import cn.kennylee.banyan.remote.feign.fixture.attributes.AttributeApi;
import cn.kennylee.banyan.remote.feign.fixture.attributes.AttributeFeignConfig;
import cn.kennylee.banyan.remote.feign.fixture.autoconfigured.AutoConfiguredApi;
import cn.kennylee.banyan.remote.feign.fixture.autonamed.AutoNamedApi;
import cn.kennylee.banyan.remote.feign.fixture.named.NamedApi;
import cn.kennylee.banyan.remote.feign.fixture.pool.HttpPoolApi;
import cn.kennylee.banyan.remote.feign.fixture.placeholder.PlaceholderApi;
import cn.kennylee.banyan.remote.feign.fixture.undefinedpool.UndefinedPoolApi;
import cn.kennylee.banyan.remote.feign.fixture.serveronly.ServerOnlyApi;
import cn.kennylee.banyan.remote.feign.fixture.spel.SpelApi;
import cn.kennylee.banyan.remote.feign.fixture.tristate.ClientForcedApi;
import cn.kennylee.banyan.remote.feign.fixture.tristate.ClientOffApi;
import cn.kennylee.banyan.remote.feign.fixture.unnamed.UnnamedApi;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.cloud.openfeign.FeignClientSpecification;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 调用端注册的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteFeignClientTest {

    private static final String PREFIX = RemoteClientConfig.PREFIX;

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RemoteFeignAutoConfiguration.class,
                    FeignAutoConfiguration.class));

    /**
     * 显式填写名称时注册客户端 bean，不需要 EnableFeignClients。
     */
    @Test
    void registersClientWithExplicitName() {
        // when / then
        runner.withPropertyValues(packages(NamedApi.class)).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasBean(beanName(NamedApi.class));
            assertThat(context.getBean(beanName(NamedApi.class))).isInstanceOf(NamedApi.class);
        });
    }

    /**
     * 总开关关闭时不注册任何客户端 bean。
     */
    @Test
    void registersNothingWhenDisabled() {
        // when / then
        runner.withPropertyValues(packages(NamedApi.class), PREFIX + ".enabled=false").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(beanName(NamedApi.class));
        });
    }

    /**
     * 手动模式且未填写名称时启动失败，错误信息带接口名与两种解决办法。
     */
    @Test
    void failsWhenNameMissingInManualMode() {
        // when / then
        runner.withPropertyValues(packages(UnnamedApi.class)).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasStackTraceContaining(UnnamedApi.class.getName())
                    .hasStackTraceContaining("does not declare a name")
                    .hasStackTraceContaining("auto-name");
        });
    }

    /**
     * 引用了未定义的连接池时启动失败，错误信息列出池名与接口名。
     */
    @Test
    void failsWhenConnectionPoolUndefined() {
        // when / then
        runner.withPropertyValues(packages(UndefinedPoolApi.class)).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasStackTraceContaining(UndefinedPoolApi.class.getName())
                    .hasStackTraceContaining("missing-pool");
        });
    }

    /**
     * 注册日志包含生效的超时与连接池名。
     */
    @Test
    void logsEffectiveTimeoutAndPool() {
        // given
        List<ILoggingEvent> events = new java.util.ArrayList<>();

        // when
        runWithLogs(events, runner.withPropertyValues(packages(HttpPoolApi.class),
                PREFIX + ".pools.http-pool.type=http-client5",
                PREFIX + ".pools.okhttp-pool.type=okhttp",
                PREFIX + ".pools.shared-pool.type=okhttp"));

        // then
        assertTrue(hasLog(events, "connectTimeout=10000"));
        assertTrue(hasLog(events, "readTimeout=60000"));
        assertTrue(hasLog(events, "connectionPool=http-pool"));
    }

    /**
     * 自动模式下未填写名称时按包名截取服务名。
     */
    @Test
    void derivesNameFromPackageInAutoMode() {
        // given
        String expected = ServiceKey.of(AutoNamedApi.class.getPackageName(), 6);
        List<ILoggingEvent> events = new java.util.ArrayList<>();

        // when
        runWithLogs(events, runner.withPropertyValues(packages(AutoNamedApi.class),
                PREFIX + ".auto-name=true", PREFIX + ".service-name-depth=6"));

        // then
        assertTrue(hasLog(events, "name=" + expected));
    }

    /**
     * 自动模式下按服务配置覆盖名称，来源记为 yaml。
     */
    @Test
    void usesConfiguredServiceNameInAutoMode() {
        // given
        String key = ServiceKey.of(AutoConfiguredApi.class.getPackageName(), 6);
        List<ILoggingEvent> events = new java.util.ArrayList<>();

        // when
        runWithLogs(events, runner.withPropertyValues(packages(AutoConfiguredApi.class),
                PREFIX + ".auto-name=true", PREFIX + ".service-name-depth=6",
                PREFIX + ".services." + key + ".name=configured-name"));

        // then
        assertTrue(hasLog(events, "name=configured-name"));
        assertTrue(hasLog(events, "nameSource=YAML"));
    }

    /**
     * 注解里的占位符按环境变量解析，日志记录解析后的值。
     */
    @Test
    void resolvesPlaceholders() {
        // given
        List<ILoggingEvent> events = new java.util.ArrayList<>();

        // when
        runWithLogs(events, runner.withPropertyValues(packages(PlaceholderApi.class),
                "sample.name=resolved-name", "sample.context=resolved-client"));

        // then
        assertTrue(hasLog(events, "name=resolved-name"));
        assertTrue(hasLog(events, "contextId=resolved-client"));
    }

    /**
     * 注解里的 SpEL 表达式会被求值。
     */
    @Test
    void resolvesSpel() {
        // given
        List<ILoggingEvent> events = new java.util.ArrayList<>();

        // when
        runWithLogs(events, runner.withPropertyValues(packages(SpelApi.class)));

        // then
        assertTrue(hasLog(events, "name=spel-name"));
        assertTrue(hasLog(events, "contextId=spel-client"));
    }

    /**
     * 注解强制开启优先于 yaml 关闭，强制关闭优先于 yaml 开启。
     */
    @Test
    void annotationOverridesYamlSwitch() {
        // when / then
        runner.withPropertyValues(packages(ClientForcedApi.class, ClientOffApi.class),
                PREFIX + ".client.enabled=false").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasBean(beanName(ClientForcedApi.class));
            assertThat(context).doesNotHaveBean(beanName(ClientOffApi.class));
        });
    }

    /**
     * 消费端与服务端的扫描包互不影响：只在服务端包里的接口不注册客户端，也不要求服务名。
     */
    @Test
    void keepsClientAndServerPackagesIndependent() {
        // when / then
        runner.withPropertyValues(packages(NamedApi.class),
                        PREFIX + ".server.base-packages=" + ServerOnlyApi.class.getPackageName(),
                        PREFIX + ".server.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasBean(beanName(NamedApi.class));
                    assertThat(context).doesNotHaveBean(beanName(ServerOnlyApi.class));
                });
    }

    /**
     * classpath 缺少 Feign 时跳过装配并打印一条 WARN，应用正常启动。
     */
    @Test
    void skipsWhenFeignIsMissing() {
        // given
        List<ILoggingEvent> events = new java.util.ArrayList<>();
        Logger logger = (Logger) LoggerFactory.getLogger(RemoteFeignMissingClassAutoConfiguration.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        // when
        try {
            new ApplicationContextRunner()
                    .withClassLoader(new FilteredClassLoader("feign"))
                    .withConfiguration(AutoConfigurations.of(RemoteFeignAutoConfiguration.class,
                            RemoteFeignMissingClassAutoConfiguration.class,
                            RemoteFeignServerMissingClassAutoConfiguration.class))
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).doesNotHaveBean(RemoteClientFactory.class);
                    });
            events.addAll(appender.list);
        } finally {
            logger.detachAppender(appender);
        }

        // then
        assertTrue(hasLog(events, "skipped"));
    }

    /**
     * Feign 专属属性：primary 落到 bean 定义，configuration 注册成客户端规格。
     */
    @Test
    void appliesFeignAttributes() {
        // when / then
        runner.withPropertyValues(packages(AttributeApi.class)).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeanFactory().getBeanDefinition(beanName(AttributeApi.class)).isPrimary())
                    .isTrue();
            assertThat(context.getBeansOfType(FeignClientSpecification.class).values())
                    .anySatisfy(specification -> {
                        assertThat(specification.getClassName()).isEqualTo(AttributeApi.class.getName());
                        assertThat(specification.getConfiguration()).containsExactly(AttributeFeignConfig.class);
                    });
        });
    }

    private void runWithLogs(List<ILoggingEvent> events, ApplicationContextRunner configuredRunner) {
        Logger logger = (Logger) LoggerFactory.getLogger(RemoteClientRegistrar.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            configuredRunner.run(context -> {
                assertThat(context).hasNotFailed();
                events.addAll(appender.list);
            });
        } finally {
            logger.detachAppender(appender);
        }
    }

    private boolean hasLog(List<ILoggingEvent> events, String fragment) {
        return events.stream().anyMatch(event -> event.getFormattedMessage().contains(fragment));
    }

    private String packages(Class<?>... types) {
        java.util.Set<String> packages = new java.util.LinkedHashSet<>();
        for (Class<?> type : types) {
            packages.add(type.getPackageName());
        }
        return PREFIX + ".client.base-packages=" + String.join(",", packages);
    }

    private static String beanName(Class<?> type) {
        return type.getName();
    }
}
