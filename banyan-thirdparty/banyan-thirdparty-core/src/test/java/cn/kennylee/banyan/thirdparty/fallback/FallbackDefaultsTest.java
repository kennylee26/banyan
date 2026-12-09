package cn.kennylee.banyan.thirdparty.fallback;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 降级默认行为测试：应用级开关、默认可降级类别、失败上下文细分。
 *
 * @author kennylee
 * @since 0.1.0
 */
class FallbackDefaultsTest {

    /** 应用级降级开关默认关闭。 */
    @Test
    void applicationFallbackDisabledByDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "app-level")
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 开关关闭时应用级不生效。 */
    @Test
    void applicationFallbackDoesNotApplyWhenDisabled() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "app-level")
                .applicationFallbackEnabled(false)
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 开关关闭不影响客户端级降级。 */
    @Test
    void applicationSwitchOffDoesNotAffectClientLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "app-level")
                .applicationFallbackEnabled(false)
                .fallback(ctx -> "client-level")
                .build();

        // when
        assertEquals("client-level",
                client.execute(HttpRequestSpec.get("/orders"), String.class).getData());
    }

    /** 开关关闭不影响接口级降级。 */
    @Test
    void applicationSwitchOffDoesNotAffectCallLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "app-level")
                .applicationFallbackEnabled(false)
                .build();

        // when
        assertEquals("call-level", client.execute(
                HttpRequestSpec.get("/orders").fallback(ctx -> "call-level"), String.class).getData());
    }

    /** 默认可降级类别只有服务器类。 */
    @Test
    void defaultDegradableCategoriesAreServerSideOnly() {
        // given
        Set<FailureCategory> defaults = Fallbacks.defaultCategories();

        // then
        assertEquals(5, defaults.size());
        assertTrue(defaults.contains(FailureCategory.TRANSPORT));
        assertTrue(defaults.contains(FailureCategory.TIMEOUT));
        assertTrue(defaults.contains(FailureCategory.HTTP_STATUS));
        assertTrue(defaults.contains(FailureCategory.UNPARSEABLE));
        assertTrue(defaults.contains(FailureCategory.ASSEMBLY));
    }

    /** 连接失败默认可降级。 */
    @Test
    void transportFailureIsDegradableByDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.ConnectException("refused"));

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(Fallbacks.on(Fallbacks.defaultCategories(), ctx -> "degraded"))
                .build();

        // when
        assertEquals("degraded",
                client.execute(HttpRequestSpec.get("/orders"), String.class).getData());
    }

    /** 读取超时默认可降级。 */
    @Test
    void timeoutIsDegradableByDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"));

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(Fallbacks.on(Fallbacks.defaultCategories(), ctx -> "degraded"))
                .build();

        // when
        assertEquals("degraded",
                client.execute(HttpRequestSpec.get("/orders"), String.class).getData());
    }

    /** HTTP 状态码异常默认可降级。 */
    @Test
    void httpStatusIsDegradableByDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(Fallbacks.on(Fallbacks.defaultCategories(), ctx -> "degraded"))
                .build();

        // when
        assertEquals("degraded",
                client.execute(HttpRequestSpec.get("/orders"), String.class).getData());
    }

    /** 响应无法解析默认可降级。 */
    @Test
    void unparseableIsDegradableByDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(200, Map.of(), "<html/>");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(Fallbacks.on(Fallbacks.defaultCategories(), ctx -> "degraded"))
                .build();

        // when
        assertEquals("degraded", client.execute(
                HttpRequestSpec.get("/orders"), Object.class).getData());
    }

    /** 业务失败默认不降级。 */
    @Test
    void businessFailureIsNotDegradableByDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"1001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .fallback(Fallbacks.on(Fallbacks.defaultCategories(), ctx -> "degraded"))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 显式把业务失败加入可降级类别后生效。 */
    @Test
    void businessFailureDegradesWhenExplicitlyAllowed() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"1001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .fallback(Fallbacks.on(Set.of(FailureCategory.BUSINESS), ctx -> "degraded"))
                .build();

        // when
        assertEquals("degraded",
                client.execute(HttpRequestSpec.get("/orders"), String.class).getData());
    }

    /** 鉴权失效默认不降级。 */
    @Test
    void authFailureIsNotDegradableByDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"400001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? cn.kennylee.banyan.thirdparty.failure.Failure.of(
                                FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(cn.kennylee.banyan.thirdparty.retry.RetrySettings.defaults()
                        .maxAuthRetries(0))
                .fallback(Fallbacks.on(Fallbacks.defaultCategories(), ctx -> "degraded"))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 限流默认不降级。 */
    @Test
    void rateLimitedIsNotDegradableByDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"25801\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> "25801".equals(response.json().path("code").asText())
                        ? cn.kennylee.banyan.thirdparty.failure.Failure.of(
                                FailureCategory.RATE_LIMITED, "25801", "限流") : null)
                .fallback(Fallbacks.on(Fallbacks.defaultCategories(), ctx -> "degraded"))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 降级只在重试用尽后执行：重试成功时不降级。 */
    @Test
    void fallbackOnlyAfterRetriesExhausted() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(cn.kennylee.banyan.thirdparty.retry.RetrySettings.defaults()
                        .maxAttempts(2))
                .fallback(ctx -> "degraded")
                .build();

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, transport.callCount());
        org.junit.jupiter.api.Assertions.assertFalse(result.isDegraded());
        assertEquals("{\"code\":\"0\"}", result.getData());
    }

    /** 重试用尽后才降级。 */
    @Test
    void fallbackAppliesAfterAllRetriesFail() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .failWith(new java.net.http.HttpTimeoutException("timeout"));

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(cn.kennylee.banyan.thirdparty.retry.RetrySettings.defaults()
                        .maxAttempts(2))
                .fallback(ctx -> "degraded")
                .build();

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, transport.callCount());
        assertTrue(result.isDegraded());
        assertEquals("degraded", result.getData());
    }

    /** 降级值工厂：固定值。 */
    @Test
    void valueFactoryReturnsFixedValue() {
        // given
        Fallback fallback = Fallbacks.value("fixed");

        // then
        assertEquals("fixed", fallback.fallback(context()));
    }

    /** 降级值工厂：按上下文给值。 */
    @Test
    void supplyFactoryUsesContext() {
        // given
        Fallback fallback = Fallbacks.supply(ctx -> "for-" + ctx.getClientName());

        // then
        assertEquals("for-mixue", fallback.fallback(context()));
    }

    /** 降级值工厂：不降级。 */
    @Test
    void noneFactoryReturnsNull() {
        // when
        org.junit.jupiter.api.Assertions.assertNull(Fallbacks.none().fallback(context()));
    }

    /** 降级值工厂：按类别过滤。 */
    @Test
    void onFactoryFiltersByCategory() {
        // given
        Fallback fallback = Fallbacks.on(Set.of(FailureCategory.TIMEOUT), ctx -> "degraded");

        // then
        assertEquals("degraded", fallback.fallback(contextWith(FailureCategory.TIMEOUT)));
        org.junit.jupiter.api.Assertions.assertNull(
                fallback.fallback(contextWith(FailureCategory.HTTP_STATUS)));
    }

    private static FailureContext context() {
        return contextWith(FailureCategory.TIMEOUT);
    }

    private static FailureContext contextWith(FailureCategory category) {
        return new FailureContext("mixue", HttpRequestSpec.get("/orders"), String.class,
                cn.kennylee.banyan.thirdparty.failure.Failure.of(category), null);
    }
}
