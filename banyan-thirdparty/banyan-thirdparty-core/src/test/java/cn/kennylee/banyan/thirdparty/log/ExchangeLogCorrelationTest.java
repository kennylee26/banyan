package cn.kennylee.banyan.thirdparty.log;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 交换日志的调用标识串联与日志坐标优先级测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ExchangeLogCorrelationTest {

    /** 同一调用的所有日志行带同一个调用标识。 */
    @Test
    void allLinesOfOneCallShareExchangeId() {
        // given
        CollectingLogger logger = new CollectingLogger();

        // when
        client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger)
                .execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        Set<String> ids = logger.entries().stream()
                .map(CollectingLogger.Entry::message)
                .map(ExchangeLogCorrelationTest::extractExchangeId)
                .filter(id -> !id.isEmpty())
                .collect(Collectors.toSet());

        assertEquals(1, ids.size(), "同一次调用的日志应共用一个调用标识，实际: " + ids);
    }

    /** 两次调用的调用标识不同。 */
    @Test
    void twoCallsHaveDifferentExchangeIds() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport()
                .respondOk("{\"code\":\"0\"}")
                .respondOk("{\"code\":\"0\"}"), logger);

        // when
        client.execute(HttpRequestSpec.get("/a"), String.class);
        client.execute(HttpRequestSpec.get("/b"), String.class);

        // then
        List<String> ids = logger.entries().stream()
                .map(CollectingLogger.Entry::message)
                .map(ExchangeLogCorrelationTest::extractExchangeId)
                .filter(id -> !id.isEmpty())
                .distinct()
                .toList();

        assertEquals(2, ids.size());
    }

    /** 调用标识贯穿重试的多次尝试。 */
    @Test
    void exchangeIdSpansRetries() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        Set<String> ids = logger.entries().stream()
                .map(CollectingLogger.Entry::message)
                .map(ExchangeLogCorrelationTest::extractExchangeId)
                .filter(id -> !id.isEmpty())
                .collect(Collectors.toSet());

        assertEquals(1, ids.size());
    }

    /** 日志坐标：未配置时用客户端名称。 */
    @Test
    void logCoordinateFallsBackToClientName() {
        // given
        CollectingLogger logger = new CollectingLogger();

        // when
        client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger)
                .execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.summary().contains("mixue"));
    }

    /** 日志坐标：客户端配置值。 */
    @Test
    void logCoordinateFromClientConfig() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{\"code\":\"0\"}"))
                .logger(logger)
                .logCoordinate("[WYM-3-MIXUE-00101]")
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.summary().contains("[WYM-3-MIXUE-00101]"));
    }

    /** 日志坐标：单次覆盖优先于客户端配置。 */
    @Test
    void perCallOverrideWinsOverClientConfig() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport()
                        .respondOk("{\"code\":\"0\"}")
                        .respondOk("{\"code\":\"0\"}"))
                .logger(logger)
                .logCoordinate("[CLIENT]")
                .build();

        // when
        client.execute(HttpRequestSpec.get("/a"), String.class);
        client.execute(HttpRequestSpec.get("/b").logCoordinate("[CALL]"), String.class);

        // then
        List<String> summaries = logger.entries().stream()
                .filter(e -> e.category().contains("摘要"))
                .map(CollectingLogger.Entry::message)
                .toList();

        assertTrue(summaries.get(0).contains("[CLIENT]"));
        assertTrue(summaries.get(1).contains("[CALL]"));
        assertFalse(summaries.get(1).contains("[CLIENT]"));
    }

    /** 每次尝试都输出该次的请求头与报文。 */
    @Test
    void eachAttemptLogsItsOwnHeadersAndBody() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(RetrySettings.defaults().maxAttempts(1))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        // 两次尝试的响应体都要有报文日志
        long bodyLines = logger.entries().stream()
                .filter(e -> e.category().contains("报文") || e.category().contains("响应体"))
                .count();
        assertTrue(bodyLines >= 2, "两次尝试各应有报文日志，实际 " + bodyLines + " 条");

        // 第一次尝试的响应体含 400001
        assertTrue(logger.entries().stream()
                .anyMatch(e -> e.message().contains("400001")));
    }

    /** 每次尝试的请求头单独输出。 */
    @Test
    void eachAttemptLogsItsOwnRequestHeaders() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").header("X-Attempt", "marker"), String.class);

        // then
        long headerLines = logger.entries().stream()
                .filter(e -> e.category().contains("请求头"))
                .filter(e -> e.message().contains("X-Attempt"))
                .count();
        assertTrue(headerLines >= 2, "两次尝试各应有请求头日志，实际 " + headerLines + " 条");
    }

    /** 摘要层只在最后输出一行。 */
    @Test
    void summaryIsOutputOnceAtTheEnd() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        long summaryLines = logger.entries().stream()
                .filter(e -> e.category().contains("摘要"))
                .count();
        assertEquals(1, summaryLines);
    }

    /** 调用标识为 8 位。 */
    @Test
    void exchangeIdIsEightChars() {
        // given
        CollectingLogger logger = new CollectingLogger();

        // when
        client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger)
                .execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        String id = logger.entries().stream()
                .map(CollectingLogger.Entry::message)
                .map(ExchangeLogCorrelationTest::extractExchangeId)
                .filter(value -> !value.isEmpty())
                .findFirst()
                .orElse("");

        assertEquals(8, id.length());
    }

    private static String extractExchangeId(String message) {
        int index = message.indexOf("exchangeId=");
        if (index < 0) {
            return "";
        }
        int start = index + "exchangeId=".length();
        int end = start;
        while (end < message.length() && !Character.isWhitespace(message.charAt(end))
                && message.charAt(end) != ',' && message.charAt(end) != ']') {
            end++;
        }
        return message.substring(start, end);
    }

    private static ThirdPartyClient client(ScriptedTransport transport,
                                           CollectingLogger logger) {
        return TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .build();
    }
}
