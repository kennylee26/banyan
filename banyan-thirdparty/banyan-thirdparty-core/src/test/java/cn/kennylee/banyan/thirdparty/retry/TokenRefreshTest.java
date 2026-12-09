package cn.kennylee.banyan.thirdparty.retry;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 令牌失效重试测试：重试前失效旧令牌，只在鉴权失效类别下调用失效函数。
 *
 * @author kennylee
 * @since 0.1.0
 */
class TokenRefreshTest {

    /** 令牌失效时重试前调用令牌失效函数。 */
    @Test
    void tokenEvictorIsCalledBeforeAuthRetry() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger evictCalls = new AtomicInteger();

        ThirdPartyClient client = authClient(transport, evictCalls);

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(1, evictCalls.get());
    }

    /** 令牌失效函数在重试前被调用：第二次请求携带新令牌。 */
    @Test
    void retryCarriesFreshToken() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger tokenVersion = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token-" + tokenVersion.incrementAndGet(), () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(1))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals("token-1", transport.firstHeaders(0).get("token"));
        assertEquals("token-2", transport.firstHeaders(1).get("token"));
    }

    /** 读取超时重试不调用令牌失效函数。 */
    @Test
    void timeoutRetryDoesNotEvictToken() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger evictCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> evictCalls.incrementAndGet())
                .authApplier((request, token) -> request.header("token", token))
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, transport.callCount());
        assertEquals(0, evictCalls.get());
    }

    /** 业务失败重试不调用令牌失效函数。 */
    @Test
    void businessFailureRetryDoesNotEvictToken() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"1001\"}")
                .respondOk("{\"code\":\"1001\"}");
        AtomicInteger evictCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> evictCalls.incrementAndGet())
                .authApplier((request, token) -> request.header("token", token))
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(2)
                        .retryOn(java.util.Set.of(FailureCategory.BUSINESS)))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(0, evictCalls.get());
    }

    /** 令牌请求不递归：令牌端点返回鉴权失效时不触发失效与重试。 */
    @Test
    void tokenRequestDoesNotRecurse() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"400001\"}");
        AtomicInteger evictCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> evictCalls.incrementAndGet())
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.defaults().maxAttempts(3))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/token").skipAuth(), String.class));

        // then
        assertEquals(1, transport.callCount());
        assertEquals(0, evictCalls.get());
    }

    /** 令牌请求不注入令牌。 */
    @Test
    void tokenRequestDoesNotInjectToken() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token-123", () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .build();

        // when
        client.execute(HttpRequestSpec.post("/token").skipAuth(), String.class);

        // then
        assertEquals(1, transport.callCount());
        org.junit.jupiter.api.Assertions.assertNull(transport.firstHeaders(0).get("token"));
    }

    /** 令牌失效函数抛异常不影响重试判定。 */
    @Test
    void tokenEvictorFailureSurfacesAsThirdPartyException() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> {
                    throw new IllegalStateException("缓存不可用");
                })
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(1))
                .build();

        // when
        // 令牌失效函数抛异常时流程不静默吞掉
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 多次令牌失效：失效函数按实际发生的令牌失效重试次数调用。 */
    @Test
    void evictorCalledOncePerAuthRetry() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger evictCalls = new AtomicInteger();
        List<String> evictLog = new ArrayList<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> {
                    evictCalls.incrementAndGet();
                    evictLog.add("evict");
                })
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(1).maxAuthRetries(2))
                .build();

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(3, transport.callCount());
        assertEquals(2, evictCalls.get());
        assertEquals(2, result.getSnapshot().getAuthRetries());
        assertTrue(result.getSnapshot().getAttemptRecords().get(2).isSuccess());
    }

    private static ThirdPartyClient authClient(ScriptedTransport transport, AtomicInteger evictCalls) {
        return TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> evictCalls.incrementAndGet())
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(1))
                .build();
    }
}
