package cn.kennylee.banyan.thirdparty.fallback;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 降级失败上下文测试：降级策略能拿到客户端名、请求描述、目标类型、失败分类与快照。
 *
 * @author kennylee
 * @since 0.1.0
 */
class FallbackContextTest {

    /** 降级策略拿到完整的失败上下文。 */
    @Test
    void fallbackSeesFullFailureContext() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");
        AtomicReference<FailureContext> seen = new AtomicReference<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> {
                    seen.set(ctx);
                    return "degraded";
                })
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").query("page", 1), String.class);

        // then
        FailureContext context = seen.get();
        assertNotNull(context);
        assertEquals("mixue", context.getClientName());
        assertEquals("/orders", context.getSpec().path());
        assertEquals(String.class, context.getTargetType());
        assertEquals(FailureCategory.HTTP_STATUS, context.getFailure().getCategory());
        assertNotNull(context.getSnapshot());
        assertEquals(500, context.getSnapshot().getStatus());
    }

    /** 降级策略可按接口（路径）决定是否降级。 */
    @Test
    void fallbackDecidesByPath() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, Map.of(), "boom")
                .respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "/orders".equals(ctx.getSpec().path()) ? "degraded" : null)
                .build();

        // when
        assertEquals("degraded",
                client.execute(HttpRequestSpec.get("/orders"), String.class).getData());
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/users"), String.class));
    }

    /** 降级策略可按失败类别决定是否降级。 */
    @Test
    void fallbackDecidesByCategory() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, Map.of(), "boom")
                .failWith(new java.net.http.HttpTimeoutException("timeout"));

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> ctx.getFailure().getCategory() == FailureCategory.TIMEOUT
                        ? "degraded" : null)
                .build();

        // when
        // HTTP 500：不降级
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/a"), String.class));
        // 读取超时：降级
        assertEquals("degraded",
                client.execute(HttpRequestSpec.get("/b"), String.class).getData());
    }

    /** 降级策略可按目标返回类型决定降级值。 */
    @Test
    void fallbackDecidesByTargetType() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, Map.of(), "boom")
                .respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> String.class.equals(ctx.getTargetType()) ? "text" : null)
                .build();

        // when
        assertEquals("text", client.execute(HttpRequestSpec.get("/a"), String.class).getData());
        assertThrows(ThirdPartyException.class,
                () -> client.executeForText(HttpRequestSpec.get("/b")));
    }

    /** 降级策略可读快照里的尝试次数与响应体。 */
    @Test
    void fallbackSeesSnapshotAttemptsAndBody() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .respond(500, Map.of(), "boom");
        AtomicReference<FailureContext> seen = new AtomicReference<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(cn.kennylee.banyan.thirdparty.retry.RetrySettings.defaults()
                        .maxAttempts(2))
                .fallback(ctx -> {
                    seen.set(ctx);
                    return "degraded";
                })
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, seen.get().getSnapshot().getAttempts());
        assertEquals(2, seen.get().getSnapshot().getAttemptRecords().size());
        assertEquals("boom", seen.get().getSnapshot().getResponseBody());
    }

    /** 降级策略决定不降级（返回 null）时继续抛原始异常。 */
    @Test
    void fallbackReturningNullContinuesThrow() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> null)
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(FailureCategory.HTTP_STATUS, exception.getFailure().getCategory());
    }

    /** 降级策略拿到的请求描述是本次调用的那个实例。 */
    @Test
    void fallbackSeesSameSpecInstance() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");
        AtomicReference<FailureContext> seen = new AtomicReference<>();
        HttpRequestSpec spec = HttpRequestSpec.get("/orders");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> {
                    seen.set(ctx);
                    return "degraded";
                })
                .build();

        // when
        client.execute(spec, String.class);

        // then
        assertSame(spec, seen.get().getSpec());
    }

    /** 降级策略拿到的失败对象与抛出的原始异常是同一个。 */
    @Test
    void fallbackSeesSameFailureAsThrown() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, Map.of(), "boom")
                .respond(500, Map.of(), "boom");
        AtomicReference<FailureContext> seen = new AtomicReference<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> {
                    seen.set(ctx);
                    return null;
                })
                .build();

        // when
        // 第一次：降级策略返回 null → 抛异常
        ThirdPartyException thrown = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/a"), String.class));

        // then
        assertSame(thrown.getFailure(), seen.get().getFailure());
        assertTrue(thrown.getFailure().isServerSide());
    }

    /** 上下文里的目标类型随调用形态变化。 */
    @Test
    void targetTypeFollowsCallShape() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(500, Map.of(), "boom")
                .respond(500, Map.of(), "boom")
                .respond(500, Map.of(), "boom");
        java.util.List<Class<?>> types = new java.util.ArrayList<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> {
                    types.add(ctx.getTargetType());
                    return null;
                })
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/a"), String.class));
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/b"), Integer.class));
        assertThrows(ThirdPartyException.class, () -> client.execute(HttpRequestSpec.get("/c")));

        // then
        assertEquals(String.class, types.get(0));
        assertEquals(Integer.class, types.get(1));
        // 无返回体的调用没有目标类型
        org.junit.jupiter.api.Assertions.assertNull(types.get(2));
    }
}
