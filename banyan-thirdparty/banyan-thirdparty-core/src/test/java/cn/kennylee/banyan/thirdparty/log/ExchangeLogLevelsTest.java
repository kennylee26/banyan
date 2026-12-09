package cn.kennylee.banyan.thirdparty.log;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 交换日志的三层级别测试：摘要、请求头、报文。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ExchangeLogLevelsTest {

    /** 默认级别：摘要 INFO，请求头与报文 DEBUG。 */
    @Test
    void defaultLevelsAreInfoForSummaryAndDebugForDetails() {
        // given
        ExchangeLogOptions options = ExchangeLogOptions.defaults();

        // when
        assertTrue(options.isEnabled());
        assertEquals(Level.INFO, options.getSummaryLevel());
        assertEquals(Level.DEBUG, options.getHeaderLevel());
        assertEquals(Level.DEBUG, options.getBodyLevel());
    }

    /** 成功调用：摘要为 INFO，请求头与报文为 DEBUG。 */
    @Test
    void successfulCallLogsSummaryAtInfoAndDetailsAtDebug() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger);

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.INFO, "摘要"));
        assertTrue(logger.has(Level.DEBUG, "请求头"));
        assertTrue(logger.has(Level.DEBUG, "请求体"));
        assertTrue(logger.has(Level.DEBUG, "响应体"));
    }

    /** 报文层调到 INFO 时报文常开。 */
    @Test
    void bodyLevelInfoMakesBodyAlwaysOn() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger,
                ExchangeLogOptions.defaults().bodyLevel(Level.INFO));

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.INFO, "请求体"));
        assertTrue(logger.has(Level.INFO, "响应体"));
    }

    /** 请求头层与报文层级别各自独立。 */
    @Test
    void headerAndBodyLevelsAreIndependent() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger,
                ExchangeLogOptions.defaults().headerLevel(Level.TRACE).bodyLevel(Level.DEBUG));

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.TRACE, "请求头"));
        assertTrue(logger.has(Level.DEBUG, "请求体"));
        assertFalse(logger.has(Level.TRACE, "请求体"));
    }

    /** 整体关闭后无任何输出。 */
    @Test
    void disabledLoggingOutputsNothing() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger,
                ExchangeLogOptions.defaults().enabled(false));

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.entries().isEmpty());
    }

    /** 摘要层可单独调级别。 */
    @Test
    void summaryLevelIsConfigurable() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger,
                ExchangeLogOptions.defaults().summaryLevel(Level.WARN));

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.has(Level.WARN, "摘要"));
        assertFalse(logger.has(Level.INFO, "摘要"));
    }

    /** 摘要内容含调用标识、日志坐标、客户端名、方法、地址、状态码、耗时、尝试次数、结果。 */
    @Test
    void summaryCarriesAllRequiredFields() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger);

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        String summary = logger.summary();
        assertTrue(summary.contains("exchangeId="));
        assertTrue(summary.contains("mixue"));
        assertTrue(summary.contains("GET"));
        assertTrue(summary.contains("https://api.example.com/orders"));
        assertTrue(summary.contains("200"));
        assertTrue(summary.contains("耗时="));
        assertTrue(summary.contains("尝试="));
        assertTrue(summary.contains("成功"));
    }

    /** 摘要含单次耗时与总耗时。 */
    @Test
    void summaryCarriesBothDurations() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport().respondOk("{\"code\":\"0\"}"), logger);

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        String summary = logger.summary();
        assertTrue(summary.contains("耗时="));
        assertTrue(summary.contains("总耗时="));
    }

    /** 摘要含普通预算与令牌失效重试次数。 */
    @Test
    void summaryCarriesAttemptCounts() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .tokenSupplier(() -> "token", () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? cn.kennylee.banyan.thirdparty.failure.Failure.of(
                                cn.kennylee.banyan.thirdparty.failure.FailureCategory.AUTH,
                                "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(cn.kennylee.banyan.thirdparty.retry.RetrySettings.defaults()
                        .maxAttempts(1))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        String summary = logger.summary();
        assertTrue(summary.contains("尝试=2"));
        assertTrue(summary.contains("普通上限=1"));
        assertTrue(summary.contains("AUTH重试=1"));
    }

    /** 失败摘要含第三方原始码与消息。 */
    @Test
    void failureSummaryCarriesVendorCodeAndMessage() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"1001\",\"msg\":\"余额不足\"}");
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .build();

        // when
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        String summary = logger.summary();
        assertTrue(summary.contains("1001"));
        assertTrue(summary.contains("余额不足"));
    }

    /** 摘要含结果类型。 */
    @Test
    void summaryCarriesResultKind() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = client(new ScriptedTransport().respond(500, Map.of(), "boom"), logger);

        // when
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.summary().contains("服务器异常"));
    }

    /** 降级摘要标记已降级。 */
    @Test
    void degradedSummaryMarksDegraded() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respond(500, Map.of(), "boom"))
                .logger(logger)
                .fallback(ctx -> "degraded")
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.summary().contains("降级"));
    }

    /** 日志选项不可变。 */
    @Test
    void optionsAreImmutable() {
        // given
        ExchangeLogOptions defaults = ExchangeLogOptions.defaults();
        ExchangeLogOptions changed = defaults.bodyLevel(Level.INFO);

        // when
        assertEquals(Level.DEBUG, defaults.getBodyLevel());
        assertEquals(Level.INFO, changed.getBodyLevel());
    }

    /** 日志选项持有 commons 的 LoggingOptions。 */
    @Test
    void optionsHoldCommonsLoggingOptions() {
        // given
        ExchangeLogOptions options = ExchangeLogOptions.defaults();

        // when
        org.junit.jupiter.api.Assertions.assertNotNull(options.getLogging());
        assertTrue(options.getLogging().isMaskSensitive());
    }

    /** 级别为必填。 */
    @Test
    void levelsAreRequired() {
        // when
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> ExchangeLogOptions.defaults().summaryLevel(null));
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> ExchangeLogOptions.defaults().headerLevel(null));
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> ExchangeLogOptions.defaults().bodyLevel(null));
    }

    private static ThirdPartyClient client(ScriptedTransport transport, CollectingLogger logger) {
        return client(transport, logger, ExchangeLogOptions.defaults());
    }

    private static ThirdPartyClient client(ScriptedTransport transport, CollectingLogger logger,
                                           ExchangeLogOptions options) {
        return TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .logger(logger)
                .logging(options)
                .build();
    }
}
