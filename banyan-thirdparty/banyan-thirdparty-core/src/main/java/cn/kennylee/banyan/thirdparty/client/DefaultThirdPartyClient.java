package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.thirdparty.exchange.AttemptRecord;
import cn.kennylee.banyan.thirdparty.exchange.BodyForm;
import cn.kennylee.banyan.thirdparty.exchange.ContentTypes;
import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.ExchangeSnapshot;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.exchange.MutableRequest;
import cn.kennylee.banyan.thirdparty.exchange.RawResponseView;
import cn.kennylee.banyan.thirdparty.exchange.Shape;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.fallback.FailureContext;
import cn.kennylee.banyan.thirdparty.fallback.Fallback;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.json.JsonNode;
import cn.kennylee.banyan.thirdparty.json.TypeReference;
import cn.kennylee.banyan.thirdparty.log.ExchangeMasking;
import cn.kennylee.banyan.thirdparty.retry.RetryDecision;
import cn.kennylee.banyan.thirdparty.retry.RetryDecisions;
import cn.kennylee.banyan.thirdparty.retry.RetryOperation;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import cn.kennylee.banyan.thirdparty.retry.SimpleRetryStrategy;
import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;
import cn.kennylee.banyan.thirdparty.transport.JdkExchangeHttpClient;
import cn.kennylee.banyan.thirdparty.transport.RawRequest;
import cn.kennylee.banyan.thirdparty.transport.RawResponse;
import cn.kennylee.banyan.thirdparty.transport.TransportException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.UUID;

