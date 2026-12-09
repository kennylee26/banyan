package cn.kennylee.banyan.thirdparty.json;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 只读 JSON 树测试：取值、嵌套、数组、类型转换与缺失处理。
 *
 * @author kennylee
 * @since 0.1.0
 */
class JsonNodeTest {

    /** 按字段读取字符串。 */
    @Test
    void readsStringByFieldName() {
        JsonNode node = JsonReaders.parse("{\"code\":\"0\",\"msg\":\"ok\"}");

        assertEquals("0", node.path("code").asText());
        assertEquals("ok", node.path("msg").asText());
    }

    /** 按字段读取整数、长整数、布尔、小数。 */
    @Test
    void readsNumericAndBooleanTypes() {
        JsonNode node = JsonReaders.parse(
                "{\"i\":42,\"l\":9007199254740993,\"b\":true,\"d\":3.14}");

        assertEquals(42, node.path("i").asInt());
        assertEquals(9007199254740993L, node.path("l").asLong());
        assertTrue(node.path("b").asBoolean());
        assertEquals(new BigDecimal("3.14"), node.path("d").asDecimal());
    }

    /** 数字可读为字符串。 */
    @Test
    void readsNumberAsText() {
        JsonNode node = JsonReaders.parse("{\"code\":400001}");

        assertEquals("400001", node.path("code").asText());
    }

    /** 字符串可读为整数。 */
    @Test
    void readsStringAsInt() {
        JsonNode node = JsonReaders.parse("{\"code\":\"400001\"}");

        assertEquals(400001, node.path("code").asInt());
    }

    /** 嵌套逐层取值。 */
    @Test
    void readsNestedField() {
        JsonNode node = JsonReaders.parse("{\"data\":{\"code\":\"0\",\"total\":3}}");

        assertEquals("0", node.path("data").path("code").asText());
        assertEquals(3, node.path("data").path("total").asInt());
    }

    /** 中间层不是对象时标记不存在，不抛异常。 */
    @Test
    void nonObjectMiddleLayerIsMissing() {
        JsonNode node = JsonReaders.parse("{\"data\":\"text\"}");

        JsonNode inner = node.path("data").path("code");

        assertTrue(inner.isMissing());
        assertNull(inner.asText());
    }

    /** 字段不存在时标记不存在。 */
    @Test
    void missingFieldIsMarkedMissing() {
        JsonNode node = JsonReaders.parse("{\"code\":\"0\"}");

        JsonNode missing = node.path("absent");

        assertTrue(missing.isMissing());
        assertNull(missing.asText());
        assertEquals(0, missing.asInt());
        assertEquals(0L, missing.asLong());
        assertFalse(missing.asBoolean());
        assertNull(missing.asDecimal());
    }

    /** 数组按索引读取。 */
    @Test
    void readsArrayElementByIndex() {
        JsonNode node = JsonReaders.parse("{\"items\":[{\"id\":1},{\"id\":2}]}");

        JsonNode items = node.path("items");

        assertTrue(items.isArray());
        assertEquals(2, items.size());
        assertEquals(1, items.get(0).path("id").asInt());
        assertEquals(2, items.get(1).path("id").asInt());
    }

    /** 数组索引越界时标记不存在。 */
    @Test
    void arrayIndexOutOfBoundsIsMissing() {
        JsonNode items = JsonReaders.parse("{\"items\":[1]}").path("items");

        assertTrue(items.get(5).isMissing());
    }

    /** 顶层为数组时可直接按索引读取。 */
    @Test
    void topLevelArrayIsReadable() {
        JsonNode node = JsonReaders.parse("[10,20,30]");

        assertTrue(node.isArray());
        assertEquals(20, node.get(1).asInt());
    }

    /** null 值读取时不抛异常，标记不存在。 */
    @Test
    void nullValueIsMissingAndDoesNotThrow() {
        JsonNode node = JsonReaders.parse("{\"code\":null}");

        JsonNode value = node.path("code");

        assertTrue(value.isMissing());
        assertNull(value.asText());
    }

    /** 值无法转换时返回默认值，不抛异常。 */
    @Test
    void unconvertibleValueReturnsDefault() {
        JsonNode node = JsonReaders.parse("{\"code\":\"abc\",\"flag\":\"yes\"}");

        assertEquals(0, node.path("code").asInt());
        assertEquals(0L, node.path("code").asLong());
        assertNull(node.path("code").asDecimal());
        assertFalse(node.path("flag").asBoolean());
    }

