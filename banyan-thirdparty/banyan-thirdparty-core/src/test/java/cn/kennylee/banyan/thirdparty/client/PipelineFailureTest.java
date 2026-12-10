package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.exchange.MutableRequest;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 组装与签名阶段失败测试：请求尚未发出时的失败不重试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class PipelineFailureTest {

    /** 异常消息里的查询串按日志脱敏，签名/令牌不外泄。 */
    @Test
    void exceptionMessageMasksQueryCredentials() {
        // given
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respond(500, Map.of(), "boom"))
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders").query("sign", "secret-value"), String.class));

        // then
        assertFalse(exception.getMessage().contains("secret-value"));
        assertTrue(exception.getMessage().contains("***"));
    }

    /** 签名函数抛异常：抛异常、不发请求、不重试、快照含已组装但未签名的请求。 */
    @Test
    void signerFailureThrowsWithoutSending() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");
        MutableRequest[] seenBySigner = new MutableRequest[1];

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    seenBySigner[0] = request;
                    request.query("timestamp", "1700000000000");
                    throw new IllegalStateException("签名密钥缺失");
                })
                .retry(RetrySettings.of(3))
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders").query("page", 1), String.class));

        // then
        assertEquals(0, transport.callCount());
        assertNotNull(exception.getSnapshot());
        assertEquals("https://api.example.com/orders?page=1", exception.getSnapshot().getUrl());
        assertNotNull(seenBySigner[0]);
        assertFalse(exception.isRetryable());
    }

    /** 签名失败时快照保留已组装但未签名的请求内容。 */
    @Test
    void snapshotKeepsAssembledRequestOnSignFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    request.header("X-Attempt", "1");
                    throw new IllegalStateException("签名失败");
                })
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.post("/orders").body(Map.of("k", "v")),
                        String.class));

        // then
        assertEquals("POST", exception.getSnapshot().getMethod());
        assertNotNull(exception.getSnapshot().getRequestBody());
        assertEquals(0, exception.getSnapshot().getStatus());
        // 组装阶段失败也记一次尝试（未发出请求，状态码为 0）
        assertEquals(1, exception.getSnapshot().getAttempts());
    }

    /** 签名失败不重试：签名函数只被调用一次。 */
    @Test
    void signerFailureDoesNotRetry() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");
        AtomicInteger signerCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    signerCalls.incrementAndGet();
                    throw new IllegalStateException("签名失败");
                })
                .retry(RetrySettings.of(3))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(1, signerCalls.get());
    }

    /** 令牌来源抛异常：抛鉴权失效类别异常、不发请求、不重试。 */
    @Test
    void tokenFailureThrowsAuthWithoutSending() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> {
                    throw new IllegalStateException("令牌服务不可用");
                }, () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .retry(RetrySettings.of(3))
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(0, transport.callCount());
        assertEquals(FailureCategory.AUTH, exception.getFailure().getCategory());
        assertFalse(exception.isRetryable());
    }

    /** 令牌获取失败不重试：令牌来源只被调用一次。 */
    @Test
    void tokenFailureDoesNotRetry() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");
        AtomicInteger tokenCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> {
                    tokenCalls.incrementAndGet();
                    throw new IllegalStateException("令牌服务不可用");
                }, () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .retry(RetrySettings.of(3))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(1, tokenCalls.get());
    }

    /** 令牌获取失败时外层快照保留已组装但无令牌的请求。 */
    @Test
    void snapshotKeepsTokenlessRequestOnTokenFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> {
                    throw new IllegalStateException("令牌服务不可用");
                }, () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders").query("page", 1), String.class));

        // then
        assertEquals("https://api.example.com/orders?page=1", exception.getSnapshot().getUrl());
        assertFalse(exception.getSnapshot().getRawRequestHeaders().containsKey("token"));
    }

    /** 令牌获取失败被包装：外层异常链指向内层失败。 */
    @Test
    void tokenFailureIsWrappedWithInnerCause() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> {
                    throw new IllegalStateException("令牌服务不可用");
                }, () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertNotNull(exception.getCause());
        assertTrue(exception.getCause() instanceof IllegalStateException);
        assertEquals("令牌服务不可用", exception.getCause().getMessage());
    }

    /** 令牌请求返回鉴权失效时按普通失败处理：不触发令牌失效与重试。 */
    @Test
    void tokenRequestReturningAuthDoesNotRetry() {
        // given
        // 令牌请求本身：skipAuth 的调用，返回鉴权失效
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"400001\"}");
        AtomicInteger evictCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> evictCalls.incrementAndGet())
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(3))
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/token").skipAuth(), String.class));

        // then
        assertEquals(1, transport.callCount());
        assertEquals(0, evictCalls.get());
        assertEquals(FailureCategory.AUTH, exception.getFailure().getCategory());
    }

    /** 令牌请求不注入令牌。 */
    @Test
    void tokenRequestDoesNotInjectToken() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token-123", () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .build();

        // when
        client.execute(HttpRequestSpec.post("/token").skipAuth(), String.class);

        // then
        assertNull(transport.firstHeaders(0).get("token"));
    }

    /** 鉴权注入函数抛异常：不发请求、不重试。 */
    @Test
    void authApplierFailureThrowsWithoutSending() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> {
                })
                .authApplier((request, token) -> {
                    throw new IllegalStateException("鉴权注入失败");
                })
                .retry(RetrySettings.of(3))
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(0, transport.callCount());
        assertFalse(exception.isRetryable());
    }

    /** 组装阶段失败的异常不含报文与请求头。 */
    @Test
    void assemblyFailureMessageExcludesPayload() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "secret-token", () -> {
                })
                .authApplier((request, token) -> {
                    request.header("Authorization", "Bearer " + token);
                    throw new IllegalStateException("鉴权注入失败");
                })
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertFalse(exception.getMessage().contains("secret-token"));
        assertFalse(exception.getMessage().contains("Bearer"));
    }

    /** 组装阶段失败的失败类别为组装失败（服务器类），标记为不可重试。 */
    @Test
    void assemblyFailureIsAssemblyAndNotRetryable() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    throw new IllegalStateException("签名失败");
                })
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(FailureCategory.ASSEMBLY, exception.getFailure().getCategory());
        assertTrue(exception.getFailure().isServerSide());
        assertFalse(exception.isRetryable());
    }

    /** 令牌失效函数在令牌获取失败时不被调用。 */
    @Test
    void tokenEvictorNotCalledOnTokenFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");
        AtomicInteger evictCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> {
                    throw new IllegalStateException("令牌服务不可用");
                }, () -> evictCalls.incrementAndGet())
                .authApplier((request, token) -> request.header("token", token))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(0, evictCalls.get());
    }

    /** 签名失败异常保留原始异常链。 */
    @Test
    void signerFailureKeepsCause() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");
        IllegalStateException cause = new IllegalStateException("签名密钥缺失");

        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    throw cause;
                })
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertSame(cause, exception.getCause());
    }
}