/**
 * 第三方客户端的流程实现：十步固定顺序，所有第三方一致。
 *
 * <ol>
 *   <li>组装：从请求描述生成全新的待发请求</li>
 *   <li>鉴权注入：取令牌并写进请求</li>
 *   <li>签名：签名函数可读可写整份待发请求</li>
 *   <li>发送：交给传输层，流程计时</li>
 *   <li>判定：状态码、错误分类、成功判定</li>
 *   <li>解码：响应解包与 JSON 反序列化</li>
 *   <li>产出：结果对象或异常，都带交换快照</li>
 *   <li>日志：三层级别，每次尝试都留痕</li>
 *   <li>重试：交给重试策略，每次尝试从第 1 步重新开始</li>
 *   <li>降级：重试用尽后按三层配置降级</li>
 * </ol>
 *
 * <p>第 1–3 步每次尝试全部重跑，且每次都从请求描述重新组装：上一次尝试的改动不残留，
 * 因此签名与鉴权函数不需要自己保证幂等。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class DefaultThirdPartyClient implements ThirdPartyClient {

    /** definition。 */
    private final ClientDefinition definition;

    /** 第三方声明的差异点。 */
    private final ClientHooks hooks;

    /** 传输实现。 */
    private final ExchangeHttpClient transport;

    /** 重试策略。 */
    private final RetryStrategy<ExchangeResult<?>> retryStrategy;

    /** 交换日志。 */
    private final ExchangeLogging logging;

    /**
     * 构造客户端。
     *
     * @param definition 客户端 definition
     */
    DefaultThirdPartyClient(ClientDefinition definition) {
        this.definition = definition;
        this.hooks = definition.getHooks();
        // 未提供传输实现时用核心模块的默认 JDK 传输
        this.transport = definition.getTransport() == null
                ? defaultTransport(definition.getConnectTimeout())
                : definition.getTransport();
        this.retryStrategy = castStrategy(definition.getRetryStrategy());
        this.logging = new ExchangeLogging(definition.getLogOptions(), definition.getLogger());
    }

    @SuppressWarnings("unchecked")
    private static RetryStrategy<ExchangeResult<?>> castStrategy(RetryStrategy<?> strategy) {
        return (RetryStrategy<ExchangeResult<?>>) (strategy == null
                ? new SimpleRetryStrategy<ExchangeResult<?>>()
                : strategy);
    }

    /** 未指定传输时按客户端连接超时构造默认 JDK 传输，避免实例级 3 秒默认值盖掉客户端配置。 */
    private static ExchangeHttpClient defaultTransport(Duration connectTimeout) {
        return connectTimeout == null
                ? new JdkExchangeHttpClient()
                : JdkExchangeHttpClient.withConnectTimeout(connectTimeout);
    }

    /** 异常摘要里的地址脱敏，查询串中的签名/令牌不进异常消息。 */
    private String maskedUrl(String url) {
        return ExchangeMasking.url(url, definition.getLogOptions());
    }

    @Override
    public String name() {
        return definition.getName();
    }

    @Override
    public <T> ExchangeResult<T> execute(HttpRequestSpec spec, Class<T> type) {
        return call(spec, new Shape.Typed(type));
    }

    @Override
    public <T> ExchangeResult<T> execute(HttpRequestSpec spec, TypeReference<T> type) {
        return call(spec, new Shape.Generic(type));
    }

    @Override
    public ExchangeResult<String> executeForText(HttpRequestSpec spec) {
        return call(spec, new Shape.Text());
    }

    @Override
    public ExchangeResult<byte[]> executeForBytes(HttpRequestSpec spec) {
        return call(spec, new Shape.Bytes());
    }

    @Override
    public ExchangeResult<Void> execute(HttpRequestSpec spec) {
        return call(spec, new Shape.None());
    }

    @SuppressWarnings("unchecked")
    private <T> ExchangeResult<T> call(HttpRequestSpec spec, Shape shape) {
        RetrySettings settings = effectiveSettings(spec);
        CallState state = new CallState(spec, shape, settings.getMaxAttempts());
        try {
            ExchangeResult<T> result = (ExchangeResult<T>) retryStrategy.execute(
                    new AttemptOperation(state, settings));
            // 摘要层只在最后输出一行
            logging.summary(result.getSnapshot(), null, ExchangeLogging.resultOf(null));
            return result;
        } catch (ThirdPartyException e) {
            // 第 10 步：降级，只在重试用尽之后执行
            ExchangeResult<?> degraded = tryFallback(e, state, shape);
            if (degraded != null) {
                // 降级生效的摘要固定为 WARN（原始失败可能属服务器类，但降级已生效）
                logging.summary(degraded.getSnapshot(), e.getFailure(),
                        ExchangeLogging.degradedResult(), org.slf4j.event.Level.WARN);
                return (ExchangeResult<T>) degraded;
            }
            logging.summary(state.buildSnapshot(), e.getFailure(), ExchangeLogging.resultOf(e.getFailure()));
            throw enrich(e, state);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("调用流程异常: " + definition.getName(), e);
        }
    }

    /**
     * 尝试降级。查找顺序：接口级、客户端级、应用级，高优先级整体覆盖低优先级。
     *
     * <p>降级策略抛异常或返回空时返回 null，由调用方继续抛出原始失败。
     * 降级值类型与目标返回类型不符时抛异常，不做静默转换。</p>
     *
     * @param failure 原始失败
     * @param state   调用状态
     * @param shape   返回形态
     * @return 降级结果；不降级时为 null
     */
    private ExchangeResult<?> tryFallback(ThirdPartyException failure, CallState state, Shape shape) {
        Fallback fallback = resolveFallback(state.spec);
        if (fallback == null) {
            return null;
        }
        Class<?> targetType = shape.rawType();
        FailureContext context = new FailureContext(definition.getName(), state.spec, targetType,
                failure.getFailure(), state.buildSnapshot());
        Object value;
        try {
            value = fallback.fallback(context);
            if (value != null || targetType == null) {
                logging.fallbackApplied(state.prefix(), failure.getFailure().getCategory(),
                        failure.getFailure().getVendorMessage());
            }
        } catch (RuntimeException e) {
            logging.fallbackFailed(state.prefix(), e.getMessage());
            // 降级自身失败不吞掉原始失败：继续抛原始失败，降级异常挂为被抑制的异常
            ThirdPartyException original = enrich(failure, state);
            original.addSuppressed(e);
            throw original;
        }
        // 降级策略返回空一律不降级：不管有没有目标返回类型（spec「降级返回空时调用继续抛出原始失败」）
        if (value == null) {
            return null;
        }
        // 无返回体的调用没有业务数据：降级值只用于表达「降级生效」，数据丢弃
        if (shape instanceof Shape.None) {
            return ExchangeResult.degraded(null, state.degradedSnapshot(), failure.getFailure());
        }
        if (targetType != null && !targetType.isInstance(value)) {
            Failure mismatch = Failure.ofCustom("FALLBACK_TYPE_MISMATCH", null,
                    "降级值类型 " + value.getClass().getName() + " 与目标类型 " + targetType.getName() + " 不符");
            throw ThirdPartyException.of(definition.getName(), mismatch,
                    ErrorCode.THIRDPARTY_FALLBACK_TYPE_MISMATCH, null)
                    .withSnapshot(state.buildSnapshot());
        }
        return ExchangeResult.degraded(value, state.degradedSnapshot(), failure.getFailure());
    }

    /**
     * 按三层查找降级策略：接口级、客户端级、应用级。命中高优先级层即整体使用该层，不叠加。
     *
     * @param spec 请求描述
     * @return 降级策略；三层都未配置时为 null
     */
    private Fallback resolveFallback(HttpRequestSpec spec) {
        if (spec.isFallbackDisabled()) {
            return null;
        }
        if (spec.getFallbackOverride() != null) {
            return spec.getFallbackOverride();
        }
        if (definition.getFallback() != null) {
            return definition.getFallback();
        }
        if (definition.isApplicationFallbackEnabled() && definition.getApplicationFallback() != null) {
            return definition.getApplicationFallback();
        }
        return null;
    }

    private RetrySettings effectiveSettings(HttpRequestSpec spec) {
        Integer override = spec.getMaxAttemptsOverride();
        return override == null ? definition.getRetrySettings() : definition.getRetrySettings().maxAttempts(override);
    }

    private ThirdPartyException enrich(ThirdPartyException exception, CallState state) {
        if (exception.getSnapshot() == null) {
            exception.withSnapshot(state.buildSnapshot());
        }
        return exception;
    }

    /** 一次调用的可变状态：尝试记录、令牌失效重试次数、最后一次请求与响应。 */
    /**
     * 嵌套类型 CallState。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private final class CallState {

        private final HttpRequestSpec spec;

        private final Shape shape;

        private final List<AttemptRecord> records = new ArrayList<>();

        private final String exchangeId = UUID.randomUUID().toString().replace("-", "").substring(0, 8);

        private final long startedAt = System.currentTimeMillis();

        private int attempts;

        private int authRetries;

        private MutableRequest lastRequest;

        /** 最后一次尝试实际发出的请求（含流程补的内容类型头）。 */
        private RawRequest lastRawRequest;

        private RawResponse lastResponse;

        private String lastResponseText;

        private long lastDurationMillis;

        /** 本次生效的读取超时。 */
        private Duration readTimeout;

        /** 本次生效的连接超时。 */
        private Duration connectTimeout;

        /** 组装或签名阶段是否失败；失败时快照记未签名的请求。 */
        private boolean assemblyFailed;

        /** 本次生效的普通重试上限。 */
        private int effectiveMaxAttempts;

        /** 已发生的普通尝试次数（不含令牌失效重试）。 */
        private int normalAttempts;

        private ExchangeSnapshot buildSnapshot() {
            return buildSnapshot(false);
        }

        private ExchangeSnapshot degradedSnapshot() {
            return buildSnapshot(true);
        }

        private ExchangeSnapshot buildSnapshot(boolean degraded) {
            ExchangeSnapshot.Builder builder = ExchangeSnapshot.builder()
                    .exchangeId(exchangeId)
                    .clientName(definition.getName())
                    .logCoordinate(logCoordinate(spec))
                    .method(lastRequest == null ? spec.method() : lastRequest.method())
                    .url(snapshotUrl())
                    .rawRequestHeaders(snapshotRequestHeaders())
                    .sanitizeHeaders(definition.getLogOptions().getLogging())
                    .status(lastResponse == null ? 0 : lastResponse.getStatus())
                    .rawResponseHeaders(lastResponse == null ? Map.of() : lastResponse.getHeaders())
                    .durationMillis(lastDurationMillis)
                    .totalDurationMillis(System.currentTimeMillis() - startedAt)
                    .attempts(attempts)
                    .maxAttempts(effectiveMaxAttempts)
                    .authRetries(authRetries)
                    .readTimeout(readTimeout)
                    .connectTimeout(connectTimeout)
                    .degraded(degraded)
                    .bodyLimit(definition.getSnapshotBodyLimit())
                    .attemptRecords(records);
            if (lastRequest != null) {
                applyBodyToSnapshot(builder, lastRequest);
            }
            if (shape instanceof Shape.Bytes) {
                builder.binaryResponse(lastResponse == null || lastResponse.getBody() == null
                        ? 0 : lastResponse.getBody().length);
            } else {
                builder.responseBody(lastResponseText);
            }
            return builder.build();
        }

        private String prefix() {
            return ExchangeLogging.prefix(exchangeId, logCoordinate(spec));
        }

        /** 快照的请求头：优先取实际发出的请求（含流程补的内容类型），否则取待发请求。 */
        private Map<String, List<String>> snapshotRequestHeaders() {
            if (lastRawRequest != null) {
                return lastRawRequest.getHeaders();
            }
            return lastRequest == null ? Map.of() : lastRequest.headerView();
        }

        private String snapshotUrl() {
            if (lastRequest == null) {
                return null;
            }
            return assemblyFailed ? unsignedUrl(lastRequest, spec) : fullUrl(lastRequest);
        }

        private void applyBodyToSnapshot(ExchangeSnapshot.Builder builder, MutableRequest request) {
            if (request.bodyForm() == BodyForm.TEXT) {
                builder.requestBody(request.bodyValue() == null ? null : String.valueOf(request.bodyValue()));
            } else if (request.bodyForm() == BodyForm.JSON && request.bodyValue() != null) {
                builder.requestBody(jsonOf(request.bodyValue()));
            } else if (request.bodyForm() == BodyForm.FORM) {
                builder.requestBody(ContentTypes.encodeForm(formOf(request.bodyValue())));
            }
        }

        private CallState(HttpRequestSpec spec, Shape shape, int effectiveMaxAttempts) {
            this.spec = spec;
            this.shape = shape;
            this.effectiveMaxAttempts = effectiveMaxAttempts;
        }
    }

    /** 一次完整尝试的操作，交给重试策略。 */
    /**
     * 嵌套类型 AttemptOperation。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private final class AttemptOperation implements RetryOperation<ExchangeResult<?>> {

        private final CallState state;

        private final RetrySettings settings;

        private AttemptOperation(CallState state, RetrySettings settings) {
            this.state = state;
            this.settings = settings;
        }

        @Override
        public ExchangeResult<?> attempt() {
            // 流程侧硬上限：任何策略调用尝试入口超过上限时立即抛异常，防止策略写错导致无限重试
            if (state.attempts >= hardLimit()) {
                logging.hardLimitExceeded(state.prefix(), hardLimit(), state.attempts + 1);
                Failure limitFailure = Failure.ofCustom("RETRY_LIMIT_EXCEEDED", null,
                        "尝试次数超过硬上限 " + hardLimit());
                throw ThirdPartyException.of(definition.getName(), limitFailure,
                        ErrorCode.THIRDPARTY_RETRY_LIMIT_EXCEEDED, null)
                        .withSummary(state.spec.method(), null, 0, state.attempts, 0L)
                        .withSnapshot(state.buildSnapshot());
            }
            state.attempts++;
            state.normalAttempts++;
            int attemptNumber = state.attempts;
            long attemptStart = System.currentTimeMillis();
            MutableRequest request = state.spec.toMutableRequest(definition.getBaseUrl());
            try {
                // 第 1 步：组装（每次尝试全新一份）
                state.lastRequest = request;
                // 第 2 步：鉴权注入
                applyAuth(state.spec, request, state.prefix());
                // 第 3 步：签名（接口级覆盖优先于客户端级）
                Consumer<MutableRequest> signer = state.spec.getRequestSignerOverride();
                if (signer != null) {
                    signer.accept(request);
                } else {
                    hooks.sign(request);
                }
            } catch (ThirdPartyException e) {
                state.lastDurationMillis = System.currentTimeMillis() - attemptStart;
                state.assemblyFailed = true;
                logging.assemblyFailed(state.prefix(), request.method(),
                        unsignedUrl(request, state.spec), e.getFailure().getVendorMessage());
                state.records.add(AttemptRecord.of(attemptNumber, 0, state.lastDurationMillis,
                        e.getFailure(), "组装或签名阶段失败"));
                throw e.withSnapshot(state.buildSnapshot());
            } catch (RuntimeException e) {
                state.lastDurationMillis = System.currentTimeMillis() - attemptStart;
                state.assemblyFailed = true;
                logging.assemblyFailed(state.prefix(), request.method(),
                        unsignedUrl(request, state.spec), e.getMessage());
                // 组装或签名失败是本地故障：服务器类，可降级，ERROR 日志
                Failure failure = Failure.of(FailureCategory.ASSEMBLY, null, e.getMessage());
                state.records.add(AttemptRecord.of(attemptNumber, 0, state.lastDurationMillis,
                        failure, "组装或签名阶段失败"));
                throw ThirdPartyException.of(definition.getName(), failure,
                        ErrorCode.THIRDPARTY_SIGN_FAILED, e)
                        .withSummary(request.method(), maskedUrl(unsignedUrl(request, state.spec)),
                                0, attemptNumber, state.lastDurationMillis)
                        .withSnapshot(state.buildSnapshot());
            }

            // 第 4 步：发送，流程计时
            RawRequest rawRequest = toRawRequest(request, state.spec);
            state.lastRawRequest = rawRequest;
            state.readTimeout = rawRequest.getReadTimeout();
            state.connectTimeout = rawRequest.getConnectTimeout();
            logging.requestSent(state.prefix(), rawRequest, fullUrl(request));
            RawResponse rawResponse;
            try {
                rawResponse = transport.send(rawRequest);
            } catch (TransportException e) {
                state.lastDurationMillis = System.currentTimeMillis() - attemptStart;
                state.lastResponse = null;
                state.lastResponseText = null;
                Failure failure = Failure.of(transportCategory(e), null, e.getMessage());
                state.records.add(AttemptRecord.of(attemptNumber, 0, state.lastDurationMillis,
                        failure, "传输失败"));
                ThirdPartyException exception = ThirdPartyException.of(definition.getName(), failure,
                        ErrorCode.THIRDPARTY_CALL_FAILED, e)
                        .asRetryable()
                        .withSummary(request.method(), maskedUrl(fullUrl(request)), 0, attemptNumber,
                                state.lastDurationMillis)
                        .withSnapshot(state.buildSnapshot());
                throw exception;
            }
            state.lastDurationMillis = System.currentTimeMillis() - attemptStart;
            state.lastResponse = rawResponse;
            state.lastResponseText = decodeBody(rawResponse);

            logging.attemptResponse(state.prefix(), rawRequest, rawResponse,
                    state.shape instanceof Shape.Bytes ? null : state.lastResponseText);

            // 第 5 步：判定
            RawResponseView view = new RawResponseView(request.method(),
                    request.baseUri().getPath(), rawResponse.getStatus(),
                    rawResponse.getHeaders(), state.lastResponseText);
            Failure failure = classify(view, state.spec);
            if (failure != null) {
                state.records.add(AttemptRecord.of(attemptNumber, rawResponse.getStatus(),
                        state.lastDurationMillis, failure, failure.getCategory().name()));
                // 令牌请求本身（skipAuth）不触发令牌失效与重试：令牌端点返回鉴权失效时重试没有意义
                boolean retryable = !state.spec.isSkipAuth() && isRetryable(failure);
                ThirdPartyException exception = ThirdPartyException.of(definition.getName(), failure,
                        failure.getCategory() == FailureCategory.UNPARSEABLE
                                ? ErrorCode.THIRDPARTY_RESPONSE_UNPARSEABLE
                                : ErrorCode.THIRDPARTY_CALL_FAILED, null)
                        .withSummary(request.method(), maskedUrl(fullUrl(request)), rawResponse.getStatus(),
                                attemptNumber, state.lastDurationMillis)
                        .withSnapshot(state.buildSnapshot());
                if (retryable) {
                    exception.asRetryable();
                }
                throw exception;
            }

            // 第 6 步：解码
            Object data;
            try {
                data = decode(view, state.shape, rawResponse.getBody(),
                        state.spec.getResponseDecoderOverride());
            } catch (RuntimeException e) {
                Failure unparseable = Failure.of(FailureCategory.UNPARSEABLE, null, e.getMessage());
                state.records.add(AttemptRecord.of(attemptNumber, rawResponse.getStatus(),
                        state.lastDurationMillis, unparseable, "响应无法解析"));
                throw ThirdPartyException.of(definition.getName(), unparseable,
                        ErrorCode.THIRDPARTY_RESPONSE_UNPARSEABLE, e)
                        .withSummary(request.method(), maskedUrl(fullUrl(request)), rawResponse.getStatus(),
                                attemptNumber, state.lastDurationMillis)
                        .withSnapshot(state.buildSnapshot());
            }

            state.records.add(AttemptRecord.of(attemptNumber, rawResponse.getStatus(),
                    state.lastDurationMillis, null, null));

            // 第 7 步：产出（摘要由最终出口统一输出）
            return ExchangeResult.of(data, state.buildSnapshot());
        }

        @Override
        public RetryDecision decide(Throwable failure, int attemptNumber) {
            return RetryDecisions.decide(failure, state.normalAttempts, state.authRetries, settings);
        }

        @Override
        public void beforeRetry(Throwable failure, int attemptNumber) {
            RetryDecision decision = RetryDecisions.decide(failure, attemptNumber, state.authRetries, settings);
            logging.retry(state.prefix(), attemptNumber,
                    failure instanceof ThirdPartyException exception
                            ? exception.getFailure().getCategory() : null,
                    decision.isEvictToken(), String.valueOf(decision.getSuggestedBackoff()));
            if (decision.isEvictToken()) {
                state.authRetries++;
                // 令牌失效失败只消耗令牌失效预算，不消耗普通预算
                state.normalAttempts--;
                hooks.evictToken();
            }
        }

        @Override
        public RetrySettings settings() {
            return settings;
        }

        @Override
        public int hardLimit() {
            return settings.getMaxAttempts() + settings.getMaxAuthRetries() + 1;
        }
    }

    private void applyAuth(HttpRequestSpec spec, MutableRequest request, String prefix) {
        if (spec.isSkipAuth() || !hooks.hasTokenSupplier()) {
            return;
        }
        String token;
        try {
            token = hooks.token();
        } catch (RuntimeException e) {
            logging.tokenFailed(prefix, request.method(), fullUrl(request), e.getMessage());
            Failure failure = Failure.of(FailureCategory.AUTH, null, "令牌获取失败: " + e.getMessage());
            throw ThirdPartyException.of(definition.getName(), failure,
                    ErrorCode.THIRDPARTY_TOKEN_FAILED, e)
                    .withSummary(request.method(), fullUrl(request), 0, 0, 0L);
        }
        hooks.applyAuth(request, token);
    }

    private RawRequest toRawRequest(MutableRequest request, HttpRequestSpec spec) {
        Duration readTimeout = spec.getReadTimeoutOverride() == null
                ? definition.getReadTimeout() : spec.getReadTimeoutOverride();
        Map<String, List<String>> headers = new java.util.LinkedHashMap<>();
        request.headers().forEach((name, values) -> headers.put(name, new ArrayList<>(values)));
        // 内容类型：显式指定 > 客户端覆盖（仅 JSON）> 形态默认值
        String contentType = ContentTypes.forBody(request, definition.getJsonContentType());
        if (contentType != null && !containsHeader(headers, "Content-Type")) {
            headers.put("Content-Type", List.of(contentType));
        }
        return RawRequest.builder()
                .method(request.method())
                .uri(URI.create(fullUrl(request)))
                .headers(headers)
                .body(bodyBytes(request))
                .readTimeout(readTimeout)
                .connectTimeout(definition.getConnectTimeout())
                .followRedirects(true)
                .build();
    }

    private static boolean containsHeader(Map<String, List<String>> headers, String name) {
        return headers.keySet().stream().anyMatch(key -> key != null && key.equalsIgnoreCase(name));
    }

    private byte[] bodyBytes(MutableRequest request) {
        return switch (request.bodyForm()) {
            case NONE -> null;
            case TEXT -> request.bodyValue() == null
                    ? null : String.valueOf(request.bodyValue()).getBytes(StandardCharsets.UTF_8);
            case JSON -> request.bodyValue() == null
                    ? null : jsonOf(request.bodyValue()).getBytes(StandardCharsets.UTF_8);
            case FORM -> ContentTypes.encodeForm(formOf(request.bodyValue())).getBytes(StandardCharsets.UTF_8);
        };
    }

    private String jsonOf(Object value) {
        return requireCodec().toJson(value);
    }

    /**
     * 取该第三方生效的 JSON 编解码。核心模块不内置编解码实现：未配置时明确报错，
     * 默认实现由 Spring 装配模块提供（委托 commons-spring 的 JsonCodec）。
     *
     * @return 编解码实现
     */
    /**
     * 取该客户端生效的 JSON 编解码；未配置时返回 null（解包函数可自行处理）。
     *
     * @return 编解码实现或 null
     */
    private ThirdPartyJsonCodec resolveCodec() {
        return definition.getJsonCodec();
    }

    private ThirdPartyJsonCodec requireCodec() {
        ThirdPartyJsonCodec codec = definition.getJsonCodec();
        if (codec == null) {
            throw new IllegalStateException("客户端 " + definition.getName()
                    + " 未配置 JSON 编解码：JSON 形态的请求体与类型化返回需要编解码实现。"
                    + "请引入 thirdparty-spring 使用默认实现，或在 definition 上设置 jsonCodec(...)");
        }
        return codec;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> formOf(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    /**
     * 组装或签名阶段失败时用的地址：按请求描述的原始参数拼接，不含签名函数写入的参数。
     *
     * @param request 待发请求
     * @return 地址
     */
    private String unsignedUrl(MutableRequest request, HttpRequestSpec spec) {
        String base = request.baseUri().toString();
        Map<String, Object> params = spec.queryParams();
        if (params.isEmpty()) {
            return base;
        }
        StringBuilder builder = new StringBuilder(base);
        builder.append(base.contains("?") ? '&' : '?');
        boolean first = true;
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            if (!first) {
                builder.append('&');
            }
            first = false;
            builder.append(encode(entry.getKey())).append('=').append(encode(String.valueOf(entry.getValue())));
        }
        return builder.toString();
    }

    private String fullUrl(MutableRequest request) {
        String base = request.baseUri().toString();
        Map<String, Object> params = request.queryParams();
        if (params.isEmpty()) {
            return base;
        }
        StringBuilder builder = new StringBuilder(base);
        builder.append(base.contains("?") ? '&' : '?');
        boolean first = true;
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            if (!first) {
                builder.append('&');
            }
            first = false;
            builder.append(encode(entry.getKey())).append('=').append(encode(String.valueOf(entry.getValue())));
        }
        return builder.toString();
    }

    private static String encode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String decodeBody(RawResponse response) {
        if (response.isBodyOmitted() || response.getBody() == null) {
            return null;
        }
        return ExchangeSnapshot.decode(response.getBody(), response.firstHeader("Content-Type"));
    }

    private Failure classify(RawResponseView view, HttpRequestSpec spec) {
        // 分类函数：接口级覆盖优先于客户端级；返回空时交回默认判定
        Function<RawResponseView, Failure> classifier = spec.getErrorClassifierOverride();
        Failure custom = classifier != null ? classifier.apply(view) : hooks.classify(view);
        if (custom != null) {
            return custom;
        }
        // 成功判定：接口级覆盖优先于客户端级
        Predicate<RawResponseView> successWhen = spec.getSuccessWhenOverride();
        boolean hasExplicitSuccess = successWhen != null || hooks.hasSuccessWhen();
        boolean success = successWhen != null ? successWhen.test(view) : hooks.isSuccess(view);
        // 非 2xx 默认判失败；只有「显式配置了成功判定且返回 true」才豁免
        // （OAuth 用 4xx 表达业务错误；未配置成功判定时非 2xx 一律失败）
        if (!view.isSuccessfulStatus() && !(hasExplicitSuccess && success)) {
            return Failure.of(FailureCategory.HTTP_STATUS, String.valueOf(view.status()), null);
        }
        if (!success) {
            // 第三方原始码与消息按常见字段名依次取，取到第一个非空值
            JsonNode json = view.json();
            String code = firstNonBlank(json,
                    "code", "status", "errcode", "errCode", "retCode", "resultCode", "errorCode", "error");
            String message = firstNonBlank(json,
                    "msg", "message", "errmsg", "errMsg", "retMsg", "error_description");
            return Failure.of(FailureCategory.BUSINESS, code, message);
        }
        return null;
    }

    /** 按字段名依次取值，取第一个非空值；都不存在时返回 null。 */
    private static String firstNonBlank(JsonNode json, String... fieldNames) {
        for (String fieldName : fieldNames) {
            String value = json.path(fieldName).asText();
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private boolean isRetryable(Failure failure) {
        RetrySettings settings = definition.getRetrySettings();
        if (failure.getCategory() == FailureCategory.AUTH) {
            return true;
        }
        return settings.getRetryOn().contains(failure.getCategory());
    }

    private Object decode(RawResponseView view, Shape shape, byte[] rawBodyBytes,
                          ClientHooks.ResponseDecoder currentDecoder) {
        // 解包函数对全部形态生效：文本、二进制、无返回体都不跳过；接口级覆盖优先
        ClientHooks.ResponseDecoder decoder = currentDecoder != null
                ? currentDecoder : hooks.hasResponseDecoder() ? hooks::decode : null;
        if (decoder != null) {
            Object decoded = decoder.decode(view, shape, resolveCodec());
            if (decoded != null) {
                return decoded;
            }
        }
        if (shape instanceof Shape.None) {
            return null;
        }
        if (shape instanceof Shape.Text) {
            return view.body();
        }
        if (shape instanceof Shape.Bytes) {
            return rawBodyBytes;
        }
        String json = view.body();
        if (json == null) {
            return null;
        }
        // String 目标直接返回原始文本，不走 JSON 反序列化（Jackson 无法把对象反序列化成 String）
        if (String.class.equals(shape.rawType())) {
            return json;
        }
        // 响应体不是 JSON 时归类为响应无法解析：编解码实现可能对非 JSON 文本宽容，
        // 流程用核心模块的只读 JSON 树先行判定，不依赖编解码抛异常。
        // String 目标不判定：文本形态本来就允许非 JSON。
        if (!String.class.equals(shape.rawType()) && view.json().isMissing()) {
            throw new IllegalStateException("响应体不是 JSON");
        }
        ThirdPartyJsonCodec codec = requireCodec();
        if (shape instanceof Shape.Typed typed) {
            return codec.fromJson(json, typed.rawType());
        }
        Shape.Generic generic = (Shape.Generic) shape;
        return codec.fromJson(json, generic.type());
    }

    private String logCoordinate(HttpRequestSpec spec) {
        String override = spec.getLogCoordinateOverride();
        if (override != null) {
            return override;
        }
        return definition.getLogCoordinate() == null ? definition.getName() : definition.getLogCoordinate();
    }

    private static FailureCategory transportCategory(TransportException e) {
        return switch (e.getFailure()) {
            case TIMEOUT -> FailureCategory.TIMEOUT;
            case CONNECT -> FailureCategory.TRANSPORT;
            case OTHER -> FailureCategory.TRANSPORT;
        };
    }

}
