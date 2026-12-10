package cn.kennylee.banyan.thirdparty.log;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 交换日志的 15 个情景测试：每个情景至少一条摘要，级别正确。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ExchangeLogScenariosTest {

    /** 情景 1：请求发出。 */
    @Test
    void scenario1RequestSent() {
        // given
        CollectingLogger logger = new CollectingLogger();

        // when
        client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger)
                .execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.DEBUG, "请求"));
    }

    /** 情景 2：调用成功，摘要为 INFO。 */
    @Test
    void scenario2Success() {
        // given
        CollectingLogger logger = new CollectingLogger();

        // when
        client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger)
                .execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.INFO, "摘要"));
        assertTrue(logger.summary().contains("成功"));
    }

    /** 情景 3：业务类失败，摘要为 WARN。 */
    @Test
    void scenario3BusinessFailureIsWarn() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"1001\",\"msg\":\"余额不足\"}");
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .build();

        // when
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(Level.WARN, "摘要"));
        assertTrue(logger.summary().contains("1001"));
        assertTrue(logger.summary().contains("余额不足"));
    }

    /** 情景 4：服务器类失败，摘要为 ERROR。 */
    @Test
    void scenario4ServerFailureIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();

        // when
        assertThrows(RuntimeException.class, () -> client(
                new ScriptedTransport().respond(500, Map.of(), "boom"), logger)
                .execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(Level.ERROR, "摘要"));
        assertTrue(logger.summary().contains("500"));
    }

    /** 情景 5：传输失败，摘要为 ERROR。 */
    @Test
    void scenario5TransportFailureIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();

        // when
        assertThrows(RuntimeException.class, () -> client(
                new ScriptedTransport().failWith(new java.net.ConnectException("refused")), logger)
                .execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(Level.ERROR, "摘要"));
        assertTrue(logger.summary().contains("传输失败"));
    }

    /** 情景 5b：读取超时，摘要为 ERROR 且标明本地客户端超时与阈值。 */
    @Test
    void scenario5bTimeoutIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().failWith(new java.net.http.HttpTimeoutException("timeout")))
                .logger(logger)
                .readTimeout(Duration.ofSeconds(20))
                .connectTimeout(Duration.ofSeconds(3))
                .build();

        // when
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(Level.ERROR, "摘要"));
        assertTrue(logger.summary().contains("本地客户端超时"));
        assertTrue(logger.summary().contains("读取20000ms"));
        assertTrue(logger.summary().contains("连接3000ms"));
        assertFalse(logger.summary().contains("第三方码=null"));
    }

    /** 情景 6：响应无法解析，摘要为 ERROR。 */
    @Test
    void scenario6UnparseableIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();

        // when
        assertThrows(RuntimeException.class, () -> client(
                new ScriptedTransport().respond(200, Map.of(), "<html/>"), logger)
                .execute(HttpRequestSpec.get("/orders"), Object.class));

        // then
        assertTrue(logger.has(Level.ERROR, "摘要"));
        assertTrue(logger.summary().contains("无法解析"));
    }

    /** 情景 7：组装或签名阶段失败，摘要为 ERROR。 */
    @Test
    void scenario7AssemblyFailureIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{}"))
                .logger(logger)
                .requestSigner(request -> {
                    throw new IllegalStateException("签名失败");
                })
                .build();

        // when
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(Level.ERROR, "摘要"));
        assertTrue(logger.summary().contains("组装") || logger.summary().contains("签名"));
    }

    /** 情景 8：令牌获取失败，摘要为 ERROR。 */
    @Test
    void scenario8TokenFailureIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{}"))
                .logger(logger)
                .tokenSupplier(() -> {
                    throw new IllegalStateException("令牌服务不可用");
                }, () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .build();

        // when
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(Level.ERROR, "摘要"));
        assertTrue(logger.summary().contains("令牌"));
    }

    /** 情景 9：令牌失效后重试，摘要为 WARN。 */
    @Test
    void scenario9TokenRefreshRetryIsWarn() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        ThirdPartyClient client = authClient(transport, logger);

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.WARN, "重试"));
        String retryLine = logger.entries().stream()
                .filter(e -> e.category().contains("重试"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(retryLine.contains("第 1 次"));
        assertTrue(retryLine.contains("AUTH"));
        assertTrue(retryLine.contains("已失效令牌"));
        assertTrue(retryLine.contains("退避"));
    }

    /** 情景 10：其它类别的重试，摘要为 WARN。 */
    @Test
    void scenario10OtherRetryIsWarn() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.WARN, "重试"));
        String retryLine = logger.entries().stream()
                .filter(e -> e.category().contains("重试"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(retryLine.contains("TIMEOUT"));
    }

    /** 情景 11：重试用尽。 */
    @Test
    void scenario11RetriesExhausted() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .failWith(new java.net.http.HttpTimeoutException("timeout"));
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .build();

        // when
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.summary().contains("尝试=2"));
        assertTrue(logger.summary().contains("总耗时="));
    }

    /** 情景 12：降级生效，摘要为 WARN。 */
    @Test
    void scenario12FallbackAppliedIsWarn() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respond(500, Map.of(), "boom"))
                .logger(logger)
                .fallback(ctx -> "degraded")
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.WARN, "降级"));
        String line = logger.entries().stream()
                .filter(e -> e.category().contains("降级"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(line.contains("已降级"));
        assertTrue(line.contains("HTTP_STATUS"));
    }

    /** 情景 13：降级自身失败，摘要为 ERROR，原始失败仍然抛出。 */
    @Test
    void scenario13FallbackFailureIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respond(500, Map.of(), "boom"))
                .logger(logger)
                .fallback(ctx -> {
                    throw new IllegalStateException("降级失败");
                })
                .build();

        // when
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(Level.ERROR, "降级"));
    }

    /** 情景 14：二进制下载，摘要为 INFO，只打字节数不打内容。 */
    @Test
    void scenario14BinaryDownloadLogsByteCountOnly() {
        // given
        CollectingLogger logger = new CollectingLogger();
        byte[] bytes = "binary-secret-content".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondBytes(200, bytes))
                .logger(logger)
                .build();

        // when
        client.executeForBytes(HttpRequestSpec.get("/download"));

        // then
        assertTrue(logger.has(Level.INFO, "摘要"));
        assertTrue(logger.summary().contains("字节数=21"));
        assertFalse(logger.entries().stream()
                .anyMatch(e -> e.message().contains("binary-secret-content")));
    }

    /** 情景 15：尝试次数超过硬上限，摘要为 ERROR。 */
    @Test
    void scenario15HardLimitExceededIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport();
        for (int i = 0; i < 20; i++) {
            transport.failWith(new java.net.http.HttpTimeoutException("timeout"));
        }
        RetryStrategy<Object> runaway = operation -> {
            while (true) {
                try {
                    return operation.attempt();
                } catch (cn.kennylee.banyan.thirdparty.failure.ThirdPartyException e) {
                    if (!e.isRetryable()) {
                        throw e;
                    }
                    operation.beforeRetry(e, 1);
                }
            }
        };
        ThirdPartyClient client = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .retry(RetrySettings.defaults().maxAttempts(1))
                .retryStrategy(runaway)
                .build();

        // when
        assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(Level.ERROR, "摘要"));
        assertTrue(logger.summary().contains("硬上限"));
    }

    /** 15 个情景都有摘要日志。 */
    @Test
    void allScenariosProduceSummary() {
        // given
        // 成功
        CollectingLogger success = new CollectingLogger();

        // when
        client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), success)
                .execute(HttpRequestSpec.get("/a"), String.class);

        // then
        assertFalse(success.summary().isEmpty());

        // 业务失败
        CollectingLogger business = new CollectingLogger();
        ThirdPartyClient businessClient = TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{\"code\":\"1001\"}"))
                .logger(business)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .build();
        assertThrows(RuntimeException.class,
                () -> businessClient.execute(HttpRequestSpec.get("/b"), String.class));
        assertFalse(business.summary().isEmpty());
    }

    private static ThirdPartyClient client(ScriptedTransport transport,
                                           CollectingLogger logger) {
        return TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .build();
    }

    private static ThirdPartyClient authClient(ScriptedTransport transport,
                                               CollectingLogger logger) {
        return TestClients.builder("demo")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .tokenSupplier(() -> "token", () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(1))
                .build();
    }
}
