package cn.kennylee.banyan.thirdparty.fallback;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 降级三层查找顺序测试：接口级 &gt; 客户端级 &gt; 应用级，高优先级整体覆盖低优先级。
 *
 * @author kennylee
 * @since 0.1.0
 */
class FallbackLayersTest {

    /** 三层都不配时直接抛异常。 */
    @Test
    void noFallbackConfiguredThrows() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 只配接口级：只有该次调用降级。 */
    @Test
    void onlyCallLevelFallbackApplies() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom")
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        // when
        // 带降级的调用
        var degraded = client.execute(
                HttpRequestSpec.get("/orders").fallback(ctx -> "degraded"), String.class);

        // then
        assertTrue(degraded.isDegraded());
        assertEquals("degraded", degraded.getData());

        // 不带降级的调用仍抛异常
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 只配客户端级：该第三方的全部接口都降级。 */
    @Test
    void onlyClientLevelFallbackAppliesToAllCalls() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom")
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "client-level")
                .build();

        // when
        assertEquals("client-level",
                client.execute(HttpRequestSpec.get("/a"), String.class).getData());
        assertEquals("client-level",
                client.execute(HttpRequestSpec.get("/b"), String.class).getData());
    }

    /** 接口级覆盖客户端级：接口级只对读取超时降级时，客户端级的全类别降级不生效。 */
    @Test
    void callLevelOverridesClientLevelWithoutStacking() {
        // given
        // HTTP 500：客户端级会降级，接口级只对读取超时降级 → 不降级
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "client-level")
                .build();

        Fallback timeoutOnly = Fallbacks.on(
                java.util.Set.of(FailureCategory.TIMEOUT),
                ctx -> "call-level");

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders").fallback(timeoutOnly), String.class));
    }

    /** 接口级覆盖客户端级：接口级对读取超时时降级，用接口级的值。 */
    @Test
    void callLevelValueWinsOverClientLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"));

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "client-level")
                .build();

        // when
        var result = client.execute(
                HttpRequestSpec.get("/orders").fallback(ctx -> "call-level"), String.class);

        // then
        assertEquals("call-level", result.getData());
        assertTrue(result.isDegraded());
    }

    /** 显式禁用降级不回落到客户端级。 */
    @Test
    void explicitDisableDoesNotFallBackToClientLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "client-level")
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders").noFallback(), String.class));
    }

    /** 显式禁用降级不回落到应用级。 */
    @Test
    void explicitDisableDoesNotFallBackToApplicationLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "app-level")
                .applicationFallbackEnabled(true)
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders").noFallback(), String.class));
    }

    /** 客户端级覆盖应用级。 */
    @Test
    void clientLevelOverridesApplicationLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "app-level")
                .applicationFallbackEnabled(true)
                .fallback(ctx -> "client-level")
                .build();

        // when
        var result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals("client-level", result.getData());
    }

    /** 接口级覆盖应用级。 */
    @Test
    void callLevelOverridesApplicationLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "app-level")
                .applicationFallbackEnabled(true)
                .build();

        // when
        var result = client.execute(
                HttpRequestSpec.get("/orders").fallback(ctx -> "call-level"), String.class);

        // then
        assertEquals("call-level", result.getData());
    }

    /** 只配应用级：满足条件时按应用级降级。 */
    @Test
    void onlyApplicationLevelFallbackApplies() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "app-level")
                .applicationFallbackEnabled(true)
                .build();

        // when
        var result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals("app-level", result.getData());
        assertTrue(result.isDegraded());
    }

    /** 应用级降级 bean 可按客户端名分派。 */
    @Test
    void applicationFallbackCanDispatchByClientName() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> "mixue".equals(ctx.getClientName())
                        ? "for-mixue" : null)
                .applicationFallbackEnabled(true)
                .build();

        // when
        assertEquals("for-mixue",
                client.execute(HttpRequestSpec.get("/orders"), String.class).getData());
    }

    /** 应用级降级 bean 按客户端名分派：分派不到时继续抛原始异常。 */
    @Test
    void applicationFallbackReturnsNullContinuesThrow() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, java.util.Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .applicationFallback(ctx -> null)
                .applicationFallbackEnabled(true)
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 降级不影响成功路径。 */
    @Test
    void fallbackDoesNotAffectSuccessPath() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "degraded")
                .build();

        // when
        var result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertFalse(result.isDegraded());
        assertEquals("{\"code\":\"0\"}", result.getData());
    }
}
