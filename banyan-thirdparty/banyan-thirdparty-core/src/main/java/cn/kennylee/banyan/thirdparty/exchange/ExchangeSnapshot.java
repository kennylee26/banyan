package cn.kennylee.banyan.thirdparty.exchange;

import cn.kennylee.banyan.commons.log.LoggingOptions;
import cn.kennylee.banyan.commons.util.CollUtils;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 一次调用的交换快照：原始请求与响应、耗时、尝试记录。
 *
 * <p>成功结果与失败异常共用同一份快照。请求与响应内容为<b>最后一次尝试</b>的内容；
 * 每次尝试的摘要记录全部保留。</p>
 *
 * <p>同时保存两组请求头与响应头：原始值（{@code raw*} 字段）与按日志选项脱敏后的副本。
 * 原始头只通过本对象取得，<b>不要写进日志、APM 属性或错误页</b>。</p>
 *
 * <p>本类不实现序列化，文本输出只含摘要，不含请求头、响应头、请求体与响应体。
 * 报文受 {@link #DEFAULT_BODY_LIMIT} 上限约束，超出部分截断并标记。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ExchangeSnapshot {

    /** 快照报文默认上限：64 KiB。 */
    public static final int DEFAULT_BODY_LIMIT = 64 * 1024;

    /** 敏感值占位符。 */
    private static final String MASKED = "***";

    /** 调用标识。 */
    private final String exchangeId;

    /** 客户端名称。 */
    private final String clientName;

    /** 日志坐标。 */
    private final String logCoordinate;

    /** 请求方法。 */
    private final String method;

    /** 完整请求地址（含查询串）。 */
    private final String url;

    /** 原始请求头。 */
    private final Map<String, List<String>> rawRequestHeaders;

    /** 脱敏后的请求头。 */
    private final Map<String, List<String>> requestHeaders;

    /** 请求体。 */
    private final String requestBody;

    /** 请求体是否被截断。 */
    private final boolean requestBodyTruncated;

    /** 响应状态码；无响应时为 0。 */
    private final int status;

    /** 原始响应头。 */
    private final Map<String, List<String>> rawResponseHeaders;

    /** 脱敏后的响应头。 */
    private final Map<String, List<String>> responseHeaders;

    /** 响应体；二进制响应时为 null。 */
    private final String responseBody;

    /** 响应体是否被截断。 */
    private final boolean responseBodyTruncated;

    /** 二进制响应的字节数；非二进制响应时为 -1。 */
    private final int responseBodyBytes;

    /** 最后一次尝试的耗时（毫秒）。 */
    private final long durationMillis;

    /** 含全部尝试的总耗时（毫秒）。 */
    private final long totalDurationMillis;

    /** 实际尝试次数（含令牌失效重试）。 */
    private final int attempts;

    /** 本次生效的普通重试上限。 */
    private final int maxAttempts;

    /** 实际发生的令牌失效重试次数。 */
    private final int authRetries;

    /** 本次生效的读取超时；未设置时为 null。 */
    private final Duration readTimeout;

    /** 本次生效的连接超时；未设置时为 null。 */
    private final Duration connectTimeout;

    /** 是否走了降级。 */
    private final boolean degraded;

    /** 每次尝试的摘要记录。 */
    private final List<AttemptRecord> attemptRecords;

    private ExchangeSnapshot(Builder builder) {
        this.exchangeId = builder.exchangeId;
        this.clientName = builder.clientName;
        this.logCoordinate = builder.logCoordinate;
        this.method = builder.method;
        this.url = builder.url;
        this.rawRequestHeaders = freeze(builder.rawRequestHeaders);
        this.requestHeaders = builder.requestHeaders != null
                ? freeze(builder.requestHeaders)
                : sanitize(rawRequestHeaders, builder.sanitizingOptions);
        this.requestBody = truncate(builder.requestBody, builder.bodyLimit);
        this.requestBodyTruncated = isTruncated(builder.requestBody, builder.bodyLimit);
        this.status = builder.status;
        this.rawResponseHeaders = freeze(builder.rawResponseHeaders);
        this.responseHeaders = builder.responseHeaders != null
                ? freeze(builder.responseHeaders)
                : sanitize(rawResponseHeaders, builder.sanitizingOptions);
        this.responseBody = truncate(builder.responseBody, builder.bodyLimit);
        this.responseBodyTruncated = isTruncated(builder.responseBody, builder.bodyLimit);
        this.responseBodyBytes = builder.responseBodyBytes;
        this.durationMillis = builder.durationMillis;
        this.totalDurationMillis = builder.totalDurationMillis;
        this.attempts = builder.attempts;
        this.maxAttempts = builder.maxAttempts;
        this.authRetries = builder.authRetries;
        this.readTimeout = builder.readTimeout;
        this.connectTimeout = builder.connectTimeout;
        this.degraded = builder.degraded;
        this.attemptRecords = Collections.unmodifiableList(new ArrayList<>(builder.attemptRecords));
    }

    /**
     * 创建构建器。
     *
     * @return 构建器
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 按响应头声明的字符集把响应体字节解码为文本；未声明时按 UTF-8。
     *
     * @param bytes       响应体字节
     * @param contentType 响应头的内容类型，可为 null
     * @return 解码后的文本
     */
    public static String decode(byte[] bytes, String contentType) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        return new String(bytes, charsetOf(contentType));
    }

    /**
     * 从内容类型中取出字符集；未声明或无法识别时返回 UTF-8。
     *
     * @param contentType 内容类型，可为 null
     * @return 字符集
     */
    public static Charset charsetOf(String contentType) {
        if (contentType == null) {
            return StandardCharsets.UTF_8;
        }
        for (String part : contentType.split(";")) {
            String trimmed = part.trim();
            if (trimmed.regionMatches(true, 0, "charset=", 0, "charset=".length())) {
                String name = trimmed.substring("charset=".length()).trim();
                try {
                    return Charset.forName(name);
                } catch (RuntimeException e) {
                    return StandardCharsets.UTF_8;
                }
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static String truncate(String body, int limit) {
        if (body == null || body.length() <= limit) {
            return body;
        }
        return body.substring(0, limit);
    }

    private static boolean isTruncated(String body, int limit) {
        return body != null && body.length() > limit;
    }

    /**
     * 获取调用标识。
     *
     * @return 调用标识
     */
    public String getExchangeId() {
        return exchangeId;
    }

    /**
     * 获取客户端名称。
     *
     * @return 客户端名称
     */
    public String getClientName() {
        return clientName;
    }

    /**
     * 获取日志坐标。
     *
     * @return 日志坐标
     */
    public String getLogCoordinate() {
        return logCoordinate;
    }

    /**
     * 获取请求方法。
     *
     * @return 请求方法
     */
    public String getMethod() {
        return method;
    }

    /**
     * 获取完整请求地址（含查询串）。
     *
     * @return 请求地址
     */
    public String getUrl() {
        return url;
    }

    /**
     * 获取原始请求头。返回的映射与其中的列表均不可修改。
     *
     * @return 原始请求头
     */
    public Map<String, List<String>> getRawRequestHeaders() {
        return rawRequestHeaders;
    }

    /**
     * 获取脱敏后的请求头。返回的映射与其中的列表均不可修改。
     *
     * @return 脱敏后的请求头
     */
    public Map<String, List<String>> getRequestHeaders() {
        return requestHeaders;
    }

    /**
     * 获取请求体。
     *
     * @return 请求体；无请求体时为 null
     */
    public String getRequestBody() {
        return requestBody;
    }

    /**
     * 请求体是否被截断。
     *
     * @return true 表示请求体超过上限被截断
     */
    public boolean isRequestBodyTruncated() {
        return requestBodyTruncated;
    }

    /**
     * 获取响应状态码。
     *
     * @return 响应状态码；无响应时为 0
     */
    public int getStatus() {
        return status;
    }

    /**
     * 获取原始响应头。返回的映射与其中的列表均不可修改。
     *
     * @return 原始响应头
     */
    public Map<String, List<String>> getRawResponseHeaders() {
        return rawResponseHeaders;
    }

    /**
     * 获取脱敏后的响应头。返回的映射与其中的列表均不可修改。
     *
     * @return 脱敏后的响应头
     */
    public Map<String, List<String>> getResponseHeaders() {
        return responseHeaders;
    }

    /**
     * 获取响应体。
     *
     * @return 响应体；无响应或二进制响应时为 null
     */
    public String getResponseBody() {
        return responseBody;
    }

    /**
     * 响应体是否被截断。
     *
     * @return true 表示响应体超过上限被截断
     */
    public boolean isResponseBodyTruncated() {
        return responseBodyTruncated;
    }

    /**
     * 获取二进制响应的字节数。
     *
     * @return 字节数；非二进制响应时为 -1
     */
    public int getResponseBodyBytes() {
        return responseBodyBytes;
    }

    /**
     * 获取最后一次尝试的耗时。
     *
     * @return 耗时（毫秒）
     */
    public long getDurationMillis() {
        return durationMillis;
    }

    /**
     * 获取含全部尝试的总耗时。
     *
     * @return 总耗时（毫秒）
     */
    public long getTotalDurationMillis() {
        return totalDurationMillis;
    }

    /**
     * 获取实际尝试次数。
     *
     * @return 尝试次数（含令牌失效重试）
     */
    public int getAttempts() {
        return attempts;
    }

    /**
     * 获取本次生效的普通重试上限。
     *
     * @return 普通重试上限
     */
    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * 获取实际发生的令牌失效重试次数。
     *
     * @return 令牌失效重试次数
     */
    public int getAuthRetries() {
        return authRetries;
    }

    /**
     * 获取本次生效的读取超时。
     *
     * @return 读取超时；未设置时为 null
     */
    public Duration getReadTimeout() {
        return readTimeout;
    }

    /**
     * 获取本次生效的连接超时。
     *
     * @return 连接超时；未设置时为 null
     */
    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    /**
     * 是否走了降级。
     *
     * @return true 表示结果来自降级
     */
    public boolean isDegraded() {
        return degraded;
    }

    /**
     * 获取每次尝试的摘要记录。返回的列表不可修改。
     *
     * @return 尝试记录
     */
    public List<AttemptRecord> getAttemptRecords() {
        return attemptRecords;
    }

    @Override
    public String toString() {
        return "ExchangeSnapshot{client=" + clientName + ", method=" + method + ", url=" + url
                + ", status=" + status + ", durationMs=" + durationMillis
                + ", totalDurationMs=" + totalDurationMillis + ", attempts=" + attempts
                + ", maxAttempts=" + maxAttempts + ", authRetries=" + authRetries
                + ", readTimeout=" + readTimeout + ", connectTimeout=" + connectTimeout
                + ", degraded=" + degraded + '}';
    }

    private static Map<String, List<String>> freeze(Map<String, List<String>> headers) {
        Map<String, List<String>> frozen = new LinkedHashMap<>();
        headers.forEach((name, values) -> {
            if (name != null) {
                frozen.put(name, Collections.unmodifiableList(new ArrayList<>(values)));
            }
        });
        return Collections.unmodifiableMap(frozen);
    }

    private static Map<String, List<String>> sanitize(Map<String, List<String>> raw, LoggingOptions options) {
        if (options == null) {
            return freeze(raw);
        }
        Set<String> ignored = CollUtils.lowerSet(options.getIgnoredHeaders());
        Set<String> masked = CollUtils.lowerSet(options.getMaskedHeaders());
        Map<String, List<String>> result = new LinkedHashMap<>();
        raw.forEach((name, values) -> {
            if (name == null) {
                return;
            }
            if (ignored.contains(name.toLowerCase(Locale.ROOT))) {
                return;
            }
            boolean mask = options.isMaskSensitive() && masked.contains(name.toLowerCase(Locale.ROOT));
            List<String> output = new ArrayList<>(values.size());
            for (int i = 0; i < values.size(); i++) {
                output.add(mask ? MASKED : values.get(i));
            }
            result.put(name, output);
        });
        return freeze(result);
    }

    /**
     * 交换快照构建器。
     * @author kennylee
     * @since 0.1.0
     */
    public static final class Builder {

        private String exchangeId;
        private String clientName;
        private String logCoordinate;
        private String method;
        private String url;
        private Map<String, List<String>> rawRequestHeaders = Map.of();
        private Map<String, List<String>> requestHeaders;
        private Map<String, List<String>> rawResponseHeaders = Map.of();
        private Map<String, List<String>> responseHeaders;
        private LoggingOptions sanitizingOptions;
        private String requestBody;
        private String responseBody;
        private int responseBodyBytes = -1;
        private int status;
        private long durationMillis;
        private long totalDurationMillis;
        private int attempts;
        private int maxAttempts;
        private int authRetries;
        private Duration readTimeout;
        private Duration connectTimeout;
        private boolean degraded;
        private List<AttemptRecord> attemptRecords = List.of();
        private int bodyLimit = DEFAULT_BODY_LIMIT;

        /**
         * 设置调用标识。
         *
         * @param exchangeId 调用标识
         * @return 本构建器
         */
        public Builder exchangeId(String exchangeId) {
            this.exchangeId = exchangeId;
            return this;
        }

        /**
         * 设置客户端名称。
         *
         * @param clientName 客户端名称
         * @return 本构建器
         */
        public Builder clientName(String clientName) {
            this.clientName = clientName;
            return this;
        }

        /**
         * 设置日志坐标。
         *
         * @param logCoordinate 日志坐标
         * @return 本构建器
         */
        public Builder logCoordinate(String logCoordinate) {
            this.logCoordinate = logCoordinate;
            return this;
        }

        /**
         * 设置请求方法。
         *
         * @param method 请求方法
         * @return 本构建器
         */
        public Builder method(String method) {
            this.method = method;
            return this;
        }

        /**
         * 设置完整请求地址。
         *
         * @param url 请求地址
         * @return 本构建器
         */
        public Builder url(String url) {
            this.url = url;
            return this;
        }

        /**
         * 设置原始请求头。
         *
         * @param headers 原始请求头
         * @return 本构建器
         */
        public Builder rawRequestHeaders(Map<String, List<String>> headers) {
            this.rawRequestHeaders = headers == null ? Map.of() : headers;
            return this;
        }

        /**
         * 直接指定脱敏后的请求头，不再按选项计算。
         *
         * @param headers 脱敏后的请求头
         * @return 本构建器
         */
        public Builder requestHeaders(Map<String, List<String>> headers) {
            this.requestHeaders = headers;
            return this;
        }

        /**
         * 设置原始响应头。
         *
         * @param headers 原始响应头
         * @return 本构建器
         */
        public Builder rawResponseHeaders(Map<String, List<String>> headers) {
            this.rawResponseHeaders = headers == null ? Map.of() : headers;
            return this;
        }

        /**
         * 直接指定脱敏后的响应头，不再按选项计算。
         *
         * @param headers 脱敏后的响应头
         * @return 本构建器
         */
        public Builder responseHeaders(Map<String, List<String>> headers) {
            this.responseHeaders = headers;
            return this;
        }

        /**
         * 按日志选项由原始头计算脱敏副本。
         *
         * @param options 日志选项；为 null 时副本等于原始头
         * @return 本构建器
         */
        public Builder sanitizeHeaders(LoggingOptions options) {
            this.sanitizingOptions = options;
            return this;
        }

        /**
         * 设置请求体，按上限截断。
         *
         * @param body 请求体
         * @return 本构建器
         */
        public Builder requestBody(String body) {
            this.requestBody = body;
            return this;
        }

        /**
         * 设置响应体，按上限截断。
         *
         * @param body 响应体
         * @return 本构建器
         */
        public Builder responseBody(String body) {
            this.responseBody = body;
            return this;
        }

        /**
         * 标记为二进制响应，只记字节数、不保存内容。
         *
         * @param byteCount 响应体字节数
         * @return 本构建器
         */
        public Builder binaryResponse(int byteCount) {
            this.responseBody = null;
            this.responseBodyBytes = byteCount;
            return this;
        }

        /**
         * 设置快照报文上限。
         *
         * @param bodyLimit 上限（字符数）
         * @return 本构建器
         */
        public Builder bodyLimit(int bodyLimit) {
            this.bodyLimit = Math.max(0, bodyLimit);
            return this;
        }

        /**
         * 设置响应状态码。
         *
         * @param status 响应状态码；无响应时为 0
         * @return 本构建器
         */
        public Builder status(int status) {
            this.status = status;
            return this;
        }

        /**
         * 设置最后一次尝试的耗时。
         *
         * @param durationMillis 耗时（毫秒）
         * @return 本构建器
         */
        public Builder durationMillis(long durationMillis) {
            this.durationMillis = durationMillis;
            return this;
        }

        /**
         * 设置含全部尝试的总耗时。
         *
         * @param totalDurationMillis 总耗时（毫秒）
         * @return 本构建器
         */
        public Builder totalDurationMillis(long totalDurationMillis) {
            this.totalDurationMillis = totalDurationMillis;
            return this;
        }

        /**
         * 设置实际尝试次数。
         *
         * @param attempts 尝试次数
         * @return 本构建器
         */
        public Builder attempts(int attempts) {
            this.attempts = attempts;
            return this;
        }

        /**
         * 设置本次生效的普通重试上限。
         *
         * @param maxAttempts 普通重试上限
         * @return 本构建器
         */
        public Builder maxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
            return this;
        }

        /**
         * 设置实际发生的令牌失效重试次数。
         *
         * @param authRetries 令牌失效重试次数
         * @return 本构建器
         */
        public Builder authRetries(int authRetries) {
            this.authRetries = authRetries;
            return this;
        }

        /**
         * 设置本次生效的读取超时。
         *
         * @param readTimeout 读取超时；可为 null
         * @return 本构建器
         */
        public Builder readTimeout(Duration readTimeout) {
            this.readTimeout = readTimeout;
            return this;
        }

        /**
         * 设置本次生效的连接超时。
         *
         * @param connectTimeout 连接超时；可为 null
         * @return 本构建器
         */
        public Builder connectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
            return this;
        }

        /**
         * 设置是否走了降级。
         *
         * @param degraded true 表示结果来自降级
         * @return 本构建器
         */
        public Builder degraded(boolean degraded) {
            this.degraded = degraded;
            return this;
        }

        /**
         * 设置每次尝试的摘要记录。
         *
         * @param attemptRecords 尝试记录
         * @return 本构建器
         */
        public Builder attemptRecords(List<AttemptRecord> attemptRecords) {
            this.attemptRecords = attemptRecords == null ? List.of() : attemptRecords;
            return this;
        }

        /**
         * 构建快照。
         *
         * @return 交换快照
         */
        public ExchangeSnapshot build() {
            return new ExchangeSnapshot(this);
        }


    }
}
