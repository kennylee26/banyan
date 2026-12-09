package cn.kennylee.banyan.thirdparty.exchange;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 一次尝试的待发请求，供鉴权与签名函数读取与修改。
 *
 * <p>每次尝试由调用流程从请求描述重新生成一份全新实例，上一次尝试的改动不残留，
 * 因此鉴权与签名函数不需要自己保证幂等。签名函数返回后调用流程不再修改本对象，
 * 保证签名计算所依据的内容与实际发出的内容一致。</p>
 *
 * <p>查询参数保留插入顺序，值为未编码的原始值；排序与编码由签名函数自行决定。
 * 同名查询参数后者覆盖前者，不支持重复键。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class MutableRequest {

    /** 请求方法。 */
    private String method;

    /** 不含查询串的绝对地址。 */
    private URI baseUri;

    /** 查询参数，保留插入顺序，值为未编码的原始值。 */
    private final Map<String, Object> params;

    /** 多值请求头。 */
    private final Map<String, List<String>> headers;

    /** 请求体形态。 */
    private BodyForm bodyForm;

    /** 请求体内容。 */
    private Object bodyValue;

    /** 显式指定的内容类型。 */
    private String contentType;

    /**
     * 由请求描述构造待发请求。
     *
     * @param method      请求方法
     * @param path        相对路径或绝对地址
     * @param baseUrl     客户端基础地址；路径已是绝对地址时忽略
     * @param params      查询参数
     * @param headers     多值请求头
     * @param bodyForm    请求体形态
     * @param bodyValue   请求体内容
     * @param contentType 显式指定的内容类型，可为 null
     */
    public MutableRequest(String method, String path, String baseUrl, Map<String, Object> params,
                          Map<String, List<String>> headers, BodyForm bodyForm, Object bodyValue,
                          String contentType) {
        this.method = method;
        this.baseUri = resolveBaseUri(path, baseUrl);
        this.params = new LinkedHashMap<>(params);
        this.headers = new LinkedHashMap<>();
        headers.forEach((key, values) -> this.headers.put(key, new ArrayList<>(values)));
        this.bodyForm = bodyForm;
        // 表单与 JSON 形态的请求体必须是可变副本：签名函数要往里加参数
        this.bodyValue = copyBodyValue(bodyForm, bodyValue);
        this.contentType = contentType;
    }

    /** 请求体内容：表单与 JSON Map 形态复制为可变副本，签名函数可修改。 */
    private static Object copyBodyValue(BodyForm form, Object value) {
        if (form == BodyForm.FORM && value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, item) -> copy.put(String.valueOf(key), item));
            return copy;
        }
        if (form == BodyForm.JSON && value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, item) -> copy.put(String.valueOf(key), item));
            return copy;
        }
        return value;
    }

    private static URI resolveBaseUri(String path, String baseUrl) {
        if (path.startsWith("http://") || path.startsWith("https://")) {
            return URI.create(path);
        }
        String base = baseUrl == null ? "" : baseUrl;
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String relative = path.startsWith("/") ? path : "/" + path;
        return URI.create(base + relative);
    }

    /**
     * 追加或覆盖一个查询参数。值为 null 时忽略。
     *
     * @param name  参数名，非空
     * @param value 参数值，未编码的原始值；为 null 时忽略
     * @return 本实例
     */
    public MutableRequest query(String name, Object value) {
        Objects.requireNonNull(name, "查询参数名不能为空");
        if (value != null) {
            params.put(name, value);
        }
        return this;
    }

    /**
     * 整组替换查询参数。替换后的顺序由传入映射的迭代顺序决定。
     *
     * @param replacement 新的查询参数，值为 null 的键被忽略；可为 null
     * @return 本实例
     */
    public MutableRequest replaceQuery(Map<String, Object> replacement) {
        params.clear();
        if (replacement != null) {
            replacement.forEach((key, value) -> {
                if (value != null) {
                    params.put(key, value);
                }
            });
        }
        return this;
    }

    /**
     * 追加一个请求头的值。
     *
     * @param name  请求头名，非空
     * @param value 请求头值
     * @return 本实例
     */
    public MutableRequest header(String name, String value) {
        Objects.requireNonNull(name, "请求头名不能为空");
        String existing = findHeaderKey(name);
        headers.computeIfAbsent(existing == null ? name : existing, key -> new ArrayList<>()).add(value);
        return this;
    }

    /**
     * 覆盖一个请求头，已有的值全部替换。
     *
     * @param name  请求头名，非空
     * @param value 请求头值
     * @return 本实例
     */
    public MutableRequest setHeader(String name, String value) {
        Objects.requireNonNull(name, "请求头名不能为空");
        List<String> values = new ArrayList<>();
        values.add(value);
        String existing = findHeaderKey(name);
        if (existing != null) {
            headers.remove(existing);
        }
        headers.put(name, values);
        return this;
    }

    /**
     * 按大小写不敏感查找已存在的请求头键。HTTP 头名大小写不敏感，重复设置归到同一键下。
     *
     * @param name 待查找的请求头名
     * @return 已存在的键；不存在时为 null
     */
    private String findHeaderKey(String name) {
        for (String key : headers.keySet()) {
            if (key.equalsIgnoreCase(name)) {
                return key;
            }
        }
        return null;
    }

    /**
     * 整体替换请求体与内容类型，用于整包加密等场景。
     *
     * @param body        新的请求体文本
     * @param contentType 新的内容类型
     * @return 本实例
     */
    public MutableRequest replaceBody(String body, String contentType) {
        this.bodyForm = BodyForm.TEXT;
        this.bodyValue = body;
        this.contentType = contentType;
        return this;
    }

    /**
     * 替换 JSON 请求体对象，保持 JSON 形态。用于签名参数注入 body 的场景。
     *
     * @param jsonBody JSON 请求体对象（bean、Map 或 List），非空
     * @return 本实例
     */
    public MutableRequest replaceJsonBody(Object jsonBody) {
        Objects.requireNonNull(jsonBody, "JSON 请求体不能为空");
        this.bodyForm = BodyForm.JSON;
        this.bodyValue = copyBodyValue(BodyForm.JSON, jsonBody);
        this.contentType = null;
        return this;
    }

    /**
     * 往 JSON 请求体对象里追加或覆盖一个字段。请求体不是 Map 时抛异常。
     *
     * @param name  字段名，非空
     * @param value 字段值
     * @return 本实例
     */
    public MutableRequest jsonField(String name, Object value) {
        Objects.requireNonNull(name, "字段名不能为空");
        if (!(bodyValue instanceof Map<?, ?>)) {
            throw new IllegalStateException("JSON 请求体不是 Map，无法按字段修改；请用 replaceJsonBody 整体替换");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) bodyValue;
        map.put(name, value);
        return this;
    }

    /**
     * 往表单请求体里追加或覆盖一个参数。请求体不是表单形态时抛异常。
     *
     * @param name  参数名，非空
     * @param value 参数值
     * @return 本实例
     */
    public MutableRequest formParam(String name, Object value) {
        Objects.requireNonNull(name, "参数名不能为空");
        if (bodyForm != BodyForm.FORM) {
            throw new IllegalStateException("请求体不是表单形态，当前为 " + bodyForm);
        }
        if (!(bodyValue instanceof Map<?, ?>)) {
            throw new IllegalStateException("表单请求体不是 Map，无法按参数修改");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) bodyValue;
        map.put(name, value);
        return this;
    }

    /**
     * 获取可变表单参数视图。请求体不是表单形态时抛异常。
     *
     * @return 可修改的表单参数
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> formParams() {
        if (bodyForm != BodyForm.FORM || !(bodyValue instanceof Map<?, ?>)) {
            throw new IllegalStateException("请求体不是表单形态，当前为 " + bodyForm);
        }
        return (Map<String, Object>) bodyValue;
    }

    /**
     * 获取可变 JSON 字段视图。请求体不是 JSON Map 形态时抛异常。
     *
     * @return 可修改的 JSON 字段
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> jsonFields() {
        if (bodyForm != BodyForm.JSON || !(bodyValue instanceof Map<?, ?>)) {
            throw new IllegalStateException("请求体不是 JSON Map 形态，当前为 " + bodyForm);
        }
        return (Map<String, Object>) bodyValue;
    }

    /**
     * 修改不含查询串的绝对地址，用于换 host。
     *
     * @param uri 新的绝对地址，非空
     * @return 本实例
     */
    public MutableRequest baseUri(URI uri) {
        this.baseUri = Objects.requireNonNull(uri, "绝对地址不能为空");
        return this;
    }

    /**
     * 修改请求方法。
     *
     * @param method 请求方法，非空
     * @return 本实例
     */
    public MutableRequest method(String method) {
        this.method = Objects.requireNonNull(method, "请求方法不能为空");
        return this;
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
     * 获取不含查询串的绝对地址。
     *
     * @return 绝对地址
     */
    public URI baseUri() {
        return baseUri;
    }

    /**
     * 获取查询参数，保留插入顺序，值为未编码的原始值。返回的映射可修改。
     *
     * @return 查询参数
     */
    public Map<String, Object> queryParams() {
        return params;
    }

    /**
     * 获取多值请求头。返回的映射可修改。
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
     * 取请求头的第一个值。
     *
     * @param name 请求头名
     * @return 第一个值；不存在时为 null
     */
    public String firstHeader(String name) {
        List<String> values = headers.get(name);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    /**
     * 取请求头的只读视图。
     *
     * @return 不可修改的请求头视图
     */
    public Map<String, List<String>> headerView() {
        Map<String, List<String>> view = new LinkedHashMap<>();
        headers.forEach((key, values) -> view.put(key, Collections.unmodifiableList(new ArrayList<>(values))));
        return Collections.unmodifiableMap(view);
    }
}
