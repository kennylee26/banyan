package cn.kennylee.banyan.thirdparty.transport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 传输层取回的原始响应。
 *
 * <p>响应体以字节表达，文本解码由调用流程按响应头声明的字符集负责。
 * 传输实现未保留响应体（如流式或超限）时标记 {@link #isBodyOmitted()}，
 * 调用流程据此跳过响应解码与响应体快照。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RawResponse {

    /** 响应状态码。 */
    private final int status;

    /** 多值响应头；不可修改。 */
    private final Map<String, List<String>> headers;

    /** 响应体字节；未保留时为 null。 */
    private final byte[] body;

    /** 传输层是否未保留响应体。 */
    private final boolean bodyOmitted;

    private RawResponse(Builder builder) {
        this.status = builder.status;
        this.headers = freeze(builder.headers);
        this.body = builder.body;
        this.bodyOmitted = builder.bodyOmitted;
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
     * 获取响应状态码。
     *
     * @return 响应状态码
     */
    public int getStatus() {
        return status;
    }

    /**
     * 获取多值响应头。返回的映射与其中的列表均不可修改。
     *
     * @return 响应头
     */
    public Map<String, List<String>> getHeaders() {
        return headers;
    }

    /**
     * 获取响应体字节。
     *
     * @return 响应体字节；未保留或无响应体时为 null
     */
    public byte[] getBody() {
        return body;
    }

    /**
     * 传输层是否未保留响应体。
     *
     * @return true 表示未保留，调用流程应跳过响应解码与响应体快照
     */
    public boolean isBodyOmitted() {
        return bodyOmitted;
    }

    /**
     * 取响应头的第一个值。
     *
     * @param name 响应头名
     * @return 第一个值；不存在时为 null
     */
    public String firstHeader(String name) {
        List<String> values = headers.get(name);
        if (values == null) {
            // HTTP 头名大小写不敏感：JDK HttpClient 返回的键是小写
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                    values = entry.getValue();
                    break;
                }
            }
        }
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    private static Map<String, List<String>> freeze(Map<String, List<String>> headers) {
        Map<String, List<String>> frozen = new LinkedHashMap<>();
        headers.forEach((name, values) -> frozen.put(name,
                Collections.unmodifiableList(new ArrayList<>(values))));
        return Collections.unmodifiableMap(frozen);
    }

    /**
     * 原始响应构建器。
     * @author kennylee
     * @since 0.1.0
     */
    public static final class Builder {

        private int status;
        private Map<String, List<String>> headers = Map.of();
        private byte[] body;
        private boolean bodyOmitted;

        /**
         * 设置响应状态码。
         *
         * @param status 响应状态码
         * @return 本构建器
         */
        public Builder status(int status) {
            this.status = status;
            return this;
        }

        /**
         * 设置多值响应头。
         *
         * @param headers 响应头
         * @return 本构建器
         */
        public Builder headers(Map<String, List<String>> headers) {
            this.headers = headers == null ? Map.of() : headers;
            return this;
        }

        /**
         * 设置响应体字节。
         *
         * @param body 响应体字节；可为 null
         * @return 本构建器
         */
        public Builder body(byte[] body) {
            this.body = body;
            return this;
        }

        /**
         * 标记传输层未保留响应体。
         *
         * @param bodyOmitted true 表示未保留
         * @return 本构建器
         */
        public Builder bodyOmitted(boolean bodyOmitted) {
            this.bodyOmitted = bodyOmitted;
            return this;
        }

        /**
         * 构建原始响应。
         *
         * @return 原始响应
         */
        public RawResponse build() {
            return new RawResponse(this);
        }
    }
}
