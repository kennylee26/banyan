package cn.kennylee.banyan.thirdparty.exchange;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 请求体形态与内容类型默认值测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RequestBodyTest {

    /** JSON 形态的默认内容类型为 application/json 且字符集 UTF-8。 */
    @Test
    void jsonBodyDefaultsToApplicationJson() {
        // given
        MutableRequest request = HttpRequestSpec.post("/a").body(Map.of("k", "v"))
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals("application/json;charset=UTF-8", ContentTypes.forBody(request, null));
    }

    /** 第三方可覆盖 JSON 请求体的内容类型。 */
    @Test
    void jsonContentTypeCanBeOverriddenPerClient() {
        // given
        MutableRequest request = HttpRequestSpec.post("/a").body(Map.of("k", "v"))
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals("application/json;charset=utf-8",
                ContentTypes.forBody(request, "application/json;charset=utf-8"));
    }

    /** 显式指定的内容类型优先于客户端默认值。 */
    @Test
    void explicitContentTypeWinsOverClientDefault() {
        // given
        MutableRequest request = HttpRequestSpec.post("/a").bodyText("<xml/>", "application/xml")
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals("application/xml", ContentTypes.forBody(request, "application/json"));
    }

    /** 表单形态的默认内容类型为 x-www-form-urlencoded。 */
    @Test
    void formBodyDefaultsToUrlEncoded() {
        // given
        MutableRequest request = HttpRequestSpec.post("/a").form(Map.of("k", "v"))
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals("application/x-www-form-urlencoded;charset=UTF-8", ContentTypes.forBody(request, null));
    }

    /** 原始文本形态未指定内容类型时为 text/plain。 */
    @Test
    void textBodyDefaultsToTextPlain() {
        // given
        MutableRequest request = HttpRequestSpec.post("/a").bodyText("hello", null)
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals("text/plain;charset=UTF-8", ContentTypes.forBody(request, null));
    }

    /** 无请求体时不带内容类型。 */
    @Test
    void noBodyHasNoContentType() {
        // given
        MutableRequest request = HttpRequestSpec.get("/a").toMutableRequest("https://api.example.com");

        // when
        assertNull(ContentTypes.forBody(request, null));
    }

    /** 表单键值对按键的插入顺序输出。 */
    @Test
    void formKeepsInsertionOrder() {
        // given
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("grant_type", "client_credentials");
        form.put("scope", "app");
        form.put("client_id", "id");

        // when
        String encoded = ContentTypes.encodeForm(form);

        // then
        assertEquals("grant_type=client_credentials&scope=app&client_id=id", encoded);
    }

    /** 表单中的 null 值被忽略。 */
    @Test
    void formSkipsNullValues() {
        // given
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("a", "1");
        form.put("b", null);
        form.put("c", "3");

        // when
        assertEquals("a=1&c=3", ContentTypes.encodeForm(form));
    }

    /** 表单值按 UTF-8 编码。 */
    @Test
    void formEncodesValues() {
        // given
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("name", "中 文");
        form.put("sym", "a&b=c");

        // when
        assertEquals("name=%E4%B8%AD+%E6%96%87&sym=a%26b%3Dc", ContentTypes.encodeForm(form));
    }

    /** 表单的非字符串值按字符串输出。 */
    @Test
    void formConvertsNonStringValues() {
        // given
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("page", 1);
        form.put("enabled", true);

        // when
        assertEquals("page=1&enabled=true", ContentTypes.encodeForm(form));
    }

    /** 空表单输出空串。 */
    @Test
    void emptyFormEncodesToEmptyString() {
        // when
        assertEquals("", ContentTypes.encodeForm(Map.of()));
        assertEquals("", ContentTypes.encodeForm(null));
    }

    /** 表单键也参与编码；空格按 x-www-form-urlencoded 规范编码为加号。 */
    @Test
    void formEncodesKeys() {
        // when
        assertEquals("a+b=1", ContentTypes.encodeForm(Map.of("a b", "1")));
    }

    /** Map 作为请求体时键不被命名策略转换。 */
    @Test
    void mapKeysAreNotRenamed() {
        // given
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userName", "kenny");
        body.put("order_no", "X1");

        MutableRequest request = HttpRequestSpec.post("/a").body(body)
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals(BodyForm.JSON, request.bodyForm());
        assertEquals(body, request.bodyValue());
        assertTrue(request.bodyValue() instanceof Map);
    }

    /** 原始文本形态的内容不被序列化。 */
    @Test
    void textBodyIsKeptVerbatim() {
        // given
        String xml = "<request><orderNo>X1</orderNo></request>";

        MutableRequest request = HttpRequestSpec.post("/a").bodyText(xml, "application/xml")
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals(BodyForm.TEXT, request.bodyForm());
        assertEquals(xml, request.bodyValue());
    }

    /** 原始文本形态不经过 JSON 约定。 */
    @Test
    void textBodyIsNotAffectedByJsonConventions() {
        // given
        String text = "{\"userName\":\"kenny\"}";

        MutableRequest request = HttpRequestSpec.post("/a").bodyText(text, "application/json")
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals(text, request.bodyValue());
        assertEquals(BodyForm.TEXT, request.bodyForm());
    }

    /** bean 作为 JSON 请求体时保持对象本身，由编解码序列化。 */
    @Test
    void beanBodyKeepsObject() {
        // given
        OrderDto order = new OrderDto("X1", 3);

        MutableRequest request = HttpRequestSpec.post("/a").body(order)
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals(BodyForm.JSON, request.bodyForm());
        assertEquals(order, request.bodyValue());
    }

    /** List 作为 JSON 请求体时保持列表本身。 */
    @Test
    void listBodyKeepsList() {
        // given
        List<OrderDto> orders = List.of(new OrderDto("X1", 1), new OrderDto("X2", 2));

        MutableRequest request = HttpRequestSpec.post("/a").body(orders)
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals(BodyForm.JSON, request.bodyForm());
        assertEquals(orders, request.bodyValue());
    }

    /** 不提供 multipart。 */
    @Test
    void multipartIsNotProvided() {
        // when
        for (java.lang.reflect.Method method : ContentTypes.class.getMethods()) {
            assertFalse(method.getName().toLowerCase().contains("multipart"),
                    "不提供 multipart 能力: " + method.getName());
        }
    }

    /** 表单形态的值在请求描述中已忽略 null。 */
    @Test
    void formInSpecAlreadyDropsNulls() {
        // given
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("a", "1");
        form.put("b", null);

        HttpRequestSpec spec = HttpRequestSpec.post("/a").form(form);

        // when
        assertFalse(((Map<?, ?>) spec.bodyValue()).containsKey("b"));
    }

    /** 测试用的请求体 bean。 */
    static final class OrderDto {

        private final String orderNo;

        private final int quantity;

        OrderDto(String orderNo, int quantity) {
            this.orderNo = orderNo;
            this.quantity = quantity;
        }

        String getOrderNo() {
            return orderNo;
        }

        int getQuantity() {
            return quantity;
        }
    }
}
