package cn.kennylee.banyan.thirdparty.exchange;

import cn.kennylee.banyan.thirdparty.client.ClientHooks;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.fallback.Fallback;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 业务侧对一次请求的描述：发什么，不含任何第三方细节。
 *
 * <p>不可变：每个设置方法返回新实例，原实例不变，因此同一实例可安全地用于多次调用。
 * 每次尝试由调用流程从本描述重新生成一份全新的待发请求，上一次尝试对请求的改动不残留。</p>
 *
 * <p>基础地址、密钥、令牌、签名由客户端定义补齐，业务代码不感知。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class HttpRequestSpec {

    /** 请求方法。 */
    private final String method;

    /** 路径或绝对地址。 */
    private final String path;

    /** 查询参数，保留插入顺序，值为未编码的原始值；不可修改。 */
    private final Map<String, Object> params;

    /** 多值请求头，键的大小写按首次设置保留；映射与其中的列表均不可修改。 */
    private final Map<String, List<String>> headers;

    /** 请求体形态。 */
    private final BodyForm bodyForm;

    /** 请求体内容：JSON 形态为对象，文本形态为字符串，表单形态为不可修改的键值对。 */
    private final Object bodyValue;

    /** 显式指定的内容类型；为 null 时由请求体形态决定默认值。 */
    private final String contentType;

    /** 是否跳过鉴权。 */
    private final boolean skipAuth;

    /** 单次覆盖的读取超时；为 null 表示不覆盖。 */
    private final Duration readTimeoutOverride;

    /** 单次覆盖的重试次数；为 null 表示不覆盖。 */
    private final Integer maxAttemptsOverride;

    /** 单次覆盖的日志坐标；为 null 表示不覆盖。 */
    private final String logCoordinateOverride;

    /** 接口级降级策略；为 null 表示未配置。 */
    private final Fallback fallbackOverride;

    /** 是否显式禁用降级。 */
    private final boolean fallbackDisabled;

    /** 单次覆盖的成功判定；为 null 表示不覆盖。 */
    private final Predicate<RawResponseView> successWhenOverride;

    /** 单次覆盖的错误分类；为 null 表示不覆盖。 */
    private final Function<RawResponseView, Failure> errorClassifierOverride;

    /** 单次覆盖的响应解包；为 null 表示不覆盖。 */
    private final ClientHooks.ResponseDecoder responseDecoderOverride;

    /** 单次覆盖的签名函数；为 null 表示不覆盖。 */
    private final Consumer<MutableRequest> requestSignerOverride;

    private HttpRequestSpec(String method, String path, Map<String, Object> params,
                            Map<String, List<String>> headers, BodyForm bodyForm, Object bodyValue,
                            String contentType, boolean skipAuth, Duration readTimeoutOverride,
                            Integer maxAttemptsOverride, String logCoordinateOverride,
                            Fallback fallbackOverride, boolean fallbackDisabled,
                            Predicate<RawResponseView> successWhenOverride,
                            Function<RawResponseView, Failure> errorClassifierOverride,
                            ClientHooks.ResponseDecoder responseDecoderOverride,
                            Consumer<MutableRequest> requestSignerOverride) {
        this.method = method;
        this.path = path;
        this.params = freezeParams(params);
        this.headers = freezeHeaders(headers);
        this.bodyForm = bodyForm;
        this.bodyValue = freezeBodyValue(bodyForm, bodyValue);
        this.contentType = contentType;
        this.skipAuth = skipAuth;
        this.readTimeoutOverride = readTimeoutOverride;
        this.maxAttemptsOverride = maxAttemptsOverride;
        this.logCoordinateOverride = logCoordinateOverride;
        this.fallbackOverride = fallbackOverride;
        this.fallbackDisabled = fallbackDisabled;
        this.successWhenOverride = successWhenOverride;
        this.errorClassifierOverride = errorClassifierOverride;
        this.responseDecoderOverride = responseDecoderOverride;
        this.requestSignerOverride = requestSignerOverride;
    }

    /**
     * 构造 GET 请求。
     *
     * @param path 相对路径或绝对地址，非空
     * @return 请求描述
     */
    public static HttpRequestSpec get(String path) {
        return of("GET", path);
    }

    /**
     * 构造 POST 请求。
     *
     * @param path 相对路径或绝对地址，非空
     * @return 请求描述
     */
    public static HttpRequestSpec post(String path) {
        return of("POST", path);
    }

    /**
     * 构造 PUT 请求。
     *
     * @param path 相对路径或绝对地址，非空
     * @return 请求描述
     */
    public static HttpRequestSpec put(String path) {
        return of("PUT", path);
    }

    /**
     * 构造 DELETE 请求。
     *
     * @param path 相对路径或绝对地址，非空
     * @return 请求描述
     */
    public static HttpRequestSpec delete(String path) {
        return of("DELETE", path);
    }

    /**
     * 构造指向绝对地址的 GET 请求，忽略客户端的基础地址。
     *
     * @param url 绝对地址，非空
     * @return 请求描述
     */
    public static HttpRequestSpec absolute(String url) {
        return of("GET", url);
    }

    private static HttpRequestSpec of(String method, String path) {
        Objects.requireNonNull(path, "path 不能为空");
        return new HttpRequestSpec(method, path, Map.of(), Map.of(), BodyForm.NONE, null, null,
                false, null, null, null, null, false, null, null, null, null);
    }

    /**
     * 追加或覆盖一个查询参数。值为 null 时忽略；同名后者覆盖前者。
     *
     * @param name  参数名，非空
     * @param value 参数值，未编码的原始值；为 null 时忽略
     * @return 新的请求描述
     */
    public HttpRequestSpec query(String name, Object value) {
        Objects.requireNonNull(name, "查询参数名不能为空");
        if (value == null) {
            return this;
        }
        Map<String, Object> next = new LinkedHashMap<>(params);
        next.put(name, value);
        return withBody(next, headers, bodyForm, bodyValue, contentType);
    }

    /**
     * 追加一个请求头的值。同名按首次设置的键大小写保留，值追加到该键下。
     *
     * @param name  请求头名，非空
     * @param value 请求头值
     * @return 新的请求描述
     */
    public HttpRequestSpec header(String name, String value) {
        Objects.requireNonNull(name, "请求头名不能为空");
        Map<String, List<String>> next = new LinkedHashMap<>();
        headers.forEach((key, values) -> next.put(key, new ArrayList<>(values)));
        String existing = findHeaderKey(next, name);
        next.computeIfAbsent(existing == null ? name : existing, key -> new ArrayList<>()).add(value);
        return withBody(params, next, bodyForm, bodyValue, contentType);
    }

    /**
     * 按大小写不敏感查找已存在的请求头键。HTTP 头名大小写不敏感，重复设置归到同一键下。
     *
     * @param headers 请求头
     * @param name    待查找的请求头名
     * @return 已存在的键；不存在时为 null
     */
    private static String findHeaderKey(Map<String, List<String>> headers, String name) {
        for (String key : headers.keySet()) {
            if (key.equalsIgnoreCase(name)) {
                return key;
            }
        }
        return null;
    }

    /**
     * 设置 JSON 对象请求体。
     *
     * @param body 请求体对象，可为 bean、Map、List
     * @return 新的请求描述
     */
    public HttpRequestSpec body(Object body) {
        return withBody(params, headers, BodyForm.JSON, body, null);
    }

    /**
     * 设置原始文本请求体，内容原样发出、不序列化。
     *
     * @param text        请求体文本
     * @param contentType 内容类型；为 null 时由调用流程决定默认值
     * @return 新的请求描述
     */
    public HttpRequestSpec bodyText(String text, String contentType) {
        return withBody(params, headers, BodyForm.TEXT, text, contentType);
    }

    /**
     * 设置表单键值对请求体。值为 null 的键被忽略。
     *
     * @param form 表单参数，保留插入顺序；可为 null
     * @return 新的请求描述
     */
    public HttpRequestSpec form(Map<String, Object> form) {
        Map<String, Object> copy = new LinkedHashMap<>();
        if (form != null) {
            form.forEach((key, value) -> {
                if (value != null) {
                    copy.put(key, value);
                }
            });
        }
        return withBody(params, headers, BodyForm.FORM, copy, null);
    }

    /**
     * 标记本次调用跳过鉴权，不注入令牌。
     *
     * @return 新的请求描述
     */
    public HttpRequestSpec skipAuth() {
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                true, readTimeoutOverride, maxAttemptsOverride, logCoordinateOverride,
                fallbackOverride, fallbackDisabled, successWhenOverride, errorClassifierOverride,
                responseDecoderOverride, requestSignerOverride);
    }

    /**
     * 覆盖本次调用的读取超时。
     *
     * @param readTimeout 读取超时，非空
     * @return 新的请求描述
     */
    public HttpRequestSpec timeout(Duration readTimeout) {
        Objects.requireNonNull(readTimeout, "读取超时不能为空");
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeout, maxAttemptsOverride, logCoordinateOverride,
                fallbackOverride, fallbackDisabled, successWhenOverride, errorClassifierOverride,
                responseDecoderOverride, requestSignerOverride);
    }

    /**
     * 覆盖本次调用的重试次数（普通预算），不覆盖令牌失效预算。
     *
     * @param maxAttempts 重试次数（含首次）
     * @return 新的请求描述
     */
    public HttpRequestSpec maxAttempts(int maxAttempts) {
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttempts, logCoordinateOverride,
                fallbackOverride, fallbackDisabled, successWhenOverride, errorClassifierOverride,
                responseDecoderOverride, requestSignerOverride);
    }

    /**
     * 覆盖本次调用的日志坐标。
     *
     * @param logCoordinate 日志坐标
     * @return 新的请求描述
     */
    public HttpRequestSpec logCoordinate(String logCoordinate) {
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttemptsOverride, logCoordinate,
                fallbackOverride, fallbackDisabled, successWhenOverride, errorClassifierOverride,
                responseDecoderOverride, requestSignerOverride);
    }

    /**
     * 设置接口级降级策略，整体覆盖客户端级与应用级。
     *
     * @param fallback 降级策略，非空
     * @return 新的请求描述
     */
    public HttpRequestSpec fallback(Fallback fallback) {
        Objects.requireNonNull(fallback, "降级策略不能为空");
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttemptsOverride, logCoordinateOverride,
                fallback, false, successWhenOverride, errorClassifierOverride,
                responseDecoderOverride, requestSignerOverride);
    }

    /**
     * 显式禁用本次调用的降级，不回落到客户端级与应用级。
     *
     * @return 新的请求描述
     */
    public HttpRequestSpec noFallback() {
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttemptsOverride, logCoordinateOverride,
                null, true, successWhenOverride, errorClassifierOverride,
                responseDecoderOverride, requestSignerOverride);
    }

    /**
     * 覆盖本次调用的成功判定。接口级判定优先于客户端级。
     *
     * @param successWhen 成功判定函数，非空
     * @return 新的请求描述
     */
    public HttpRequestSpec successWhen(Predicate<RawResponseView> successWhen) {
        Objects.requireNonNull(successWhen, "成功判定函数不能为空");
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttemptsOverride, logCoordinateOverride,
                fallbackOverride, fallbackDisabled, successWhen, errorClassifierOverride,
                responseDecoderOverride, requestSignerOverride);
    }

    /**
     * 覆盖本次调用的错误分类。接口级分类优先于客户端级。
     *
     * @param errorClassifier 错误分类函数，非空
     * @return 新的请求描述
     */
    public HttpRequestSpec errorClassifier(Function<RawResponseView, Failure> errorClassifier) {
        Objects.requireNonNull(errorClassifier, "错误分类函数不能为空");
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttemptsOverride, logCoordinateOverride,
                fallbackOverride, fallbackDisabled, successWhenOverride, errorClassifier,
                responseDecoderOverride, requestSignerOverride);
    }

    /**
     * 覆盖本次调用的响应解包。接口级解包优先于客户端级。
     *
     * @param responseDecoder 响应解包函数，非空
     * @return 新的请求描述
     */
    public HttpRequestSpec responseDecoder(ClientHooks.ResponseDecoder responseDecoder) {
        Objects.requireNonNull(responseDecoder, "响应解包函数不能为空");
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttemptsOverride, logCoordinateOverride,
                fallbackOverride, fallbackDisabled, successWhenOverride, errorClassifierOverride,
                responseDecoder, requestSignerOverride);
    }

    /**
     * 覆盖本次调用的签名函数。接口级签名优先于客户端级。
     *
     * @param requestSigner 签名函数，非空
     * @return 新的请求描述
     */
    public HttpRequestSpec requestSigner(Consumer<MutableRequest> requestSigner) {
        Objects.requireNonNull(requestSigner, "签名函数不能为空");
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttemptsOverride, logCoordinateOverride,
                fallbackOverride, fallbackDisabled, successWhenOverride, errorClassifierOverride,
                responseDecoderOverride, requestSigner);
    }

    /**
     * 获取单次覆盖的成功判定。
     *
     * @return 成功判定；未覆盖时为 null
     */
    public Predicate<RawResponseView> getSuccessWhenOverride() {
        return successWhenOverride;
    }

    /**
     * 获取单次覆盖的错误分类。
     *
     * @return 错误分类；未覆盖时为 null
     */
    public Function<RawResponseView, Failure> getErrorClassifierOverride() {
        return errorClassifierOverride;
    }

    /**
     * 获取单次覆盖的响应解包。
     *
     * @return 响应解包；未覆盖时为 null
     */
    public ClientHooks.ResponseDecoder getResponseDecoderOverride() {
        return responseDecoderOverride;
    }

    /**
     * 获取单次覆盖的签名函数。
     *
     * @return 签名函数；未覆盖时为 null
     */
    public Consumer<MutableRequest> getRequestSignerOverride() {
        return requestSignerOverride;
    }

    /**
     * 从本描述生成一份全新的待发请求，供鉴权与签名函数修改。
     *
     * @param baseUrl 客户端基础地址；路径已是绝对地址时忽略
     * @return 待发请求
     */
    public MutableRequest toMutableRequest(String baseUrl) {
        return new MutableRequest(method, path, baseUrl, params, headers, bodyForm, bodyValue, contentType);
    }

    /**
     * 获取请求方法。
     *
     * @return 请求方法
     */
    public String method() {
        return method;
    }

    /**
     * 获取路径或绝对地址。
     *
     * @return 路径或绝对地址
     */
    public String path() {
        return path;
    }

    /**
     * 获取查询参数，保留插入顺序，值为未编码的原始值。返回的映射不可修改。
     *
     * @return 查询参数
     */
    public Map<String, Object> queryParams() {
        return params;
    }

    /**
     * 获取多值请求头。返回的映射与其中的列表均不可修改。
     *
     * @return 请求头
     */
    public Map<String, List<String>> headers() {
        return headers;
    }

    /**
     * 获取请求体形态。
     *
     * @return 请求体形态
     */
    public BodyForm bodyForm() {
        return bodyForm;
    }

    /**
     * 获取请求体内容。
     *
     * @return 请求体内容；无请求体时为 null
     */
    public Object bodyValue() {
        return bodyValue;
    }

    /**
     * 获取显式指定的内容类型。
     *
     * @return 内容类型；未指定时为 null
     */
    public String contentType() {
        return contentType;
    }

    /**
     * 是否跳过鉴权。
     *
     * @return true 表示不注入令牌
     */
    public boolean isSkipAuth() {
        return skipAuth;
    }

    /**
     * 获取单次覆盖的读取超时。
     *
     * @return 读取超时；未覆盖时为 null
     */
    public Duration getReadTimeoutOverride() {
        return readTimeoutOverride;
    }

    /**
     * 获取单次覆盖的重试次数。
     *
     * @return 重试次数；未覆盖时为 null
     */
    public Integer getMaxAttemptsOverride() {
        return maxAttemptsOverride;
    }

    /**
     * 获取单次覆盖的日志坐标。
     *
     * @return 日志坐标；未覆盖时为 null
     */
    public String getLogCoordinateOverride() {
        return logCoordinateOverride;
    }

    /**
     * 获取接口级降级策略。
     *
     * @return 降级策略；未配置时为 null
     */
    public Fallback getFallbackOverride() {
        return fallbackOverride;
    }

    /**
     * 是否显式禁用降级。
     *
     * @return true 表示本次调用不降级
     */
    public boolean isFallbackDisabled() {
        return fallbackDisabled;
    }

    private HttpRequestSpec withBody(Map<String, Object> params, Map<String, List<String>> headers,
                                     BodyForm bodyForm, Object bodyValue, String contentType) {
        return new HttpRequestSpec(method, path, params, headers, bodyForm, bodyValue, contentType,
                skipAuth, readTimeoutOverride, maxAttemptsOverride, logCoordinateOverride,
                fallbackOverride, fallbackDisabled, successWhenOverride, errorClassifierOverride,
                responseDecoderOverride, requestSignerOverride);
    }

    private static Map<String, List<String>> freezeHeaders(Map<String, List<String>> headers) {
        Map<String, List<String>> frozen = new LinkedHashMap<>();
        headers.forEach((key, values) -> frozen.put(key, Collections.unmodifiableList(new ArrayList<>(values))));
        return Collections.unmodifiableMap(frozen);
    }

    private static Map<String, Object> freezeParams(Map<String, Object> params) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(params));
    }

    private static Object freezeBodyValue(BodyForm form, Object value) {
        if (form == BodyForm.FORM && value instanceof Map<?, ?> map) {
            Map<String, Object> frozen = new LinkedHashMap<>();
            map.forEach((key, item) -> frozen.put(String.valueOf(key), item));
            return Collections.unmodifiableMap(frozen);
        }
        return value;
    }
}
