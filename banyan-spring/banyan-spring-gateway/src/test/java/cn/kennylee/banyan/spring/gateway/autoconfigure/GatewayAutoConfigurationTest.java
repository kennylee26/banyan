package cn.kennylee.banyan.spring.gateway.autoconfigure;

import cn.kennylee.banyan.spring.gateway.filter.GatewayRequestLogFilter;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import cn.kennylee.banyan.spring.gateway.support.TraceIdSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关自动装配测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class GatewayAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class));

    /** 默认装配日志过滤器、traceId 来源与配置对象。 */
    @Test
    void registersDefaultBeans() {
        // when
        runner.run(context -> {
            // then
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(GatewayProperties.class);
            assertThat(context).hasSingleBean(GatewayRequestLogFilter.class);
            assertThat(context).hasSingleBean(TraceIdSource.class);
        });
    }

    /** 关闭总开关后不注册本模块任何 bean。 */
    @Test
    void registersNoBeansWhenDisabled() {
        // when
        runner.withPropertyValues("banyan.spring.gateway.enabled=false")
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(GatewayProperties.class);
                    assertThat(context).doesNotHaveBean(GatewayRequestLogFilter.class);
                    assertThat(context).doesNotHaveBean(TraceIdSource.class);
                });
    }

    /** 关闭日志子开关后仍装配 traceId 来源。 */
    @Test
    void keepsTraceSourceWhenRequestLogDisabled() {
        // when
        runner.withPropertyValues("banyan.spring.gateway.request-log.enabled=false")
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(GatewayRequestLogFilter.class);
                    assertThat(context).hasSingleBean(TraceIdSource.class);
                });
    }

    /** 缺 Spring Cloud Gateway 必需类时跳过并 WARN，应用正常启动。 */
    @Test
    void skipsAndWarnsWhenRequiredClassMissing() {
        // given
        LogCapture logs = LogCapture.attach(GatewayMissingClassAutoConfiguration.class);
        try {
            // when
            runner.withClassLoader(new FilteredClassLoader("org.springframework.cloud.gateway.filter.GlobalFilter"))
                    .run(context -> {
                        // then
                        assertThat(context).hasNotFailed();
                        assertThat(context).doesNotHaveBean(GatewayProperties.class);
                        assertThat(context).doesNotHaveBean(GatewayRequestLogFilter.class);
                        assertThat(logs.warnMessages()).singleElement().asString()
                                .contains("Spring Cloud Gateway")
                                .contains("banyan-spring-gateway");
                    });
        } finally {
            logs.close();
        }
    }

    /** 使用方已声明同类型过滤器时默认实现让位。 */
    @Test
    void backsOffWhenCustomFilterDeclared() {
        // given
        CustomFilterConfig.CREATED.set(null);

        // when
        runner.withUserConfiguration(CustomFilterConfig.class)
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(GatewayRequestLogFilter.class);
                    assertThat(context.getBean(GatewayRequestLogFilter.class))
                            .isSameAs(CustomFilterConfig.CREATED.get());
                });
    }

    /** 使用方自定义过滤器配置。 */
    @Configuration(proxyBeanMethods = false)
    static class CustomFilterConfig {

        static final AtomicReference<GatewayRequestLogFilter> CREATED = new AtomicReference<>();

        /**
         * 提供自定义日志过滤器。
         *
         * @param properties 网关配置
         * @return 自定义过滤器
         */
        @Bean
        GatewayRequestLogFilter customGatewayRequestLogFilter(GatewayProperties properties) {
            GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> "custom");
            CREATED.set(filter);
            return filter;
        }
    }
}
