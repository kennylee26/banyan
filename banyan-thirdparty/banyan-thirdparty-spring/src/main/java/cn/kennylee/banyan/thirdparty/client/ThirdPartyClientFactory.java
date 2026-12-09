package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.commons.log.LoggingOptions;
import cn.kennylee.banyan.thirdparty.autoconfigure.ThirdPartyProperties;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.fallback.Fallback;
import cn.kennylee.banyan.thirdparty.fallback.Fallbacks;
import cn.kennylee.banyan.thirdparty.fallback.ThirdPartyFallback;
import cn.kennylee.banyan.thirdparty.json.JacksonJsonCodecs;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogOptions;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogger;
import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;
import java.util.Set;

/**
 * 第三方客户端工厂：把配置项的默认值与容器里的默认 bean 注入 definition 构建器。
 *
 * <p>使用方在 {@code @Bean} 方法里用它声明第三方客户端；客户端显式设置的项覆盖默认值。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class ThirdPartyClientFactory {

    /** 配置属性。 */
    private final ThirdPartyProperties properties;

    /** 默认传输。 */
    private final ExchangeHttpClient transport;

    /** 默认重试策略。 */
    private final RetryStrategy<?> retryStrategy;

    /** 默认日志输出。 */
    private final ExchangeLogger logger;

    /** 默认 JSON 编解码；使用方自定义编解码时由 definition 接管。 */
    private final ThirdPartyJsonCodec jsonCodec;

    /** 应用级降级策略；为 null 时应用级降级不生效。 */
    private final ThirdPartyFallback applicationFallback;

    /**
     * 构造工厂。
     *
     * @param properties    配置属性，非空
     * @param transport     默认传输，非空
     * @param retryStrategy 默认重试策略，非空
     * @param logger        默认日志输出，非空
     * @param jsonCodec     默认 JSON 编解码，非空
     */
    public ThirdPartyClientFactory(ThirdPartyProperties properties, ExchangeHttpClient transport,
                                   RetryStrategy<?> retryStrategy, ExchangeLogger logger,
                                   ThirdPartyJsonCodec jsonCodec) {
        this(properties, transport, retryStrategy, logger, jsonCodec, null);
    }

    /**
     * 构造工厂，可带应用级降级策略。
     *
     * @param properties          配置属性，非空
     * @param transport           默认传输，非空
     * @param retryStrategy       默认重试策略，非空
     * @param logger              默认日志输出，非空
     * @param jsonCodec           默认 JSON 编解码，非空
     * @param applicationFallback 应用级降级策略；为 null 时应用级降级不生效
     */
    public ThirdPartyClientFactory(ThirdPartyProperties properties, ExchangeHttpClient transport,
                                   RetryStrategy<?> retryStrategy, ExchangeLogger logger,
                                   ThirdPartyJsonCodec jsonCodec, ThirdPartyFallback applicationFallback) {
        this.properties = properties;
        this.transport = transport;
        this.retryStrategy = retryStrategy;
        this.logger = logger;
        this.jsonCodec = jsonCodec;
        this.applicationFallback = applicationFallback;
    }

    /**
     * 开始声明一个第三方客户端，已注入配置项的默认值与容器里的默认 bean。
     *
     * @param name 客户端名称，非空
     * @return definition 构建器
     */
    public ThirdPartyClientBuilder builder(String name) {
        return ThirdPartyClients.builder(name)
                .defaultConnectTimeout(properties.getConnectTimeout())
                .defaultReadTimeout(properties.getReadTimeout())
                .defaultRetry(properties.toRetrySettings())
                .defaultLogging(toLogOptions())
                .defaultTransport(transport)
                .defaultRetryStrategy(retryStrategy)
                .defaultLogger(logger)
                .defaultJsonCodecFactory(JacksonJsonCodecs::forOptions)
                .defaultSnapshotBodyLimit(properties.getSnapshot().getBodyLimit().toBytes() > 0
                        ? (int) Math.min(properties.getSnapshot().getBodyLimit().toBytes(),
                                Integer.MAX_VALUE)
                        : 1)
                .applicationFallback(resolveApplicationFallback())
                .applicationFallbackEnabled(applicationFallback != null
                        && properties.getFallback().isEnabled());
    }

    /**
     * 解析应用级降级策略：开关开启且注册了 bean 时，按配置的可降级类别过滤。
     *
     * @return 应用级降级策略；不生效时为 null
     */
    private Fallback resolveApplicationFallback() {
        if (applicationFallback == null || !properties.getFallback().isEnabled()) {
            return null;
        }
        Set<FailureCategory> allowed = properties.getFallback().getOn();
        Fallback delegate = applicationFallback;
        return Fallbacks.on(allowed, delegate);
    }

    /**
     * 获取默认 JSON 编解码。
     *
     * @return 默认编解码
     */
    public ThirdPartyJsonCodec getJsonCodec() {
        return jsonCodec;
    }

    /** 把日志配置转为日志选项。 */
    private ExchangeLogOptions toLogOptions() {
        ThirdPartyProperties.Logging logging = properties.getLogging();
        LoggingOptions base = new LoggingOptions();
        base.setMaskSensitive(logging.isMaskSensitive());
        base.setMaskedHeaders(logging.getMaskedHeaders());
        base.setIgnoredHeaders(logging.getIgnoredHeaders());
        base.setMaxBodyLength(logging.getMaxBodyLength());
        return ExchangeLogOptions.of(base)
                .enabled(logging.isEnabled())
                .summaryLevel(logging.getSummaryLevel())
                .headerLevel(logging.getHeaderLevel())
                .bodyLevel(logging.getBodyLevel());
    }
}
