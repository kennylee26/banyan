package cn.kennylee.banyan.thirdparty.autoconfigure;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClientFactory;
import cn.kennylee.banyan.thirdparty.fallback.ThirdPartyFallback;
import cn.kennylee.banyan.thirdparty.json.JacksonJsonCodecs;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.json.JsonOptions;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogger;
import cn.kennylee.banyan.thirdparty.log.Slf4jExchangeLogger;
import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import cn.kennylee.banyan.thirdparty.retry.SimpleRetryStrategy;
import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;
import cn.kennylee.banyan.thirdparty.transport.JdkExchangeHttpClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;

/**
 * 第三方 HTTP 防腐层的自动配置。
 *
 * <p>注册传输、重试策略、JSON 编解码、日志输出与客户端工厂；全部
 * {@code @ConditionalOnMissingBean}，使用方定义同类型 bean 即覆盖默认实现。</p>
 *
 * <p>总开关 {@code banyan.thirdparty.enabled} 默认开启；关闭时不注册任何 bean。
 * 配置非法时启动失败（运行时失败不静默降级）。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@AutoConfiguration
@ConditionalOnClass(ObjectMapper.class)
@ConditionalOnProperty(prefix = "banyan.thirdparty", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ThirdPartyProperties.class)
public class ThirdPartyAutoConfiguration {

    /**
     * 注册默认传输（JDK 自带 HTTP 客户端）。
     *
     * @param properties 配置属性
     * @return 传输实现
     */
    @Bean
    @ConditionalOnMissingBean(ExchangeHttpClient.class)
    public ExchangeHttpClient thirdPartyTransport(ThirdPartyProperties properties) {
        properties.validate();
        return new JdkExchangeHttpClient(properties.getConnectTimeout(),
                cn.kennylee.banyan.thirdparty.transport.HttpClientVersion.HTTP_2,
                cn.kennylee.banyan.thirdparty.transport.HttpClientCache.DEFAULT_LIMIT);
    }

    /**
     * 注册默认重试策略（手写循环，不依赖第三方重试库）。
     *
     * @return 重试策略
     */
    @Bean
    @ConditionalOnMissingBean(RetryStrategy.class)
    public RetryStrategy<Object> thirdPartyRetryStrategy() {
        return new SimpleRetryStrategy<>();
    }

    /**
     * 注册默认 JSON 编解码（按默认约定）。
     *
     * @return JSON 编解码
     */
    @Bean
    @ConditionalOnMissingBean(ThirdPartyJsonCodec.class)
    public ThirdPartyJsonCodec thirdPartyJsonCodec() {
        return JacksonJsonCodecs.forOptions(JsonOptions.defaults());
    }

    /**
     * 注册默认日志输出（基于 slf4j）。
     *
     * @return 日志输出
     */
    @Bean
    @ConditionalOnMissingBean(ExchangeLogger.class)
    public ExchangeLogger thirdPartyExchangeLogger() {
        return new Slf4jExchangeLogger();
    }

    /**
     * 注册客户端工厂。
     *
     * @param properties    配置属性
     * @param transport     默认传输
     * @param retryStrategy 默认重试策略
     * @param logger        默认日志输出
     * @param jsonCodec     默认 JSON 编解码
     * @return 客户端工厂
     */
    @Bean
    @ConditionalOnMissingBean(ThirdPartyClientFactory.class)
    public ThirdPartyClientFactory thirdPartyClientFactory(ThirdPartyProperties properties,
                                                           ExchangeHttpClient transport,
                                                           RetryStrategy<?> retryStrategy,
                                                           ExchangeLogger logger,
                                                           ThirdPartyJsonCodec jsonCodec,
                                                           ObjectProvider<ThirdPartyFallback>
                                                                   applicationFallback) {
        return new ThirdPartyClientFactory(properties, transport, retryStrategy, logger, jsonCodec,
                applicationFallback.getIfAvailable());
    }
}
