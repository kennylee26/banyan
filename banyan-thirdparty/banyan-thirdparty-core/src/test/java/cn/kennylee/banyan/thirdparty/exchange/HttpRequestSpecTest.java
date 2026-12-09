package cn.kennylee.banyan.thirdparty.exchange;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 业务侧请求描述测试：不可变性与各项设置能力。
 *
 * @author kennylee
 * @since 0.1.0
 */
class HttpRequestSpecTest {

    /** 每个设置方法返回新实例，原实例不变。 */
    @Test
    void eachSettingReturnsNewInstanceAndLeavesOriginalUntouched() {
        // given
        HttpRequestSpec base = HttpRequestSpec.post("/orders");

        // when
        HttpRequestSpec withQuery = base.query("page", 1);
        HttpRequestSpec withHeader = base.header("X-Tenant", "t1");

        // then
        assertNotSame(base, withQuery);
        assertNotSame(base, withHeader);
        assertTrue(base.queryParams().isEmpty());
        assertTrue(base.headers().isEmpty());
        assertEquals(Map.of("page", 1), withQuery.queryParams());
        assertTrue(withQuery.headers().isEmpty());
    }

    /** 同一实例被用于两次调用时互不影响。 */
    @Test
    void reusingSameSpecDoesNotLeakBetweenCalls() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.post("/orders").query("page", 1);

        // when
        MutableRequest first = spec.toMutableRequest("https://api.example.com");
        first.query("sign", "abc");
        MutableRequest second = spec.toMutableRequest("https://api.example.com");

