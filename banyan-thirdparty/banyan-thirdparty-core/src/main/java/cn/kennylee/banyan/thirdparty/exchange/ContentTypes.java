package cn.kennylee.banyan.thirdparty.exchange;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 请求体内容类型的默认值与表单编码。
 *
 * <p>内容类型的取值顺序：请求描述显式指定的 &gt; 客户端覆盖值（仅 JSON 形态）&gt; 形态默认值。
 * 客户端覆盖值只作用于 JSON 形态，表单与原始文本有自己的默认值。</p>
 *
 * <p>本类只支持键值对表单（{@code application/x-www-form-urlencoded}），
 * <b>不提供 multipart</b>。需要上传文件时用原始文本形态自行构造请求体并指定内容类型。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ContentTypes {

    /** JSON 默认内容类型。 */
    public static final String JSON = "application/json;charset=UTF-8";

    /** 表单默认内容类型。 */
    public static final String FORM = "application/x-www-form-urlencoded;charset=UTF-8";

    /** 原始文本默认内容类型。 */
    public static final String TEXT = "text/plain;charset=UTF-8";

    private ContentTypes() {
    }

    /**
     * 计算本次请求的内容类型。
     *
     * @param request           待发请求
     * @param clientContentType 客户端为 JSON 形态覆盖的内容类型，可为 null
     * @return 内容类型；无请求体时为 null
     */
    public static String forBody(MutableRequest request, String clientContentType) {
        String explicit = request.contentType();
        if (explicit != null) {
            return explicit;
        }
        return switch (request.bodyForm()) {
            case JSON -> clientContentType == null ? JSON : clientContentType;
            case FORM -> FORM;
            case TEXT -> TEXT;
            case NONE -> null;
        };
    }

    /**
     * 把表单键值对编码为请求体文本。
     *
     * <p>按键的迭代顺序输出；值为 null 的键被忽略；键与值按 UTF-8 编码；
     * 非字符串值按 {@code String.valueOf} 输出。</p>
     *
     * @param form 表单参数，可为 null
     * @return 编码后的文本；空表单为空串
     */
    public static String encodeForm(Map<String, Object> form) {
        if (form == null || form.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        form.forEach((key, value) -> {
            if (value == null) {
                return;
            }
            if (builder.length() > 0) {
                builder.append('&');
            }
            builder.append(encode(key)).append('=').append(encode(String.valueOf(value)));
        });
        return builder.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