    /** 布尔值读为字符串。 */
    @Test
    void readsBooleanAsText() {
        JsonNode node = JsonReaders.parse("{\"success\":true}");

        assertEquals("true", node.path("success").asText());
        assertTrue(node.path("success").asBoolean());
    }

    /** 对象与数组的类型判断。 */
    @Test
    void reportsObjectAndArrayKinds() {
        JsonNode node = JsonReaders.parse("{\"o\":{},\"a\":[],\"s\":\"x\"}");

        assertTrue(node.isObject());
        assertTrue(node.path("o").isObject());
        assertTrue(node.path("a").isArray());
        assertFalse(node.path("s").isObject());
        assertFalse(node.path("s").isArray());
    }

    /** 字段名列表。 */
    @Test
    void listsFieldNames() {
        JsonNode node = JsonReaders.parse("{\"b\":1,\"a\":2}");

        assertEquals(java.util.List.of("b", "a"), node.fieldNames());
    }

    /** 解析非 JSON 文本时标记不可解析，不抛异常。 */
    @Test
    void nonJsonTextIsMarkedUnparseable() {
        JsonNode node = JsonReaders.parse("<html>error</html>");

        assertTrue(node.isMissing());
        assertNull(node.asText());
    }

    /** 解析空文本时标记不可解析。 */
    @Test
    void blankTextIsMarkedUnparseable() {
        assertTrue(JsonReaders.parse("").isMissing());
        assertTrue(JsonReaders.parse("   ").isMissing());
        assertTrue(JsonReaders.parse(null).isMissing());
    }

    /** 解析不完整的 JSON 时标记不可解析，不抛异常。 */
    @Test
    void malformedJsonIsMarkedUnparseable() {
        assertTrue(JsonReaders.parse("{\"code\":").isMissing());
        assertTrue(JsonReaders.parse("{\"code\":\"0\"").isMissing());
    }

    /** 缺失节点上的所有取值方法都不抛异常。 */
    @Test
    void missingNodeNeverThrows() {
        JsonNode missing = JsonReaders.parse("{}").path("absent");

        assertNull(missing.asText());
        assertEquals(0, missing.asInt());
        assertEquals(0L, missing.asLong());
        assertFalse(missing.asBoolean());
        assertNull(missing.asDecimal());
        assertEquals(0, missing.size());
        assertTrue(missing.path("x").isMissing());
        assertTrue(missing.get(0).isMissing());
        assertTrue(missing.fieldNames().isEmpty());
    }

    /** 转义字符正确还原。 */
    @Test
    void unescapesStringValues() {
        JsonNode node = JsonReaders.parse("{\"msg\":\"line1\\nline2\\t\\\"q\\\"\\\\\"}");

        assertEquals("line1\nline2\t\"q\"\\", node.path("msg").asText());
    }

    /** 中文字符正确还原。 */
    @Test
    void readsUnicodeValues() {
        JsonNode node = JsonReaders.parse("{\"msg\":\"余额不足\"}");

        assertEquals("余额不足", node.path("msg").asText());
    }

    /** 数字超出 int 范围时读 int 返回默认值，读 long 正常。 */
    @Test
    void intOverflowFallsBackToDefault() {
        JsonNode node = JsonReaders.parse("{\"big\":9007199254740993}");

        assertEquals(0, node.path("big").asInt());
        assertEquals(9007199254740993L, node.path("big").asLong());
    }

    /**
     * 只读 JSON 树不提供对象序列化：没有接收任意对象的方法。
     *
     * <p>{@code toJson()} 只把已解析的子树还原为文本，不接收任意对象，
     * 因此不构成「序列化任意对象」的能力。</p>
     */
    @Test
    void jsonNodeHasNoObjectSerializationApi() {
        for (java.lang.reflect.Method method : JsonNode.class.getMethods()) {
            if (method.getParameterCount() == 0) {
                continue;
            }
            assertFalse(method.getName().equals("toJson"),
                    "只读 JSON 树不应提供接收对象的序列化方法: " + method.getName());
            assertFalse(method.getName().equals("writeValueAsString"),
                    "只读 JSON 树不应提供序列化方法: " + method.getName());
        }
    }

    /** toJson 把子树还原为 JSON 文本。 */
    @Test
    void toJsonRestoresSubtreeText() {
        JsonNode node = JsonReaders.parse("{\"code\":\"0\",\"data\":{\"orderNo\":\"X1\"},\"list\":[1,2]}");

        assertEquals("{\"orderNo\":\"X1\"}", node.path("data").toJson());
        assertEquals("[1,2]", node.path("list").toJson());
        assertEquals("\"0\"", node.path("code").toJson());
        assertNull(node.path("absent").toJson());
    }
}
