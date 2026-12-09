package cn.kennylee.banyan.thirdparty.fallback;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 降级结果与类型校验测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class FallbackResultTest {

    /** 降级结果标记已降级、业务数据为降级值、保留原始失败与快照。 */
    @Test
    void degradedResultKeepsFailureAndSnapshot() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "degraded")
                .build();

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(result.isDegraded());
        assertEquals("degraded", result.getData());
        assertNotNull(result.getFailure());
        assertEquals(FailureCategory.HTTP_STATUS, result.getFailure().getCategory());
        assertNotNull(result.getSnapshot());
        assertEquals(500, result.getSnapshot().getStatus());
        assertEquals("boom", result.getSnapshot().getResponseBody());
        assertTrue(result.getSnapshot().isDegraded());
    }

    /** 降级结果的快照记最后一次尝试。 */
    @Test
    void degradedSnapshotHoldsLastAttempt() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .respond(500, Map.of(), "boom");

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
        assertEquals(2, result.getSnapshot().getAttempts());
        assertEquals(500, result.getSnapshot().getStatus());
        assertEquals(2, result.getSnapshot().getAttemptRecords().size());
    }

    /** 降级值类型相符时返回降级值。 */
    @Test
    void matchingTypeReturnsFallbackValue() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> List.of())
                .build();

        // when
        ExchangeResult<List<String>> result = client.execute(
                HttpRequestSpec.get("/orders"),
                new cn.kennylee.banyan.thirdparty.json.TypeReference<List<String>>() {
                });

        // then
        assertTrue(result.isDegraded());
        assertEquals(List.of(), result.getData());
    }

    /** 降级值类型不符时抛异常，说明是降级配置错误。 */
    @Test
    void mismatchedTypeThrows() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> 42)
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        // 断言错误码而非文案：文案随运行环境语言变化
        assertEquals(FailureCategory.CUSTOM, exception.getFailure().getCategory());
        assertEquals(ErrorCode.THIRDPARTY_FALLBACK_TYPE_MISMATCH, exception.getErrorCode());
        assertEquals("FALLBACK_TYPE_MISMATCH", exception.getFailure().getCustomTag());
    }

    /** 类型不符的异常保留原始失败信息。 */
    @Test
    void mismatchedTypeExceptionKeepsOriginalFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> 42)
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertNotNull(exception.getSnapshot());
        assertEquals(500, exception.getSnapshot().getStatus());
    }

    /** 不做静默类型转换：数字不转成字符串。 */
    @Test
    void noSilentTypeConversion() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> 42)
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 接口级降级声明目标类型后按该类型校验。 */
    @Test
    void typedFallbackValidatesByDeclaredType() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        Fallback typed = Fallbacks.typed(String.class, "typed-value");

        // when
        ExchangeResult<String> result = client.execute(
                HttpRequestSpec.get("/orders").fallback(typed), String.class);

        // then
        assertEquals("typed-value", result.getData());
    }

    /** 接口级降级声明的类型与实际目标类型不符时抛异常。 */
    @Test
    void typedFallbackWithWrongDeclaredTypeThrows() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        Fallback typed = Fallbacks.typed(Integer.class, 42);

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders").fallback(typed), String.class));
    }

    /** 降级策略抛异常时继续抛原始失败。 */
    @Test
    void fallbackThrowingKeepsOriginalFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> {
                    throw new IllegalStateException("降级失败");
                })
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        // 抛的是原始失败，不是降级阶段的异常；降级异常作为被抑制的异常挂在异常链上
        assertEquals(FailureCategory.HTTP_STATUS, exception.getFailure().getCategory());
        assertTrue(exception.getSuppressed().length > 0);
        assertTrue(exception.getSuppressed()[0] instanceof IllegalStateException);
    }

    /** 降级返回空时继续抛原始失败。 */
    @Test
    void fallbackReturningNullKeepsOriginalFailure() {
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

    /** 无返回体的调用：降级策略返回空时继续抛原始失败（不管有没有目标返回类型）。 */
    @Test
    void voidCallWithNullFallbackKeepsOriginalFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> null)
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.delete("/orders/1")));

        // then
        assertEquals(FailureCategory.HTTP_STATUS, exception.getFailure().getCategory());
    }

    /** 无返回体的调用：降级策略给出非空值时降级成功。 */
    @Test
    void voidCallWithNonNullFallbackDegrades() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "ignored")
                .build();

        // when
        ExchangeResult<Void> result = client.execute(HttpRequestSpec.delete("/orders/1"));

        // then
        assertTrue(result.isDegraded());
        org.junit.jupiter.api.Assertions.assertNull(result.getData());
    }

    /** 文本形态：降级策略返回空时继续抛原始失败。 */
    @Test
    void textCallWithNullFallbackKeepsOriginalFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> null)
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.executeForText(HttpRequestSpec.get("/orders")));
    }

    /** 二进制形态：降级策略返回空时继续抛原始失败。 */
    @Test
    void bytesCallWithNullFallbackKeepsOriginalFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> null)
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.executeForBytes(HttpRequestSpec.get("/orders")));
    }

    /** 降级结果的 toString 不含报文。 */
    @Test
    void degradedResultToStringExcludesPayload() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "secret-body");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .fallback(ctx -> "degraded")
                .build();

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(result.toString().contains("degraded=true"));
        org.junit.jupiter.api.Assertions.assertFalse(result.toString().contains("secret-body"));
    }

    /** 降级结果保留原始失败的第三方码。 */
    @Test
    void degradedResultKeepsVendorCode() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"1001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .fallback(Fallbacks.on(java.util.Set.of(FailureCategory.BUSINESS),
                        ctx -> "degraded"))
                .build();

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(result.isDegraded());
        assertEquals("1001", result.getFailure().getVendorCode());
    }
}
