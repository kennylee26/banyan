package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.exchange.MutableRequest;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import cn.kennylee.banyan.thirdparty.transport.RawRequest;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 每次尝试从干净请求重新组装的测试。
 *
 * <p>这是本次设计最关键的一处：上一次尝试对请求的改动（签名参数、时间戳、令牌头、
 * 加密后的请求体）不得带入下一次尝试，签名与鉴权函数不需要自己保证幂等。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class RetryRequestFreshnessTest {

    /** 重试时签名参数与时间戳各只出现一次。 */
    @Test
    void signatureParamsAppearOnlyOnceOnRetry() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .requestSigner(request -> request
                        .query("timestamp", "1700000000000")
                        .query("sign", "sig-" + request.firstHeader("token")))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, transport.callCount());
        for (int i = 0; i < 2; i++) {
            String uri = transport.request(i).getUri().toString();
            assertEquals(1, countOccurrences(uri, "timestamp="), "第 " + (i + 1) + " 次尝试 timestamp 重复");
            assertEquals(1, countOccurrences(uri, "sign="), "第 " + (i + 1) + " 次尝试 sign 重复");
        }
    }

    /** 签名值按第二次的令牌重新计算。 */
    @Test
    void signatureIsRecomputedWithFreshToken() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger tokenVersion = new AtomicInteger();
        List<String> tokensSeenBySigner = new ArrayList<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token-" + tokenVersion.incrementAndGet(), () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .requestSigner(request -> {
                    tokensSeenBySigner.add(request.firstHeader("token"));
                    request.query("sign", "sig-" + request.firstHeader("token"));
                })
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(List.of("token-1", "token-2"), tokensSeenBySigner);
        assertTrue(transport.request(0).getUri().toString().contains("sign=sig-token-1"));
        assertTrue(transport.request(1).getUri().toString().contains("sign=sig-token-2"));
    }

    /** 时间戳按每次尝试重新生成，不沿用上一次的。 */
    @Test
    void timestampIsRegeneratedPerAttempt() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger tick = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.query("timestamp", "t" + tick.incrementAndGet()))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(transport.request(0).getUri().toString().contains("timestamp=t1"));
        assertTrue(transport.request(1).getUri().toString().contains("timestamp=t2"));
    }

    /** 每次尝试拿到的是不同的待发请求实例。 */
    @Test
    void eachAttemptGetsFreshRequestInstance() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        List<MutableRequest> seenBySigner = new ArrayList<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    seenBySigner.add(request);
                    request.query("sign", "abc");
                })
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, seenBySigner.size());
        assertNotSame(seenBySigner.get(0), seenBySigner.get(1));
    }

    /** 上一次尝试对请求的改动不残留。 */
    @Test
    void previousAttemptMutationsDoNotLeak() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        List<Map<String, Object>> paramsSeenBySigner = new ArrayList<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    paramsSeenBySigner.add(Map.copyOf(request.queryParams()));
                    request.query("sign", "abc");
                    request.header("X-Signed", "yes");
                })
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").query("page", 1), String.class);

        // then
        assertEquals(Map.of("page", 1), paramsSeenBySigner.get(0));
        assertEquals(Map.of("page", 1), paramsSeenBySigner.get(1));
    }

    /** 签名函数不需要自己保证幂等：每次都无条件追加签名参数。 */
    @Test
    void signerNeedNotBeIdempotent() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                // 无条件追加，不做 containsKey 判断
                .requestSigner(request -> request.query("sign", "abc"))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(1, countOccurrences(transport.request(1).getUri().toString(), "sign="));
    }

    /** 整包替换的请求体不残留上一次的密文。 */
    @Test
    void replacedBodyDoesNotLeakAcrossAttempts() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger round = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.replaceBody(
                        "{\"data\":\"cipher-" + round.incrementAndGet() + "\"}", "application/json"))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.post("/orders").body(Map.of("k", "v")), String.class);

        // then
        assertEquals("{\"data\":\"cipher-1\"}",
                new String(transport.request(0).getBody(), StandardCharsets.UTF_8));
        assertEquals("{\"data\":\"cipher-2\"}",
                new String(transport.request(1).getBody(), StandardCharsets.UTF_8));
    }

    /** 令牌头不残留上一次的旧令牌。 */
    @Test
    void staleTokenHeaderDoesNotLeak() {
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
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals("token-1", transport.firstHeaders(0).get("token"));
        assertEquals("token-2", transport.firstHeaders(1).get("token"));
        assertEquals(1, transport.request(1).getHeaders().get("token").size());
    }

    /** 签名函数所见与传输层发出的一致。 */
    @Test
    void signerSeesSameContentAsSent() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        List<Map<String, Object>> signerSaw = new ArrayList<>();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    request.query("sign", "abc");
                    signerSaw.add(Map.copyOf(request.queryParams()));
                })
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").query("page", 1), String.class);

        // then
        for (int i = 0; i < 2; i++) {
            RawRequest sent = transport.request(i);
            assertEquals(signerSaw.get(i), Map.of("page", 1, "sign", "abc"));
            assertTrue(sent.getUri().toString().contains("page=1"));
            assertTrue(sent.getUri().toString().contains("sign=abc"));
        }
    }

    /** 快照的请求与响应内容是最后一次尝试的。 */
    @Test
    void snapshotHoldsLastAttemptContent() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\",\"data\":\"second\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.query("sign", "abc"))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals("{\"code\":\"0\",\"data\":\"second\"}", result.getSnapshot().getResponseBody());
        assertEquals(2, result.getSnapshot().getAttempts());
        assertEquals(2, result.getSnapshot().getAttemptRecords().size());
        assertEquals(FailureCategory.AUTH, result.getSnapshot().getAttemptRecords().get(0).getCategory());
        assertTrue(result.getSnapshot().getAttemptRecords().get(1).isSuccess());
    }

    /** 不重试时只组装一次。 */
    @Test
    void withoutRetryOnlyOneAttemptIsAssembled() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"1001\"}");
        AtomicInteger signerCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    signerCalls.incrementAndGet();
                    request.query("sign", "abc");
                })
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .build();

        // when
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(1, signerCalls.get());
        assertEquals(1, transport.callCount());
    }

    /** 请求描述在多次尝试间复用且不被改动。 */
    @Test
    void specIsReusedAcrossAttemptsUnchanged() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        HttpRequestSpec spec = HttpRequestSpec.get("/orders").query("page", 1);

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.query("sign", "abc"))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .retry(RetrySettings.of(2))
                .build();

        // when
        client.execute(spec, String.class);

        // then
        assertEquals(Map.of("page", 1), spec.queryParams());
        assertFalse(spec.queryParams().containsKey("sign"));
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int index = text.indexOf(token);
        while (index >= 0) {
            count++;
            index = text.indexOf(token, index + token.length());
        }
        return count;
    }
}