        // then
        assertEquals(Map.of("page", 1), second.queryParams());
        assertFalse(second.queryParams().containsKey("sign"));
    }

    /** 支持 GET / POST / PUT / DELETE 四种方法。 */
    @Test
    void supportsFourHttpMethods() {
        // when
        assertEquals("GET", HttpRequestSpec.get("/a").method());
        assertEquals("POST", HttpRequestSpec.post("/a").method());
        assertEquals("PUT", HttpRequestSpec.put("/a").method());
        assertEquals("DELETE", HttpRequestSpec.delete("/a").method());
    }

    /** 相对路径与基础地址拼接。 */
    @Test
    void relativePathJoinsBaseUrl() {
        // given
        MutableRequest request = HttpRequestSpec.get("/orders/1").toMutableRequest("https://api.example.com");

        // when
        assertEquals("https://api.example.com/orders/1", request.baseUri().toString());
    }

    /** 基础地址结尾的斜杠不产生双斜杠。 */
    @Test
    void trailingSlashOnBaseUrlDoesNotDoubleSlash() {
        // given
        MutableRequest request = HttpRequestSpec.get("/orders").toMutableRequest("https://api.example.com/");

        // when
        assertEquals("https://api.example.com/orders", request.baseUri().toString());
    }

    /** 路径以 http 开头时忽略基础地址。 */
    @Test
    void absolutePathIgnoresBaseUrl() {
        // given
        MutableRequest request = HttpRequestSpec.post("https://auth.example.com/token")
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals("https://auth.example.com/token", request.baseUri().toString());
    }

    /** 绝对地址工厂方法忽略基础地址。 */
    @Test
    void absoluteFactoryIgnoresBaseUrl() {
        // given
        MutableRequest request = HttpRequestSpec.absolute("http://auth.example.com/token")
                .toMutableRequest("https://api.example.com");

        // when
        assertEquals("http://auth.example.com/token", request.baseUri().toString());
    }

    /** 查询参数保留插入顺序。 */
    @Test
    void queryParamsKeepInsertionOrder() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.get("/a").query("b", 1).query("a", 2).query("c", 3);

        // when
        assertEquals(List.of("b", "a", "c"), List.copyOf(spec.queryParams().keySet()));
    }

    /** 同名查询参数后者覆盖前者，不出现重复键。 */
    @Test
    void duplicateQueryNameIsOverwritten() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.get("/a").query("k", 1).query("k", 2);

        // when
        assertEquals(Map.of("k", 2), spec.queryParams());
        assertEquals(1, spec.queryParams().size());
    }

    /** 值为 null 的查询参数被忽略。 */
    @Test
    void nullQueryValueIsIgnored() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.get("/a").query("k", null).query("j", 1);

        // when
        assertFalse(spec.queryParams().containsKey("k"));
        assertEquals(Map.of("j", 1), spec.queryParams());
    }

    /** 查询参数值不预编码。 */
    @Test
    void queryValuesAreNotPreEncoded() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.get("/a").query("name", "中 文");

        // when
        assertEquals("中 文", spec.queryParams().get("name"));
    }

    /** 请求头为多值，同名追加。 */
    @Test
    void headersAreMultiValued() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.get("/a").header("X-Tag", "a").header("X-Tag", "b");

        // when
        assertEquals(List.of("a", "b"), spec.headers().get("X-Tag"));
    }

    /** 请求头键的大小写按首次设置保留。 */
    @Test
    void headerNameCaseKeepsFirstSpelling() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.get("/a").header("Content-Type", "text/plain")
                .header("content-type", "application/json");

        // when
        assertTrue(spec.headers().containsKey("Content-Type"));
        assertFalse(spec.headers().containsKey("content-type"));
        assertEquals(List.of("text/plain", "application/json"), spec.headers().get("Content-Type"));
    }

    /** JSON 对象请求体。 */
    @Test
    void jsonBodyKeepsObject() {
        // given
        Map<String, Object> body = Map.of("orderNo", "X1");

        HttpRequestSpec spec = HttpRequestSpec.post("/a").body(body);

        // when
        assertEquals(BodyForm.JSON, spec.bodyForm());
        assertEquals(body, spec.bodyValue());
    }

    /** 原始文本请求体可指定内容类型。 */
    @Test
    void textBodyKeepsTextAndContentType() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.post("/a").bodyText("<xml/>", "application/xml");

        // when
        assertEquals(BodyForm.TEXT, spec.bodyForm());
        assertEquals("<xml/>", spec.bodyValue());
        assertEquals("application/xml", spec.contentType());
    }

    /** 表单请求体按键值对保存。 */
    @Test
    void formBodyKeepsKeyValuePairs() {
        // given
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("grant_type", "client_credentials");
        form.put("scope", "app");

        HttpRequestSpec spec = HttpRequestSpec.post("/a").form(form);

        // when
        assertEquals(BodyForm.FORM, spec.bodyForm());
        assertEquals(form, spec.bodyValue());
    }

    /** 无请求体时形态为 NONE。 */
    @Test
    void noBodyMeansNoneForm() {
        // when
        assertEquals(BodyForm.NONE, HttpRequestSpec.get("/a").bodyForm());
        assertNull(HttpRequestSpec.get("/a").bodyValue());
    }

    /** 跳过鉴权标记。 */
    @Test
    void skipAuthFlag() {
        // when
        assertFalse(HttpRequestSpec.get("/a").isSkipAuth());
        assertTrue(HttpRequestSpec.get("/a").skipAuth().isSkipAuth());
    }

    /** 单次覆盖读取超时。 */
    @Test
    void readTimeoutOverride() {
        // when
        assertNull(HttpRequestSpec.get("/a").getReadTimeoutOverride());
        assertEquals(Duration.ofSeconds(5),
                HttpRequestSpec.get("/a").timeout(Duration.ofSeconds(5)).getReadTimeoutOverride());
    }

    /** 单次覆盖重试次数。 */
    @Test
    void maxAttemptsOverride() {
        // when
        assertNull(HttpRequestSpec.get("/a").getMaxAttemptsOverride());
        assertEquals(3, HttpRequestSpec.get("/a").maxAttempts(3).getMaxAttemptsOverride());
    }

    /** 单次覆盖日志坐标。 */
    @Test
    void logCoordinateOverride() {
        // when
        assertNull(HttpRequestSpec.get("/a").getLogCoordinateOverride());
        assertEquals("[WYM-3-X-1]",
                HttpRequestSpec.get("/a").logCoordinate("[WYM-3-X-1]").getLogCoordinateOverride());
    }

    /** 接口级降级与显式禁用降级。 */
    @Test
    void fallbackOverrideAndExplicitDisable() {
        // given
        HttpRequestSpec plain = HttpRequestSpec.get("/a");

        // when
        assertNull(plain.getFallbackOverride());
        assertFalse(plain.isFallbackDisabled());

        HttpRequestSpec withFallback = plain.fallback(ctx -> "degraded");
        assertNotNull(withFallback.getFallbackOverride());
        assertFalse(withFallback.isFallbackDisabled());

        HttpRequestSpec disabled = plain.noFallback();
        assertTrue(disabled.isFallbackDisabled());
    }

    /** 方法与路径为必填。 */
    @Test
    void methodAndPathAreRequired() {
        // when
        assertThrows(NullPointerException.class, () -> HttpRequestSpec.get(null));
        assertThrows(NullPointerException.class, () -> HttpRequestSpec.post(null));
    }

    /** 查询参数名与请求头名不能为空。 */
    @Test
    void queryAndHeaderNamesAreRequired() {
        // when
        assertThrows(NullPointerException.class, () -> HttpRequestSpec.get("/a").query(null, 1));
        assertThrows(NullPointerException.class, () -> HttpRequestSpec.get("/a").header(null, "v"));
    }

    /** 请求描述对外暴露的集合不可修改。 */
    @Test
    void exposedCollectionsAreUnmodifiable() {
        // given
        HttpRequestSpec spec = HttpRequestSpec.get("/a").query("k", 1).header("H", "v");

        // when
        assertThrows(UnsupportedOperationException.class, () -> spec.queryParams().put("x", 1));
        assertThrows(UnsupportedOperationException.class, () -> spec.headers().put("X", List.of("v")));
        assertThrows(UnsupportedOperationException.class, () -> spec.headers().get("H").add("x"));
    }
}
