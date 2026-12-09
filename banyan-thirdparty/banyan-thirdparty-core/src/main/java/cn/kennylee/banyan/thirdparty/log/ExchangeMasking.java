package cn.kennylee.banyan.thirdparty.log;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 交换日志的脱敏：查询参数与 JSON 报文字段。
 *
 * <p>请求头脱敏复用 {@code commons} 的 {@code LogSanitizer}；本类负责它不管的两处：
 * 完整地址里的查询参数、JSON 报文里的敏感字段。纯 JDK 实现，不解析 JSON 结构，
 * 按字段名做文本替换，因此不依赖任何 JSON 库。</p>
 *
 * <p>脱敏只在日志输出时进行；快照对象始终保存原始值，供代码显式取用。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ExchangeMasking {

    /** 敏感值占位符。 */
    private static final String MASKED = ExchangeLogOptions.MASKED;

    private ExchangeMasking() {
    }

    /**
     * 对完整地址里的敏感查询参数脱敏。
     *
     * @param url     完整地址，可为 null
     * @param options 日志选项
     * @return 脱敏后的地址；未开启脱敏或无敏感参数时原样返回
     */
    public static String url(String url, ExchangeLogOptions options) {
        if (url == null || !options.isMaskUrl()) {
            return url;
        }
        int queryStart = url.indexOf('?');
        if (queryStart < 0) {
            return url;
        }
        Set<String> masked = lowerSet(options.getMaskedQueryParams());
        String base = url.substring(0, queryStart);
        String query = url.substring(queryStart + 1);
        List<String> parts = new ArrayList<>();
        for (String part : query.split("&", -1)) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                parts.add(part);
                continue;
            }
            String name = part.substring(0, eq);
            if (masked.contains(name.toLowerCase(Locale.ROOT))) {
                parts.add(name + "=" + MASKED);
            } else {
                parts.add(part);
            }
        }
        return base + "?" + String.join("&", parts);
    }

    /**
     * 对 JSON 报文里的敏感字段脱敏。
     *
     * <p>按字段名做文本替换：{@code "字段名" : 值} 中的值替换为占位符。
     * 值可能是字符串、数字、布尔或嵌套对象；本方法不解析 JSON 结构，
     * 嵌套对象按配对花括号跳过。</p>
     *
     * @param body    报文文本，可为 null
     * @param options 日志选项
     * @return 脱敏后的报文；未开启脱敏时原样返回
     */
    public static String body(String body, ExchangeLogOptions options) {
        if (body == null || body.isEmpty() || !options.isMaskBody()) {
            return body;
        }
        Set<String> masked = lowerSet(options.getMaskedBodyFields());
        if (masked.isEmpty()) {
            return body;
        }
        // 先脱敏未转义的 JSON 字段，再脱敏转义形式（响应体里常把请求体原样回显成转义字符串）
        return maskEscaped(maskPlain(body, masked), masked);
    }

    /** 脱敏未转义的 JSON 字段。 */
    private static String maskPlain(String body, Set<String> masked) {
        StringBuilder result = new StringBuilder(body.length());
        int i = 0;
        while (i < body.length()) {
            char c = body.charAt(i);
            if (c != '"') {
                result.append(c);
                i++;
                continue;
            }
            int nameEnd = findStringEnd(body, i);
            if (nameEnd < 0) {
                result.append(body, i, body.length());
                break;
            }
            String name = body.substring(i + 1, nameEnd);
            int afterName = skipWhitespace(body, nameEnd + 1);
            if (afterName < body.length() && body.charAt(afterName) == ':'
                    && masked.contains(name.toLowerCase(Locale.ROOT))) {
                result.append(body, i, afterName + 1);
                int valueStart = skipWhitespace(body, afterName + 1);
                int valueEnd = findValueEnd(body, valueStart);
                result.append(' ').append(MASKED);
                i = valueEnd;
                continue;
            }
            result.append(body, i, nameEnd + 1);
            i = nameEnd + 1;
        }
        return result.toString();
    }

    /**
     * 脱敏转义形式的 JSON 字段：{@code \"字段名\":值}。
     *
     * <p>响应体常把请求体原样回显成转义字符串，未转义的字段名匹配找不到它。</p>
     */
    private static String maskEscaped(String body, Set<String> masked) {
        StringBuilder result = new StringBuilder(body.length());
        int i = 0;
        while (i < body.length()) {
            // 找转义的引号 "
            if (body.charAt(i) != '\\' || i + 1 >= body.length() || body.charAt(i + 1) != '"') {
                result.append(body.charAt(i));
                i++;
                continue;
            }
            int nameStart = i;
            int nameEnd = findEscapedStringEnd(body, i);
            if (nameEnd < 0) {
                result.append(body, i, body.length());
                break;
            }
            String name = body.substring(nameStart + 2, nameEnd);
            int afterName = skipWhitespace(body, nameEnd + 2);
            if (afterName < body.length() && body.charAt(afterName) == ':'
                    && masked.contains(name.toLowerCase(Locale.ROOT))) {
                result.append(body, nameStart, afterName + 1);
                int valueStart = skipWhitespace(body, afterName + 1);
                int valueEnd = findEscapedValueEnd(body, valueStart);
                result.append(' ').append(MASKED);
                i = valueEnd;
                continue;
            }
            result.append(body, nameStart, nameEnd + 2);
            i = nameEnd + 2;
        }
        return result.toString();
    }

    /**
     * 找转义字符串字面量的结束位置（指向结尾 {@code \"} 的反斜杠）。
     *
     * <p>只跳过 {@code \\ }（转义反斜杠）；{@code \"} 本身就是结束标记，不能跳过。</p>
     */
    private static int findEscapedStringEnd(String text, int openEscapedQuote) {
        int i = openEscapedQuote + 2;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                // \" 是结束标记；\ 后面跟别的字符才是转义序列
                if (text.charAt(i + 1) == '"') {
                    return i;
                }
                i += 2;
                continue;
            }
            if (c == '"') {
                // 未转义的引号：字段名意外结束
                return i - 1;
            }
            i++;
        }
        return -1;
    }

    /** 找转义形式的值结束位置（不含）。 */
    private static int findEscapedValueEnd(String text, int start) {
        if (start >= text.length()) {
            return start;
        }
        // 值可能是转义字符串 "..."
        if (text.charAt(start) == '\\' && start + 1 < text.length()
                && text.charAt(start + 1) == '"') {
            int end = findEscapedStringEnd(text, start);
            return end < 0 ? text.length() : end + 2;
        }
        int i = start;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == ',' || c == '}' || c == ']' || c == '\\' || Character.isWhitespace(c)) {
                return i;
            }
            i++;
        }
        return i;
    }

    /** 找字符串字面量的结束引号位置；未闭合时返回 -1。 */
    private static int findStringEnd(String text, int openQuote) {
        int i = openQuote + 1;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == '"') {
                return i;
            }
            i++;
        }
        return -1;
    }

    /** 跳过空白字符，返回下一个非空白位置。 */
    private static int skipWhitespace(String text, int from) {
        int i = from;
        while (i < text.length() && Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    /** 找一个 JSON 值的结束位置（不含）。 */
    private static int findValueEnd(String text, int start) {
        if (start >= text.length()) {
            return start;
        }
        char first = text.charAt(start);
        if (first == '"') {
            int end = findStringEnd(text, start);
            return end < 0 ? text.length() : end + 1;
        }
        if (first == '{' || first == '[') {
            int depth = 0;
            int i = start;
            while (i < text.length()) {
                char c = text.charAt(i);
                if (c == '"') {
                    int end = findStringEnd(text, i);
                    i = end < 0 ? text.length() : end + 1;
                    continue;
                }
                if (c == '{' || c == '[') {
                    depth++;
                } else if (c == '}' || c == ']') {
                    depth--;
                    if (depth == 0) {
                        return i + 1;
                    }
                }
                i++;
            }
            return text.length();
        }
        int i = start;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == ',' || c == '}' || c == ']' || Character.isWhitespace(c)) {
                return i;
            }
            i++;
        }
        return i;
    }

    private static Set<String> lowerSet(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        if (values != null) {
            values.forEach(value -> result.add(value.toLowerCase(Locale.ROOT)));
        }
        return result;
    }
}
