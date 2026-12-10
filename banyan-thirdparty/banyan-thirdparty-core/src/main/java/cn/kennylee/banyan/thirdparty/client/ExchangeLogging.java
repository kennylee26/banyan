package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.commons.log.LogSanitizer;
import cn.kennylee.banyan.commons.log.LoggingOptions;
import cn.kennylee.banyan.commons.util.Strings;
import cn.kennylee.banyan.thirdparty.exchange.AttemptRecord;
import cn.kennylee.banyan.thirdparty.exchange.ContentTypes;
import cn.kennylee.banyan.thirdparty.exchange.ExchangeSnapshot;
import cn.kennylee.banyan.thirdparty.exchange.MutableRequest;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogOptions;
import cn.kennylee.banyan.thirdparty.log.ExchangeLogger;
import cn.kennylee.banyan.thirdparty.log.ExchangeMasking;
import cn.kennylee.banyan.thirdparty.log.Slf4jExchangeLogger;
import cn.kennylee.banyan.thirdparty.transport.RawRequest;
import cn.kennylee.banyan.thirdparty.transport.RawResponse;
import org.slf4j.event.Level;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 交换日志的格式化与输出。
 *
 * <p>三层级别：摘要、请求头、报文。15 个情景各至少一条摘要。
 * 脱敏与截断由本类按日志选项完成，日志输出实现只按级别与类别输出。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class ExchangeLogging {

    /** 类别：摘要。 */
    private static final String SUMMARY = "摘要";

    /** 类别：请求。 */
    private static final String REQUEST = "请求";

    /** 类别：请求头。 */
    private static final String REQUEST_HEADERS = "请求头";

    /** 类别：请求体。 */
    private static final String REQUEST_BODY = "请求体";

    /** 类别：响应头。 */
    private static final String RESPONSE_HEADERS = "响应头";

    /** 类别：响应体。 */
    private static final String RESPONSE_BODY = "响应体";

    /** 类别：重试。 */
    private static final String RETRY = "重试";

    /** 类别：降级。 */
    private static final String FALLBACK = "降级";

    /** 日志选项。 */
    private final ExchangeLogOptions options;

    /** 脱敏、忽略与截断配置。 */
    private final LoggingOptions logging;

    /** 日志输出。 */
    private final ExchangeLogger logger;

    /**
     * 构造日志输出。
     *
     * @param options 日志选项
     * @param logger  日志输出；为 null 时用基于 slf4j 的默认实现
     */
    ExchangeLogging(ExchangeLogOptions options, ExchangeLogger logger) {
        this.options = options;
        this.logging = options.getLogging();
        this.logger = logger == null ? new Slf4jExchangeLogger() : logger;
    }

    /** 是否启用日志。 */
    boolean isEnabled() {
        return options.isEnabled();
    }

    /**
     * 情景 1：请求发出。
     *
     * @param prefix  前缀（调用标识与日志坐标）
     * @param request 待发请求
     * @param url     完整地址
     */
    void requestSent(String prefix, RawRequest request, String url) {
        if (!isEnabled()) {
            return;
        }
        log(options.getHeaderLevel(), REQUEST,
                prefix + " → " + request.getMethod() + " " + ExchangeMasking.url(url, options));
        logHeaders(options.getHeaderLevel(), REQUEST_HEADERS, prefix, request.getHeaders());
        logBody(options.getBodyLevel(), REQUEST_BODY, prefix,
                request.getBody() == null ? null : new String(request.getBody(),
                        java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * 每次尝试的响应：请求头与报文。
     *
     * @param prefix   前缀
     * @param request  待发请求
     * @param response 原始响应
     * @param bodyText 响应体文本
     */
    void attemptResponse(String prefix, RawRequest request, RawResponse response, String bodyText) {
        if (!isEnabled()) {
            return;
        }
        logHeaders(options.getHeaderLevel(), RESPONSE_HEADERS, prefix, response.getHeaders());
        // 二进制响应的 bodyText 传 null：只打字节数，不打内容
        logBody(options.getBodyLevel(), RESPONSE_BODY, prefix, bodyText);
    }

    /**
     * 情景 2 / 3 / 4 / 5 / 6 / 11 / 14 / 15：一次调用结束的摘要。
     *
     * @param snapshot 交换快照
     * @param failure  失败；成功时为 null
     * @param result   结果描述
     */
    void summary(ExchangeSnapshot snapshot, Failure failure, String result) {
        summary(snapshot, failure, result, null);
    }

    /**
     * 输出一次调用结束的摘要。
     *
     * @param snapshot     交换快照
     * @param failure      失败；成功时为 null
     * @param result       结果描述
     * @param forcedLevel  强制级别；为 null 时按失败类别判定
     */
    void summary(ExchangeSnapshot snapshot, Failure failure, String result, Level forcedLevel) {
        if (!isEnabled()) {
            return;
        }
        String prefix = prefix(snapshot.getExchangeId(), snapshot.getLogCoordinate());
        StringBuilder builder = new StringBuilder(prefix);
        builder.append(' ').append(snapshot.getClientName())
                .append(' ').append(snapshot.getMethod())
                .append(' ').append(ExchangeMasking.url(snapshot.getUrl(), options))
                .append(" → ").append(snapshot.getStatus())
                .append(" 耗时=").append(snapshot.getDurationMillis()).append("ms")
                .append(" 总耗时=").append(snapshot.getTotalDurationMillis()).append("ms")
                .append(" 尝试=").append(snapshot.getAttempts())
                .append("（普通上限=").append(snapshot.getMaxAttempts())
                .append("，AUTH重试=").append(snapshot.getAuthRetries()).append("）")
                .append(" 结果=").append(result);
        if (snapshot.getResponseBodyBytes() >= 0) {
            builder.append(" 字节数=").append(snapshot.getResponseBodyBytes());
        }
        if (failure != null) {
            builder.append(" 类别=").append(failure.getCategory());
            if (failure.getCategory() == FailureCategory.TIMEOUT) {
                appendTimeoutThresholds(builder, snapshot);
            }
            if (Strings.isNotBlank(failure.getVendorCode())) {
                builder.append(" 第三方码=").append(failure.getVendorCode());
            }
            if (Strings.isNotBlank(failure.getVendorMessage())) {
                builder.append(" 第三方消息=").append(failure.getVendorMessage());
            }
        }
        log(forcedLevel == null ? summaryLevelFor(failure) : forcedLevel, SUMMARY,
                builder.toString());
    }

    /**
     * 摘要级别：成功用配置的摘要级别；业务类失败 WARN；
     * 服务器类失败、传输失败、响应无法解析、组装或签名失败、令牌获取失败、
     * 降级自身失败、超过硬上限 ERROR。
     *
     * @param failure 失败；成功时为 null
     * @return 摘要级别
     */
    private Level summaryLevelFor(Failure failure) {
        if (failure == null) {
            return options.getSummaryLevel();
        }
        return switch (failure.getCategory()) {
            case BUSINESS, RATE_LIMITED, AUTH, CUSTOM -> Level.WARN;
            case TRANSPORT, TIMEOUT, HTTP_STATUS, UNPARSEABLE, ASSEMBLY -> Level.ERROR;
        };
    }

    /**
     * 情景 7：组装或签名阶段失败。
     *
     * @param prefix 前缀
     * @param method 请求方法
     * @param url    地址
     * @param reason 失败原因
     */
    void assemblyFailed(String prefix, String method, String url, String reason) {
        if (!isEnabled()) {
            return;
        }
        log(Level.ERROR, SUMMARY, prefix + " " + method + " " + ExchangeMasking.url(url, options)
                + " → 0 结果=组装或签名阶段失败 原因=" + reason);
    }

    /**
     * 情景 8：令牌获取失败。
     *
     * @param prefix 前缀
     * @param method 请求方法
     * @param url    地址
     * @param reason 失败原因
     */
    void tokenFailed(String prefix, String method, String url, String reason) {
        if (!isEnabled()) {
            return;
        }
        log(Level.ERROR, SUMMARY, prefix + " " + method + " " + ExchangeMasking.url(url, options)
                + " → 0 结果=令牌获取失败 原因=" + reason);
    }

    /**
     * 情景 9 / 10：重试。
     *
     * @param prefix       前缀
     * @param attemptNumber 第几次失败
     * @param category     失败类别
     * @param evictToken   是否失效令牌
     * @param backoff      退避时长
     */
    void retry(String prefix, int attemptNumber, FailureCategory category, boolean evictToken,
               String backoff) {
        if (!isEnabled()) {
            return;
        }
        log(Level.WARN, RETRY, prefix + " 第 " + attemptNumber + " 次失败：" + category
                + (evictToken ? "，已失效令牌" : "")
                + "，退避 " + backoff);
    }

    /**
     * 情景 12：降级生效。
     *
     * @param prefix   前缀
     * @param category 失败类别
     * @param reason   原因
     */
    void fallbackApplied(String prefix, FailureCategory category, String reason) {
        if (!isEnabled()) {
            return;
        }
        log(Level.WARN, FALLBACK, prefix + " 已降级：类别=" + category + " 原因=" + reason);
    }

    /**
     * 情景 13：降级自身失败。
     *
     * @param prefix 前缀
     * @param reason 原因
     */
    void fallbackFailed(String prefix, String reason) {
        if (!isEnabled()) {
            return;
        }
        log(Level.ERROR, FALLBACK, prefix + " 降级自身失败：" + reason);
    }

    /**
     * 情景 15：尝试次数超过硬上限。
     *
     * @param prefix    前缀
     * @param hardLimit 硬上限
     * @param attempts  实际次数
     */
    void hardLimitExceeded(String prefix, int hardLimit, int attempts) {
        if (!isEnabled()) {
            return;
        }
        log(Level.ERROR, SUMMARY, prefix + " 尝试次数超过硬上限：上限=" + hardLimit
                + " 实际=" + attempts);
    }

    /** 构造前缀：调用标识与日志坐标。 */
    static String prefix(String exchangeId, String logCoordinate) {
        return "exchangeId=" + exchangeId + " 坐标=" + logCoordinate;
    }

    private void log(Level level, String category, String message) {
        logger.log(level, category, message);
    }

    private void logHeaders(Level level, String category, String prefix,
                            Map<String, List<String>> headers) {
        Map<String, String> single = new LinkedHashMap<>();
        headers.forEach((name, values) -> {
            if (name != null) {
                single.put(name, values.isEmpty() ? "" : String.join(",", values));
            }
        });
        log(level, category, prefix + " " + LogSanitizer.headers(single, logging));
    }

    private void logBody(Level level, String category, String prefix, String body) {
        // 先按字段名脱敏，再按上限截断
        String masked = ExchangeMasking.body(body, options);
        log(level, category, prefix + " " + LogSanitizer.body(masked, logging));
    }

    /** 追加本次生效的超时阈值：读取超时与连接超时。 */
    private static void appendTimeoutThresholds(StringBuilder builder, ExchangeSnapshot snapshot) {
        Duration readTimeout = snapshot.getReadTimeout();
        Duration connectTimeout = snapshot.getConnectTimeout();
        if (readTimeout == null && connectTimeout == null) {
            return;
        }
        builder.append(" 超时阈值=");
        if (readTimeout != null) {
            builder.append("读取").append(readTimeout.toMillis()).append("ms");
        }
        if (connectTimeout != null) {
            if (readTimeout != null) {
                builder.append('/');
            }
            builder.append("连接").append(connectTimeout.toMillis()).append("ms");
        }
    }

    /** 结果描述：按失败类别给出。 */
    static String resultOf(Failure failure) {
        if (failure == null) {
            return "成功";
        }
        return switch (failure.getCategory()) {
            case BUSINESS, RATE_LIMITED, AUTH, CUSTOM -> "业务异常";
            case TRANSPORT -> "传输失败";
            case TIMEOUT -> "本地客户端超时";
            case HTTP_STATUS -> "服务器异常";
            case UNPARSEABLE -> "响应无法解析";
            case ASSEMBLY -> "组装或签名失败";
        };
    }

    /** 硬上限的失败描述。 */
    static String hardLimitResult() {
        return "尝试次数超过硬上限";
    }

    /** 降级结果描述。 */
    static String degradedResult() {
        return "降级";
    }

    /** 尝试记录的可读描述。 */
    static String describe(AttemptRecord record) {
        return "第 " + record.getAttemptNumber() + " 次：状态码=" + record.getStatus()
                + " 耗时=" + record.getDurationMillis() + "ms"
                + (record.getCategory() == null ? " 成功" : " 类别=" + record.getCategory());
    }

    /** 异常的可读原因。 */
    static String reasonOf(Throwable throwable) {
        return throwable == null ? null : throwable.getMessage();
    }

    /** 异常链中的原始异常。 */
    static Throwable causeOf(ThirdPartyException exception) {
        return exception.getCause();
    }

    /** 供流程复用的请求体文本。 */
    static String bodyText(MutableRequest request) {
        return switch (request.bodyForm()) {
            case NONE -> null;
            case TEXT -> request.bodyValue() == null ? null : String.valueOf(request.bodyValue());
            case FORM -> ContentTypes.encodeForm(formOf(request.bodyValue()));
            case JSON -> null;
        };
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> formOf(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }
}
