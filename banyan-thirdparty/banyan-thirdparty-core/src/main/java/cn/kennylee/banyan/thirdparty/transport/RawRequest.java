package cn.kennylee.banyan.thirdparty.transport;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 交给传输层的待发请求。
 *
 * <p>地址已拼接完成且查询串已按统一规则编码，传输层直接使用即可。
 * 请求体以字节表达，文本解码由调用流程负责，传输层不决定字符集。</p>
 *
 * <p>读取超时按请求生效；连接超时由调用流程填入，但<b>允许传输实现忽略</b>
 * （JDK 自带 HTTP 客户端的连接超时是实例级的）。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RawRequest {

    /** 请求方法。 */
    private final String method;

    /** 已拼接完成且查询串已编码的绝对地址。 */
    private final URI uri;

    /** 多值请求头；不可修改。 */
    private final Map<String, List<String>> headers;

    /** 请求体字节；无请求体时为 null。 */
    private final byte[] body;

    /** 本次生效的读取超时。 */
    private final Duration readTimeout;

    /** 本次生效的连接超时；传输实现允许忽略。 */
    private final Duration connectTimeout;

    /** 是否跟随重定向。 */
    private final boolean followRedirects;

    private RawRequest(Builder builder) {
        this.method = Objects.requireNonNull(builder.method, "请求方法不能为空");
        this.uri = Objects.requireNonNull(builder.uri, "请求地址不能为空");
        this.headers = freeze(builder.headers);
        this.body = builder.body;
        this.readTimeout = builder.readTimeout;
        this.connectTimeout = builder.connectTimeout;
        this.followRedirects = builder.followRedirects;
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
     * 获取请求方法。
     *
     * @return 请求方法
     */
    public String getMethod() {
        return method;
    }

    /**
     * 获取绝对地址，查询串已编码。
     *
     * @return 绝对地址
     */
    public URI getUri() {
        return uri;
    }

    /**
     * 获取多值请求头。返回的映射与其中的列表均不可修改。
     *
     * @return 请求头
     */
    public Map<String, List<String>> getHeaders() {
        return headers;
    }

    /**
     * 获取请求体字节。
     *
     * @return 请求体字节；无请求体时为 null
     */
    public byte[] getBody() {
        return body;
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
     * 获取本次生效的连接超时。传输实现允许忽略。
     *
     * @return 连接超时；未设置时为 null
     */
    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    /**
     * 是否跟随重定向。
     *
     * @return true 表示跟随
     */
    public boolean isFollowRedirects() {
        return followRedirects;
    }

    private static Map<String, List<String>> freeze(Map<String, List<String>> headers) {
        Map<String, List<String>> frozen = new LinkedHashMap<>();
        headers.forEach((name, values) -> frozen.put(name,
                Collections.unmodifiableList(new ArrayList<>(values))));
        return Collections.unmodifiableMap(frozen);
    }

    /**
     * 待发请求构建器。
     * @author kennylee
     * @since 0.1.0
     */
    public static final class Builder {

        private String method;
        private URI uri;
        private Map<String, List<String>> headers = Map.of();
        private byte[] body;
        private Duration readTimeout;
        private Duration connectTimeout;
        private boolean followRedirects = true;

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
         * 设置绝对地址，查询串需已编码。
         *
         * @param uri 绝对地址
         * @return 本构建器
         */
        public Builder uri(URI uri) {
            this.uri = uri;
            return this;
        }

        /**
         * 设置多值请求头。
         *
         * @param headers 请求头
         * @return 本构建器
         */
        public Builder headers(Map<String, List<String>> headers) {
            this.headers = headers == null ? Map.of() : headers;
            return this;
        }

        /**
         * 设置请求体字节。
         *
         * @param body 请求体字节；可为 null
         * @return 本构建器
         */
        public Builder body(byte[] body) {
            this.body = body;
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
         * 设置本次生效的连接超时；传输实现允许忽略。
         *
         * @param connectTimeout 连接超时；可为 null
         * @return 本构建器
         */
        public Builder connectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
            return this;
        }

        /**
         * 设置是否跟随重定向。
         *
         * @param followRedirects true 表示跟随
         * @return 本构建器
         */
        public Builder followRedirects(boolean followRedirects) {
            this.followRedirects = followRedirects;
            return this;
        }

        /**
         * 构建待发请求。
         *
         * @return 待发请求
         */
        public RawRequest build() {
            return new RawRequest(this);
        }
    }
}
