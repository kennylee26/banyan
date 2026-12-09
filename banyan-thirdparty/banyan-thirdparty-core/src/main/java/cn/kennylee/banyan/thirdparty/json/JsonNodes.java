package cn.kennylee.banyan.thirdparty.json;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 只读 JSON 树的默认实现。
 *
 * <p>节点不可变。缺失节点的所有取值方法返回默认值，不抛异常。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class JsonNodes {

    /** 缺失节点。 */
    static final JsonNode MISSING = new Missing();

    private JsonNodes() {
    }

    /**
     * 构造字符串节点。
     *
     * @param value 字符串值
     * @return 节点
     */
    static JsonNode text(String value) {
        return new Text(value);
    }

    /**
     * 构造数字节点。
     *
     * @param value 数字的原始文本
     * @return 节点
     */
    static JsonNode number(String value) {
        return new Number(value);
    }

    /**
     * 构造布尔节点。
     *
     * @param value 布尔值
     * @return 节点
     */
    static JsonNode bool(boolean value) {
        return new Bool(value);
    }

    /**
     * 构造对象节点。
     *
     * @param fields 字段表，保留插入顺序
     * @param raw    该子树的原始 JSON 文本
     * @return 节点
     */
    static JsonNode object(Map<String, JsonNode> fields, String raw) {
        return new Obj(fields, raw);
    }

    /**
     * 构造数组节点。
     *
     * @param elements 元素列表
     * @param raw      该子树的原始 JSON 文本
     * @return 节点
     */
    static JsonNode array(List<JsonNode> elements, String raw) {
        return new Arr(elements, raw);
    }

    /** 缺失节点：不抛异常，所有取值返回默认值。 */
    /**
     * 嵌套类型 Missing。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Missing implements JsonNode {

        @Override
        public JsonNode path(String fieldName) {
            return this;
        }

        @Override
        public JsonNode get(int index) {
            return this;
        }

        @Override
        public String asText() {
            return null;
        }

        @Override
        public int asInt() {
            return 0;
        }

        @Override
        public long asLong() {
            return 0L;
        }

        @Override
        public boolean asBoolean() {
            return false;
        }

        @Override
        public BigDecimal asDecimal() {
            return null;
        }

        @Override
        public String toJson() {
            return null;
        }

        @Override
        public boolean isMissing() {
            return true;
        }

        @Override
        public boolean isObject() {
            return false;
        }

        @Override
        public boolean isArray() {
            return false;
        }

        @Override
        public int size() {
            return 0;
        }

        @Override
        public List<String> fieldNames() {
            return List.of();
        }

        @Override
        public String toString() {
            return "missing";
        }
    }

    /** 字符串节点。 */
    /**
     * 嵌套类型 Text。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Text implements JsonNode {

        private final String value;

        private Text(String value) {
            this.value = value;
        }

        @Override
        public JsonNode path(String fieldName) {
            return MISSING;
        }

        @Override
        public JsonNode get(int index) {
            return MISSING;
        }

        @Override
        public String asText() {
            return value;
        }

        @Override
        public int asInt() {
            return Numbers.toInt(value);
        }

        @Override
        public long asLong() {
            return Numbers.toLong(value);
        }

        @Override
        public boolean asBoolean() {
            return Boolean.parseBoolean(value);
        }

        @Override
        public BigDecimal asDecimal() {
            return Numbers.toDecimal(value);
        }

        @Override
        public String toJson() {
            return "\"" + value + "\"";
        }

        @Override
        public boolean isMissing() {
            return false;
        }

        @Override
        public boolean isObject() {
            return false;
        }

        @Override
        public boolean isArray() {
            return false;
        }

        @Override
        public int size() {
            return 0;
        }

        @Override
        public List<String> fieldNames() {
            return List.of();
        }

        @Override
        public String toString() {
            return "text";
        }
    }

    /** 数字节点，保留原始文本以免丢精度。 */
    /**
     * 嵌套类型 Number。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Number implements JsonNode {

        private final String raw;

        private Number(String raw) {
            this.raw = raw;
        }

        @Override
        public JsonNode path(String fieldName) {
            return MISSING;
        }

        @Override
        public JsonNode get(int index) {
            return MISSING;
        }

        @Override
        public String asText() {
            return raw;
        }

        @Override
        public int asInt() {
            return Numbers.toInt(raw);
        }

        @Override
        public long asLong() {
            return Numbers.toLong(raw);
        }

        @Override
        public boolean asBoolean() {
            return false;
        }

        @Override
        public BigDecimal asDecimal() {
            return Numbers.toDecimal(raw);
        }

        @Override
        public String toJson() {
            return raw;
        }

        @Override
        public boolean isMissing() {
            return false;
        }

        @Override
        public boolean isObject() {
            return false;
        }

        @Override
        public boolean isArray() {
            return false;
        }

        @Override
        public int size() {
            return 0;
        }

        @Override
        public List<String> fieldNames() {
            return List.of();
        }

        @Override
        public String toString() {
            return "number";
        }
    }

    /** 布尔节点。 */
    /**
     * 嵌套类型 Bool。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Bool implements JsonNode {

        private final boolean value;

        private Bool(boolean value) {
            this.value = value;
        }

        @Override
        public JsonNode path(String fieldName) {
            return MISSING;
        }

        @Override
        public JsonNode get(int index) {
            return MISSING;
        }

        @Override
        public String asText() {
            return String.valueOf(value);
        }

        @Override
        public int asInt() {
            return value ? 1 : 0;
        }

        @Override
        public long asLong() {
            return value ? 1L : 0L;
        }

        @Override
        public boolean asBoolean() {
            return value;
        }

        @Override
        public BigDecimal asDecimal() {
            return value ? BigDecimal.ONE : BigDecimal.ZERO;
        }

        @Override
        public String toJson() {
            return String.valueOf(value);
        }

        @Override
        public boolean isMissing() {
            return false;
        }

        @Override
        public boolean isObject() {
            return false;
        }

        @Override
        public boolean isArray() {
            return false;
        }

        @Override
        public int size() {
            return 0;
        }

        @Override
        public List<String> fieldNames() {
            return List.of();
        }

        @Override
        public String toString() {
            return "bool";
        }
    }

    /** 对象节点。 */
    /**
     * 嵌套类型 Obj。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Obj implements JsonNode {

        private final Map<String, JsonNode> fields;

        private final String raw;

        private Obj(Map<String, JsonNode> fields, String raw) {
            this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
            this.raw = raw;
        }

        @Override
        public String toJson() {
            return raw;
        }

        @Override
        public JsonNode path(String fieldName) {
            if (fieldName == null) {
                return MISSING;
            }
            JsonNode node = fields.get(fieldName);
            return node == null ? MISSING : node;
        }

        @Override
        public JsonNode get(int index) {
            return MISSING;
        }

        @Override
        public String asText() {
            return null;
        }

        @Override
        public int asInt() {
            return 0;
        }

        @Override
        public long asLong() {
            return 0L;
        }

        @Override
        public boolean asBoolean() {
            return false;
        }

        @Override
        public BigDecimal asDecimal() {
            return null;
        }

        @Override
        public boolean isMissing() {
            return false;
        }

        @Override
        public boolean isObject() {
            return true;
        }

        @Override
        public boolean isArray() {
            return false;
        }

        @Override
        public int size() {
            return fields.size();
        }

        @Override
        public List<String> fieldNames() {
            return List.copyOf(fields.keySet());
        }

        @Override
        public String toString() {
            return "object(" + fields.size() + ")";
        }
    }

    /** 数组节点。 */
    /**
     * 嵌套类型 Arr。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Arr implements JsonNode {

        private final List<JsonNode> elements;

        private final String raw;

        private Arr(List<JsonNode> elements, String raw) {
            this.elements = Collections.unmodifiableList(new ArrayList<>(elements));
            this.raw = raw;
        }

        @Override
        public String toJson() {
            return raw;
        }

        @Override
        public JsonNode path(String fieldName) {
            return MISSING;
        }

        @Override
        public JsonNode get(int index) {
            if (index < 0 || index >= elements.size()) {
                return MISSING;
            }
            return elements.get(index);
        }

        @Override
        public String asText() {
            return null;
        }

        @Override
        public int asInt() {
            return 0;
        }

        @Override
        public long asLong() {
            return 0L;
        }

        @Override
        public boolean asBoolean() {
            return false;
        }

        @Override
        public BigDecimal asDecimal() {
            return null;
        }

        @Override
        public boolean isMissing() {
            return false;
        }

        @Override
        public boolean isObject() {
            return false;
        }

        @Override
        public boolean isArray() {
            return true;
        }

        @Override
        public int size() {
            return elements.size();
        }

        @Override
        public List<String> fieldNames() {
            return List.of();
        }

        @Override
        public String toString() {
            return "array(" + elements.size() + ")";
        }
    }

    /** 文本到数字的转换，失败时返回默认值。 */
    /**
     * 嵌套类型 Numbers。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Numbers {

        private Numbers() {
        }

        private static int toInt(String value) {
            if (value == null) {
                return 0;
            }
            try {
                return new BigDecimal(value.trim()).intValueExact();
            } catch (RuntimeException e) {
                return 0;
            }
        }

        private static long toLong(String value) {
            if (value == null) {
                return 0L;
            }
            try {
                return new BigDecimal(value.trim()).longValueExact();
            } catch (RuntimeException e) {
                return 0L;
            }
        }

        private static BigDecimal toDecimal(String value) {
            if (value == null) {
                return null;
            }
            try {
                return new BigDecimal(value.trim());
            } catch (RuntimeException e) {
                return null;
            }
        }
    }
}
