package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.exchange.MutableRequest;
import cn.kennylee.banyan.thirdparty.exchange.Shape;
import cn.kennylee.banyan.thirdparty.exchange.RawResponseView;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.fallback.Fallback;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.json.JsonOptions;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogOptions;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogger;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;

import java.time.Duration;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 第三方客户端 definition 的构建器：声明这个第三方与别家不同的地方。
 *
 * <p>公共行为（请求组装、鉴权与签名的调用时机、发送与计时、判定、解码、快照、日志、
 * 重试、降级）由流程保证，这里只声明差异。未声明的项使用默认值。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ThirdPartyClientBuilder {

    /** 客户端名称。 */
    private final String name;

    /** 基础地址。 */
    private String baseUrl = "";

    /** 日志坐标。 */
    private String logCoordinate;

    /** 连接超时。 */
    private Duration connectTimeout = Duration.ofSeconds(3);

    /** 读取超时。 */
    private Duration readTimeout = Duration.ofSeconds(20);

    /** 令牌来源。 */
    private Supplier<String> tokenSupplier;

    /** 令牌失效函数。 */
    private Runnable tokenEvictor;

    /** 鉴权注入函数。 */
    private BiConsumer<MutableRequest, String> authApplier;

    /** 签名函数。 */
    private Consumer<MutableRequest> requestSigner;

    /** 成功判定函数。 */
    private Predicate<RawResponseView> successWhen;

    /** 错误分类函数。 */
    private Function<RawResponseView, Failure> errorClassifier;

    /** 响应解包函数。 */
    private ClientHooks.ResponseDecoder responseDecoder;

    /** 重试设置。 */
    private RetrySettings retrySettings = RetrySettings.defaults();

    /** 重试策略；为 null 时用默认策略。 */
    private RetryStrategy<?> retryStrategy;

    /** 传输实现；为 null 时用默认传输。 */
    private ExchangeHttpClient transport;

    /** 客户端级降级。 */
    private Fallback fallback;

    /** 应用级降级。 */
    private Fallback applicationFallback;

    /** 应用级降级开关，默认关闭。 */
    private boolean applicationFallbackEnabled;

    /** 日志选项。 */
    private ExchangeLogOptions logOptions = ExchangeLogOptions.defaults();

    /** 快照报文上限（字符数）。 */
    private int snapshotBodyLimit = cn.kennylee.banyan.thirdparty.exchange
            .ExchangeSnapshot.DEFAULT_BODY_LIMIT;

    /** 日志输出；为 null 时用基于 slf4j 的默认实现。 */
    private ExchangeLogger logger;

    /** JSON 约定。 */
    private JsonOptions jsonOptions = JsonOptions.defaults();

    /** JSON 请求体的内容类型覆盖。 */
    private String jsonContentType;

    /** 按第三方的自定义 JSON 编解码。 */
    private ThirdPartyJsonCodec jsonCodec;

    /** 按约定构造编解码的工厂；为 null 时未配置编解码。 */
    private java.util.function.Function<JsonOptions, ThirdPartyJsonCodec> jsonCodecFactory;

    ThirdPartyClientBuilder(String name) {
        this.name = Objects.requireNonNull(name, "客户端名称不能为空");
    }

    /**
     * 设置基础地址。路径以 http 开头时忽略。
     *
     * @param baseUrl 基础地址
     * @return 本构建器
     */
    public ThirdPartyClientBuilder baseUrl(String baseUrl) {
        this.baseUrl = baseUrl == null ? "" : baseUrl;
        return this;
    }

    /**
     * 设置日志坐标，进每条日志。
     *
     * @param logCoordinate 日志坐标；未设置时用客户端名称
     * @return 本构建器
     */
    public ThirdPartyClientBuilder logCoordinate(String logCoordinate) {
        this.logCoordinate = logCoordinate;
        return this;
    }

    /**
     * 设置连接超时。默认传输按实例生效。
     *
     * @param connectTimeout 连接超时
     * @return 本构建器
     */
    public ThirdPartyClientBuilder connectTimeout(Duration connectTimeout) {
        this.connectTimeout = Objects.requireNonNull(connectTimeout, "连接超时不能为空");
        return this;
    }

    /**
     * 设置读取超时。
     *
     * @param readTimeout 读取超时
     * @return 本构建器
     */
    public ThirdPartyClientBuilder readTimeout(Duration readTimeout) {
        this.readTimeout = Objects.requireNonNull(readTimeout, "读取超时不能为空");
        return this;
    }

    /**
     * 设置令牌来源与失效函数。
     *
     * @param tokenSupplier 令牌来源，非空
     * @param tokenEvictor  令牌失效函数，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder tokenSupplier(Supplier<String> tokenSupplier, Runnable tokenEvictor) {
        this.tokenSupplier = Objects.requireNonNull(tokenSupplier, "令牌来源不能为空");
        this.tokenEvictor = Objects.requireNonNull(tokenEvictor, "令牌失效函数不能为空");
        return this;
    }

    /**
     * 设置鉴权注入函数：把令牌写进待发请求。
     *
     * @param authApplier 鉴权注入函数，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder authApplier(BiConsumer<MutableRequest, String> authApplier) {
        this.authApplier = Objects.requireNonNull(authApplier, "鉴权注入函数不能为空");
        return this;
    }

    /**
     * 设置签名函数：可读可写整份待发请求。
     *
     * @param requestSigner 签名函数，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder requestSigner(Consumer<MutableRequest> requestSigner) {
        this.requestSigner = Objects.requireNonNull(requestSigner, "签名函数不能为空");
        return this;
    }

    /**
     * 设置成功判定函数。未设置时 2xx 视为成功。
     *
     * @param successWhen 成功判定函数，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder successWhen(Predicate<RawResponseView> successWhen) {
        this.successWhen = Objects.requireNonNull(successWhen, "成功判定函数不能为空");
        return this;
    }

    /**
     * 设置错误分类函数。返回空时交回默认判定。
     *
     * @param errorClassifier 错误分类函数，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder errorClassifier(Function<RawResponseView, Failure> errorClassifier) {
        this.errorClassifier = Objects.requireNonNull(errorClassifier, "错误分类函数不能为空");
        return this;
    }

    /**
     * 设置响应解包函数。未设置时按整个响应体反序列化。
     *
     * @param responseDecoder 响应解包函数，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder responseDecoder(ClientHooks.ResponseDecoder responseDecoder) {
        this.responseDecoder = Objects.requireNonNull(responseDecoder, "响应解包函数不能为空");
        return this;
    }

    /**
     * 设置重试设置。
     *
     * @param retrySettings 重试设置，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder retry(RetrySettings retrySettings) {
        this.retrySettings = Objects.requireNonNull(retrySettings, "重试设置不能为空");
        return this;
    }

    /**
     * 设置重试策略。为 null 时用默认策略。
     *
     * @param retryStrategy 重试策略
     * @return 本构建器
     */
    public ThirdPartyClientBuilder retryStrategy(RetryStrategy<?> retryStrategy) {
        this.retryStrategy = retryStrategy;
        return this;
    }

    /**
     * 设置传输实现。为 null 时用默认传输。
     *
     * @param transport 传输实现
     * @return 本构建器
     */
    public ThirdPartyClientBuilder transport(ExchangeHttpClient transport) {
        this.transport = transport;
        return this;
    }

    /**
     * 设置客户端级降级，作用于该第三方的全部接口。
     *
     * @param fallback 降级策略
     * @return 本构建器
     */
    public ThirdPartyClientBuilder fallback(Fallback fallback) {
        this.fallback = fallback;
        return this;
    }

    /**
     * 设置应用级降级策略。需同时开启 {@link #applicationFallbackEnabled(boolean)} 才生效。
     *
     * @param applicationFallback 应用级降级策略
     * @return 本构建器
     */
    public ThirdPartyClientBuilder applicationFallback(Fallback applicationFallback) {
        this.applicationFallback = applicationFallback;
        return this;
    }

    /**
     * 设置应用级降级开关，默认关闭。关闭时不影响客户端级与接口级降级。
     *
     * @param enabled true 表示开启
     * @return 本构建器
     */
    public ThirdPartyClientBuilder applicationFallbackEnabled(boolean enabled) {
        this.applicationFallbackEnabled = enabled;
        return this;
    }

    /**
     * 设置快照报文上限。快照里保存的请求体与响应体超过该上限时截断并标记。
     *
     * @param snapshotBodyLimit 上限（字符数），正整数
     * @return 本构建器
     */
    public ThirdPartyClientBuilder snapshotBodyLimit(int snapshotBodyLimit) {
        if (snapshotBodyLimit < 1) {
            throw new IllegalArgumentException("快照报文上限必须为正整数: " + snapshotBodyLimit);
        }
        this.snapshotBodyLimit = snapshotBodyLimit;
        return this;
    }

    /**
     * 注入应用级默认快照报文上限。客户端显式设置后以客户端为准。
     *
     * @param snapshotBodyLimit 上限（字符数），正整数
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultSnapshotBodyLimit(int snapshotBodyLimit) {
        return snapshotBodyLimit(snapshotBodyLimit);
    }

    /**
     * 设置日志选项。
     *
     * @param logOptions 日志选项，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder logging(ExchangeLogOptions logOptions) {
        this.logOptions = Objects.requireNonNull(logOptions, "日志选项不能为空");
        return this;
    }

    /**
     * 设置日志输出实现。为 null 时用基于 slf4j 的默认实现。
     *
     * @param logger 日志输出实现
     * @return 本构建器
     */
    public ThirdPartyClientBuilder logger(ExchangeLogger logger) {
        this.logger = logger;
        return this;
    }

    /**
     * 设置该第三方的 JSON 约定。
     *
     * @param jsonOptions JSON 约定，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder jsonOptions(JsonOptions jsonOptions) {
        this.jsonOptions = Objects.requireNonNull(jsonOptions, "JSON 约定不能为空");
        return this;
    }

    /**
     * 覆盖 JSON 请求体的内容类型。
     *
     * @param jsonContentType 内容类型；为 null 时用默认值
     * @return 本构建器
     */
    public ThirdPartyClientBuilder jsonContentType(String jsonContentType) {
        this.jsonContentType = jsonContentType;
        return this;
    }

    /**
     * 设置该第三方的自定义 JSON 编解码。设置后不再套用默认实现与 JSON 约定。
     *
     * @param jsonCodec 自定义编解码
     * @return 本构建器
     */
    public ThirdPartyClientBuilder jsonCodec(ThirdPartyJsonCodec jsonCodec) {
        this.jsonCodec = jsonCodec;
        return this;
    }

    /**
     * 注入应用级默认连接超时。客户端显式设置后以客户端为准。
     *
     * @param connectTimeout 默认连接超时，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = Objects.requireNonNull(connectTimeout, "默认连接超时不能为空");
        return this;
    }

    /**
     * 注入应用级默认读取超时。客户端显式设置后以客户端为准。
     *
     * @param readTimeout 默认读取超时，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultReadTimeout(Duration readTimeout) {
        this.readTimeout = Objects.requireNonNull(readTimeout, "默认读取超时不能为空");
        return this;
    }

    /**
     * 注入应用级默认重试设置。客户端显式设置后以客户端为准。
     *
     * @param retrySettings 默认重试设置，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultRetry(RetrySettings retrySettings) {
        this.retrySettings = Objects.requireNonNull(retrySettings, "默认重试设置不能为空");
        return this;
    }

    /**
     * 注入应用级默认日志选项。客户端显式设置后以客户端为准。
     *
     * @param logOptions 默认日志选项，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultLogging(ExchangeLogOptions logOptions) {
        this.logOptions = Objects.requireNonNull(logOptions, "默认日志选项不能为空");
        return this;
    }

    /**
     * 注入应用级默认 JSON 约定。客户端显式设置后以客户端为准。
     *
     * @param jsonOptions 默认 JSON 约定，非空
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultJsonOptions(JsonOptions jsonOptions) {
        this.jsonOptions = Objects.requireNonNull(jsonOptions, "默认 JSON 约定不能为空");
        return this;
    }

    /**
     * 注入应用级默认传输实现。客户端显式设置后以客户端为准。
     *
     * @param transport 默认传输实现
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultTransport(ExchangeHttpClient transport) {
        this.transport = transport;
        return this;
    }

    /**
     * 注入应用级默认重试策略。客户端显式设置后以客户端为准。
     *
     * @param retryStrategy 默认重试策略
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultRetryStrategy(RetryStrategy<?> retryStrategy) {
        this.retryStrategy = retryStrategy;
        return this;
    }

    /**
     * 注入应用级默认日志输出。客户端显式设置后以客户端为准。
     *
     * @param logger 默认日志输出
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultLogger(ExchangeLogger logger) {
        this.logger = logger;
        return this;
    }

    /**
     * 注入应用级默认 JSON 编解码工厂。客户端显式设置后以客户端为准。
     *
     * @param jsonCodecFactory 按约定构造编解码的工厂
     * @return 本构建器
     */
    public ThirdPartyClientBuilder defaultJsonCodecFactory(
            java.util.function.Function<JsonOptions, ThirdPartyJsonCodec> jsonCodecFactory) {
        this.jsonCodecFactory = jsonCodecFactory;
        return this;
    }

    /**
     * 构建客户端。
     *
     * @return 客户端实例
     */
    public ThirdPartyClient build() {
        ThirdPartyJsonCodec effectiveCodec = jsonCodec;
        if (effectiveCodec == null && jsonCodecFactory != null) {
            effectiveCodec = jsonCodecFactory.apply(jsonOptions);
        }
        ClientHooks hooks = new ClientHooks(tokenSupplier, tokenEvictor, authApplier, requestSigner,
                successWhen, errorClassifier, responseDecoder);
        ClientDefinition definition = new ClientDefinition(name, baseUrl, logCoordinate,
                connectTimeout, readTimeout, hooks, retrySettings, retryStrategy, transport,
                fallback, applicationFallback, applicationFallbackEnabled,
                logOptions, logger, snapshotBodyLimit, jsonOptions, jsonContentType, effectiveCodec);
        return new DefaultThirdPartyClient(definition);
    }
}
