package cn.kennylee.banyan.spring.gateway.support;

import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;

/**
 * 消息体内容的三种类别：文本、流式、二进制。
 *
 * <p>文本类才会被记录 body；流式类不记录也不累积；其余一律按二进制处理。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public enum ContentKind {

    /** 文本：可按上限记录 body。 */
    TEXT,

    /** 流式：不记录、不累积 body。 */
    STREAM,

    /** 二进制：不记录 body。 */
    BINARY;

    /**
     * 按媒体类型判定内容类别。
     *
     * @param contentType 媒体类型，可为 null
     * @return 内容类别；null 或无法解析时返回 {@link #BINARY}
     */
    public static ContentKind of(MediaType contentType) {
        if (contentType == null) {
            return BINARY;
        }
        String type = contentType.getType();
        String subtype = contentType.getSubtype();
        if ("text".equalsIgnoreCase(type)) {
            return "event-stream".equalsIgnoreCase(subtype) ? STREAM : TEXT;
        }
        if ("application".equalsIgnoreCase(type)) {
            if ("stream+json".equalsIgnoreCase(subtype)) {
                return STREAM;
            }
            if ("json".equalsIgnoreCase(subtype) || "xml".equalsIgnoreCase(subtype)
                    || "x-www-form-urlencoded".equalsIgnoreCase(subtype)) {
                return TEXT;
            }
            if (subtype != null && (subtype.endsWith("+json") || subtype.endsWith("+xml"))) {
                return TEXT;
            }
        }
        return BINARY;
    }

    /**
     * 按 Content-Type 字符串判定内容类别。
     *
     * @param contentType Content-Type 字符串，可为 null 或非法
     * @return 内容类别；null、空白或非法时返回 {@link #BINARY}
     */
    public static ContentKind of(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return BINARY;
        }
        try {
            return of(MediaType.parseMediaType(contentType));
        } catch (InvalidMediaTypeException e) {
            return BINARY;
        }
    }
}
