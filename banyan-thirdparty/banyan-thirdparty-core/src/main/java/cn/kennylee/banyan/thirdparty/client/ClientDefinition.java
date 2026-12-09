package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.fallback.Fallback;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.json.JsonOptions;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogOptions;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogger;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;

import java.time.Duration;

/**
 * 一个第三方客户端的完整 definition：流程读取的全部配置。
 *
 * @author kennylee
 * @since 0.1.0
 */
final class ClientDefinition {

    /** 客户端名称。 */
    private final String name;

    /** 基础地址。 */
    private final String baseUrl;

    /** 日志坐标。 */
    private final String logCoordinate;

    /** 连接超时。 */
    private final Duration connectTimeout;

    /** 读取超时。 */
    private final Duration readTimeout;

    /** 第三方声明的差异点。 */
    private final ClientHooks hooks;

    /** 重试设置。 */
    private final RetrySettings retrySettings;

    /** 重试策略；为 null 时用默认策略。 */
    private final RetryStrategy<?> retryStrategy;

    /** 传输实现；为 null 时用默认传输。 */
    private final ExchangeHttpClient transport;

    /** 客户端级降级。 */
    private final Fallback fallback;

    /** 应用级降级。 */
    private final Fallback applicationFallback;

    /** 应用级降级开关。 */
    private final boolean applicationFallbackEnabled;

    /** 日志选项。 */
    private final ExchangeLogOptions logOptions;

    /** 日志输出；为 null 时用默认实现。 */
    private final ExchangeLogger logger;

    /** 快照报文上限（字符数）。 */
    private final int snapshotBodyLimit;

    /** JSON 约定。 */
    private final JsonOptions jsonOptions;

    /** JSON 请求体的内容类型覆盖。 */
    private final String jsonContentType;

    /** 按第三方的自定义 JSON 编解码。 */
    private final ThirdPartyJsonCodec jsonCodec;

    ClientDefinition(String name, String baseUrl, String logCoordinate, Duration connectTimeout,
                     Duration readTimeout, ClientHooks hooks, RetrySettings retrySettings,
                     RetryStrategy<?> retryStrategy, ExchangeHttpClient transport, Fallback fallback,
                     Fallback applicationFallback, boolean applicationFallbackEnabled,
                     ExchangeLogOptions logOptions, ExchangeLogger logger, int snapshotBodyLimit,
                     JsonOptions jsonOptions, String jsonContentType, ThirdPartyJsonCodec jsonCodec) {
        this.name = name;
        this.baseUrl = baseUrl;
        this.logCoordinate = logCoordinate;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
        this.hooks = hooks;
        this.retrySettings = retrySettings;
        this.retryStrategy = retryStrategy;
        this.transport = transport;
        this.fallback = fallback;
        this.applicationFallback = applicationFallback;
        this.applicationFallbackEnabled = applicationFallbackEnabled;
        this.logOptions = logOptions;
        this.logger = logger;
        this.snapshotBodyLimit = snapshotBodyLimit;
        this.jsonOptions = jsonOptions;
        this.jsonContentType = jsonContentType;
        this.jsonCodec = jsonCodec;
    }

    String getName() {
        return name;
    }

    String getBaseUrl() {
        return baseUrl;
    }

    String getLogCoordinate() {
        return logCoordinate;
    }

    Duration getConnectTimeout() {
        return connectTimeout;
    }

    Duration getReadTimeout() {
        return readTimeout;
    }

    ClientHooks getHooks() {
        return hooks;
    }

    RetrySettings getRetrySettings() {
        return retrySettings;
    }

    RetryStrategy<?> getRetryStrategy() {
        return retryStrategy;
    }

    ExchangeHttpClient getTransport() {
        return transport;
    }

    Fallback getApplicationFallback() {
        return applicationFallback;
    }

    boolean isApplicationFallbackEnabled() {
        return applicationFallbackEnabled;
    }

    Fallback getFallback() {
        return fallback;
    }

    ExchangeLogger getLogger() {
        return logger;
    }

    int getSnapshotBodyLimit() {
        return snapshotBodyLimit;
    }

    ExchangeLogOptions getLogOptions() {
        return logOptions;
    }

    JsonOptions getJsonOptions() {
        return jsonOptions;
    }

    String getJsonContentType() {
        return jsonContentType;
    }

    ThirdPartyJsonCodec getJsonCodec() {
        return jsonCodec;
    }
}
