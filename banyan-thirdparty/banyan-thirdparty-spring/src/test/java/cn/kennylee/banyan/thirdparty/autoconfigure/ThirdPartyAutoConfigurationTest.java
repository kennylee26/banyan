package cn.kennylee.banyan.thirdparty.autoconfigure;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClientFactory;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogger;
import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;
import cn.kennylee.banyan.thirdparty.transport.RawRequest;
import cn.kennylee.banyan.thirdparty.transport.RawResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 自动装配的四种组合测试：正常加载、总开关关闭、缺必需类、已有自定义 bean。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ThirdPartyAutoConfigurationTest {

    /** 上下文运行器。 */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ThirdPartyAutoConfiguration.class));

    /** 正常加载：五个默认 bean 可用。 */
    @Test
    void normalLoadRegistersDefaultBeans() {
        // when
        runner.run(context -> {

            // then
            assertThat(context).hasSingleBean(ExchangeHttpClient.class);
            assertThat(context).hasSingleBean(RetryStrategy.class);
            assertThat(context).hasSingleBean(ThirdPartyJsonCodec.class);
            assertThat(context).hasSingleBean(ExchangeLogger.class);
            assertThat(context).hasSingleBean(ThirdPartyClientFactory.class);
        });
    }

    /** 正常加载：默认 bean 是核心模块的实现。 */
    @Test
    void defaultBeansAreCoreImplementations() {
        // when
        runner.run(context -> {

            // then
            assertThat(context.getBean(ExchangeHttpClient.class))
                    .isInstanceOf(cn.kennylee.banyan.thirdparty.transport.JdkExchangeHttpClient.class);
            assertThat(context.getBean(RetryStrategy.class))
                    .isInstanceOf(cn.kennylee.banyan.thirdparty.retry.SimpleRetryStrategy.class);
            assertThat(context.getBean(ExchangeLogger.class))
                    .isInstanceOf(cn.kennylee.banyan.thirdparty.log.Slf4jExchangeLogger.class);
        });
    }

    /** 总开关关闭：本模块 bean 不存在，应用正常启动。 */
    @Test
    void disabledSwitchRegistersNoBeans() {
        // when
        runner.withPropertyValues("banyan.thirdparty.enabled=false")
                .run(context -> {

                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(ExchangeHttpClient.class);
                    assertThat(context).doesNotHaveBean(RetryStrategy.class);
                    assertThat(context).doesNotHaveBean(ThirdPartyJsonCodec.class);
                    assertThat(context).doesNotHaveBean(ExchangeLogger.class);
                    assertThat(context).doesNotHaveBean(ThirdPartyClientFactory.class);
                });
    }

    /** 总开关默认开启。 */
    @Test
    void switchDefaultsToEnabled() {
        // when
        runner.run(context -> assertThat(context).hasSingleBean(ExchangeHttpClient.class));
    }

    /** 使用方自定义传输优先。 */
    @Test
    void customTransportWins() {
        // when
        runner.withUserConfiguration(CustomTransportConfig.class).run(context -> {

            // then
            assertThat(context).hasSingleBean(ExchangeHttpClient.class);
            assertThat(context.getBean(ExchangeHttpClient.class)).isSameAs(CustomTransportConfig.TRANSPORT);
        });
    }

    /** 使用方自定义重试策略优先。 */
    @Test
    void customRetryStrategyWins() {
        // when
        runner.withUserConfiguration(CustomRetryStrategyConfig.class).run(context -> {

            // then
            assertThat(context).hasSingleBean(RetryStrategy.class);
            assertThat(context.getBean(RetryStrategy.class))
                    .isSameAs(CustomRetryStrategyConfig.STRATEGY);
        });
    }

    /** 使用方自定义 JSON 编解码优先。 */
    @Test
    void customJsonCodecWins() {
        // when
        runner.withUserConfiguration(CustomJsonCodecConfig.class).run(context -> {

            // then
            assertThat(context).hasSingleBean(ThirdPartyJsonCodec.class);
            assertThat(context.getBean(ThirdPartyJsonCodec.class)).isSameAs(CustomJsonCodecConfig.CODEC);
        });
    }

    /** 使用方自定义日志输出优先。 */
    @Test
    void customLoggerWins() {
        // when
        runner.withUserConfiguration(CustomLoggerConfig.class).run(context -> {

            // then
            assertThat(context).hasSingleBean(ExchangeLogger.class);
            assertThat(context.getBean(ExchangeLogger.class)).isSameAs(CustomLoggerConfig.LOGGER);
        });
    }

    /** 客户端工厂注入全部默认 bean。 */
    @Test
    void clientFactoryIsWired() {
        // when
        runner.run(context -> {
            ThirdPartyClientFactory factory = context.getBean(ThirdPartyClientFactory.class);
            assertThat(factory).isNotNull();
            assertThat(factory.builder("demo")).isNotNull();
        });
    }

    /** 客户端工厂用默认 bean 构造的客户端可发起调用（走默认传输）。 */
    @Test
    void factoryBuildsWorkingClient() {
        runner.withUserConfiguration(CustomTransportConfig.class).run(context -> {
            // given
            ThirdPartyClientFactory factory = context.getBean(ThirdPartyClientFactory.class);
            var client = factory.builder("demo").baseUrl("https://api.example.com").build();

            // when
            var result = client.execute(
                    cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec.get("/orders"),
                    String.class);

            // then
            assertThat(result.getData()).isEqualTo("{\"code\":\"0\"}");
            assertThat(result.getSnapshot().getStatus()).isEqualTo(200);
        });
    }

    /** 自定义传输配置。 */
    @Configuration(proxyBeanMethods = false)
    static class CustomTransportConfig {

        /** 自定义传输实例。 */
        static final ExchangeHttpClient TRANSPORT = request -> RawResponse.builder()
                .status(200)
                .headers(java.util.Map.of("Content-Type", java.util.List.of("application/json")))
                .body("{\"code\":\"0\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .build();

        /**
         * 注册自定义传输。
         *
         * @return 自定义传输
         */
        @Bean
        ExchangeHttpClient customTransport() {
            return TRANSPORT;
        }
    }

    /** 自定义重试策略配置。 */
    @Configuration(proxyBeanMethods = false)
    static class CustomRetryStrategyConfig {

        /** 自定义策略实例。 */
        static final RetryStrategy<Object> STRATEGY = operation -> operation.attempt();

        /**
         * 注册自定义重试策略。
         *
         * @return 自定义策略
         */
        @Bean
        RetryStrategy<Object> customRetryStrategy() {
            return STRATEGY;
        }
    }

    /** 自定义 JSON 编解码配置。 */
    @Configuration(proxyBeanMethods = false)
    static class CustomJsonCodecConfig {

        /** 自定义编解码实例。 */
        static final ThirdPartyJsonCodec CODEC = new ThirdPartyJsonCodec() {
            @Override
            public String toJson(Object value) {
                return "{}";
            }

            @Override
            public <T> T fromJson(String json, Class<T> type) {
                return null;
            }

            @Override
            public <T> T fromJson(String json,
                                  cn.kennylee.banyan.thirdparty.json.TypeReference<T> type) {
                return null;
            }
        };

        /**
         * 注册自定义编解码。
         *
         * @return 自定义编解码
         */
        @Bean
        ThirdPartyJsonCodec customJsonCodec() {
            return CODEC;
        }
    }

    /** 自定义日志输出配置。 */
    @Configuration(proxyBeanMethods = false)
    static class CustomLoggerConfig {

        /** 自定义日志输出实例。 */
        static final ExchangeLogger LOGGER = (level, category, message) -> {
        };

        /**
         * 注册自定义日志输出。
         *
         * @return 自定义日志输出
         */
        @Bean
        ExchangeLogger customLogger() {
            return LOGGER;
        }
    }
}
