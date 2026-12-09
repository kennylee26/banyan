package cn.kennylee.banyan.thirdparty.exchange;

import cn.kennylee.banyan.thirdparty.json.JsonNode;
import cn.kennylee.banyan.thirdparty.json.JsonReaders;

import java.util.List;
import java.util.Map;

/**
 * 成功判定、错误分类与响应解包函数看到的原始响应。
 *
 * <p>提供状态码、响应头、响应体文本与解析后的只读 JSON 树。只读 JSON 树按响应体文本
 * 惰性解析一次并缓存；响应体不是 JSON 时返回缺失节点，取值不抛异常。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RawResponseView {

    /** 请求方法。 */
    private final String method;

    /** 请求路径（不含查询串）。 */
    private final String path;

    /** 响应状态码。 */
    private final int status;

    /** 多值响应头。 */
    private final Map<String, List<String>> headers;

    /** 响应体文本；二进制或未保留时为 null。 */
    private final String body;

    /** 解析后的只读 JSON 树；懒解析。 */
    private JsonNode json;

    /**
     * 构造原始响应视图。
     *
     * @param status  响应状态码；无响应时为 0
     * @param headers 多值响应头，可为 null
     * @param body    响应体文本，可为 null
     */
    public RawResponseView(int status, Map<String, List<String>> headers, String body) {
        this(null, null, status, headers, body);
    }

    /**
     * 构造带请求侧信息的原始响应视图。
     *
     * @param method  请求方法，可为 null
     * @param path    请求路径，可为 null
     * @param status  响应状态码
     * @param headers 多值响应头，可为 null
     * @param body    响应体文本，可为 null
     */
    public RawResponseView(String method, String path, int status,
                           Map<String, List<String>> headers, String body) {
        this.method = method;
        this.path = path;
        this.status = status;
        this.headers = headers == null ? Map.of() : headers;
        this.body = body;
    }

    /**
     * 获取请求方法。
     *
     * @return 请求方法；未知时为 null
     */
    public String method() {
        return method;
    }

    /**
     * 获取请求路径（不含查询串）。
     *
     * @return 请求路径；未知时为 null
     */
    public String path() {
        return path;
    }

    /**
     * 获取响应状态码。
     *
     * @return 响应状态码；无响应时为 0
     */
    public int status() {
        return status;
    }

    /**
     * 获取多值响应头。
     *
     * @return 响应头
     */
    public Map<String, List<String>> headers() {
        return headers;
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

    /**
     * 按大小写不敏感取响应头的全部值。
     *
     * @param name 响应头名
     * @return 全部值；不存在时为空列表
     */
    public List<String> headerValues(String name) {
        List<String> values = headers.get(name);
        if (values == null) {
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                    return List.copyOf(entry.getValue());
                }
            }
            return List.of();
        }
        return List.copyOf(values);
    }

    /**
     * 获取响应体文本。
     *
     * @return 响应体文本；二进制、未保留或无响应时为 null
     */
    public String body() {
        return body;
    }

    /**
     * 获取解析后的只读 JSON 树。响应体不是 JSON 时返回缺失节点，取值不抛异常。
     *
     * @return 只读 JSON 树
     */
    public JsonNode json() {
        if (json == null) {
            json = JsonReaders.parse(body);
        }
        return json;
    }

    /**
     * 响应状态码是否 2xx。
     *
     * @return true 表示状态码在 200–299 之间
     */
    public boolean isSuccessfulStatus() {
        return status >= 200 && status < 300;
    }
}
