package cn.kennylee.banyan.thirdparty.json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 只读 JSON 树的解析入口。
 *
 * <p>纯 JDK 递归下降解析，支持对象、数组、字符串（含转义与 Unicode 转义）、数字、布尔与 null。
 * 文本为 null、空白、格式错误或不完整时返回缺失节点，<b>不抛异常</b>，因此分类与判定函数
 * 不会因响应体形态异常而崩溃。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class JsonReaders {

    private JsonReaders() {
    }

    /**
     * 解析 JSON 文本为只读树。
     *
     * @param json JSON 文本，可为 null
     * @return 只读 JSON 树；无法解析时为缺失节点
     */
    public static JsonNode parse(String json) {
        if (json == null || json.isBlank()) {
            return JsonNodes.MISSING;
        }
        try {
            Parser parser = new Parser(json);
            parser.skipWhitespace();
            JsonNode node = parser.readValue();
            parser.skipWhitespace();
            if (!parser.atEnd()) {
                return JsonNodes.MISSING;
            }
            return node;
        } catch (JsonParseException e) {
            return JsonNodes.MISSING;
        }
    }

    /** 格式错误时抛出，由入口转成缺失节点。 */
    /**
     * 嵌套类型 JsonParseException。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class JsonParseException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private JsonParseException(String message) {
            super(message);
        }
    }

    /** 递归下降解析器。 */
    /**
     * 嵌套类型 Parser。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Parser {

        private final String text;

        private int pos;

        private Parser(String text) {
            this.text = text;
        }

        private boolean atEnd() {
            return pos >= text.length();
        }

        private void skipWhitespace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        private char peek() {
            if (atEnd()) {
                throw new JsonParseException("意外结束");
            }
            return text.charAt(pos);
        }

        private void expect(char expected) {
            if (atEnd() || text.charAt(pos) != expected) {
                throw new JsonParseException("期望 " + expected + " 于位置 " + pos);
            }
            pos++;
        }

        private JsonNode readValue() {
            skipWhitespace();
            char c = peek();
            return switch (c) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> JsonNodes.text(readString());
                case 't' -> readLiteral("true", JsonNodes.bool(true));
                case 'f' -> readLiteral("false", JsonNodes.bool(false));
                case 'n' -> readLiteral("null", JsonNodes.MISSING);
                default -> readNumber();
            };
        }

        private JsonNode readObject() {
            int start = pos;
            expect('{');
            Map<String, JsonNode> fields = new LinkedHashMap<>();
            skipWhitespace();
            if (peek() == '}') {
                pos++;
                return JsonNodes.object(fields, text.substring(start, pos));
            }
            while (true) {
                skipWhitespace();
                String name = readString();
                skipWhitespace();
                expect(':');
                JsonNode value = readValue();
                fields.put(name, value);
                skipWhitespace();
                char c = peek();
                if (c == ',') {
                    pos++;
                    continue;
                }
                if (c == '}') {
                    pos++;
                    return JsonNodes.object(fields, text.substring(start, pos));
                }
                throw new JsonParseException("对象中期望 , 或 } 于位置 " + pos);
            }
        }

        private JsonNode readArray() {
            int start = pos;
            expect('[');
            List<JsonNode> elements = new ArrayList<>();
            skipWhitespace();
            if (peek() == ']') {
                pos++;
                return JsonNodes.array(elements, text.substring(start, pos));
            }
            while (true) {
                elements.add(readValue());
                skipWhitespace();
                char c = peek();
                if (c == ',') {
                    pos++;
                    continue;
                }
                if (c == ']') {
                    pos++;
                    return JsonNodes.array(elements, text.substring(start, pos));
                }
                throw new JsonParseException("数组中期望 , 或 ] 于位置 " + pos);
            }
        }

        private JsonNode readLiteral(String literal, JsonNode node) {
            if (!text.startsWith(literal, pos)) {
                throw new JsonParseException("期望 " + literal + " 于位置 " + pos);
            }
            pos += literal.length();
            return node;
        }

        private JsonNode readNumber() {
            int start = pos;
            if (!atEnd() && (text.charAt(pos) == '-' || text.charAt(pos) == '+')) {
                pos++;
            }
            boolean hasDigit = false;
            while (!atEnd()) {
                char c = text.charAt(pos);
                if (c >= '0' && c <= '9') {
                    hasDigit = true;
                    pos++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '-' || c == '+') {
                    pos++;
                } else {
                    break;
                }
            }
            if (!hasDigit) {
                throw new JsonParseException("无法识别的值于位置 " + start);
            }
            return JsonNodes.number(text.substring(start, pos));
        }

        private String readString() {
            expect('"');
            StringBuilder builder = new StringBuilder();
            while (true) {
                if (atEnd()) {
                    throw new JsonParseException("字符串未结束");
                }
                char c = text.charAt(pos++);
                if (c == '"') {
                    return builder.toString();
                }
                if (c != '\\') {
                    builder.append(c);
                    continue;
                }
                if (atEnd()) {
                    throw new JsonParseException("转义序列未结束");
                }
                char escaped = text.charAt(pos++);
                switch (escaped) {
                    case '"' -> builder.append('"');
                    case '\\' -> builder.append('\\');
                    case '/' -> builder.append('/');
                    case 'b' -> builder.append('\b');
                    case 'f' -> builder.append('\f');
                    case 'n' -> builder.append('\n');
                    case 'r' -> builder.append('\r');
                    case 't' -> builder.append('\t');
                    case 'u' -> builder.append(readUnicode());
                    default -> throw new JsonParseException("未知转义 \\" + escaped);
                }
            }
        }

        private char readUnicode() {
            if (pos + 4 > text.length()) {
                throw new JsonParseException("Unicode 转义不完整");
            }
            String hex = text.substring(pos, pos + 4);
            pos += 4;
            try {
                return (char) Integer.parseInt(hex, 16);
            } catch (NumberFormatException e) {
                throw new JsonParseException("非法 Unicode 转义 \\u" + hex);
            }
        }
    }
}
