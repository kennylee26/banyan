package cn.kennylee.banyan.spring.gateway.error;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayMissingClassAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 统一异常开关与让位测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ErrorHandlerSwitchTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class));

    /** 默认装配本模块异常处理器。 */
    @Test
    void registersHandlerByDefault() {
        // when
        runner.run(context -> {
            // then
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(GatewayErrorWebExceptionHandler.class);
        });
    }

    /** error-handler.enabled=false 时容器中无本模块处理器。 */
    @Test
    void registersNoHandlerWhenDisabled() {
        // when
        runner.withPropertyValues("banyan.spring.gateway.error-handler.enabled=false")
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(GatewayErrorWebExceptionHandler.class);
                    assertThat(context).doesNotHaveBean(ErrorWebExceptionHandler.class);
                });
    }

    /** 应用注册了自己的同类型处理器时默认实现让位。 */
    @Test
    void backsOffWhenCustomHandlerDeclared() {
        // given
        CustomErrorHandlerConfig.CREATED.set(null);

        // when
        runner.withUserConfiguration(CustomErrorHandlerConfig.class)
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(GatewayErrorWebExceptionHandler.class);
                    assertThat(context).hasSingleBean(ErrorWebExceptionHandler.class);
                    assertThat(context.getBean(ErrorWebExceptionHandler.class))
                            .isSameAs(CustomErrorHandlerConfig.CREATED.get());
                });
    }

    /** 缺必需类时跳过并 WARN，应用正常启动。 */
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
                        assertThat(context).doesNotHaveBean(GatewayErrorWebExceptionHandler.class);
                        assertThat(logs.warnMessages()).singleElement().asString()
                                .contains("Spring Cloud Gateway")
                                .contains("banyan-spring-gateway");
                    });
        } finally {
            logs.close();
        }
    }

    /** 使用方自定义异常处理器配置。 */
    @Configuration(proxyBeanMethods = false)
    static class CustomErrorHandlerConfig {

        static final AtomicReference<ErrorWebExceptionHandler> CREATED = new AtomicReference<>();

        /**
         * 提供自定义异常处理器。
         *
         * @return 自定义处理器
         */
        @Bean
        ErrorWebExceptionHandler customErrorWebExceptionHandler() {
            ErrorWebExceptionHandler handler = (exchange, ex) -> Mono.empty();
            CREATED.set(handler);
            return handler;
        }
    }
}
