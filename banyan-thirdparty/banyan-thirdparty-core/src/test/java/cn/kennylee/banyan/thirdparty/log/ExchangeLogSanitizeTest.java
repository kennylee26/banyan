package cn.kennylee.banyan.thirdparty.log;

import cn.kennylee.banyan.commons.log.LoggingOptions;
import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 交换日志的脱敏与截断测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ExchangeLogSanitizeTest {

    /** 敏感头按脱敏名单替换为占位符。 */
    @Test
    void maskedHeadersAreReplaced() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{\"code\":\"0\"}"))
                .logger(logger)
                .tokenSupplier(() -> "secret-token", () -> {
                })
                .authApplier((request, token) -> request.header("Authorization", "Bearer " + token))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        String headerLog = logger.entries().stream()
                .filter(e -> e.category().contains("请求头"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(headerLog.contains("Authorization=***"));
        assertFalse(headerLog.contains("secret-token"));
    }

    /** 任何级别下不输出原始敏感头值。 */
    @Test
    void rawSensitiveValueNeverAppearsAtAnyLevel() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{\"code\":\"0\"}"))
                .logger(logger)
                .logging(ExchangeLogOptions.defaults()
                        .summaryLevel(Level.TRACE)
                        .headerLevel(Level.TRACE)
                        .bodyLevel(Level.TRACE))
                .tokenSupplier(() -> "secret-token", () -> {
                })
                .authApplier((request, token) -> request.header("Authorization", "Bearer " + token))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertFalse(logger.entries().stream()
                .anyMatch(e -> e.message().contains("secret-token")));
    }

    /** 忽略名单中的头不打印。 */
    @Test
    void ignoredHeadersAreNotPrinted() {
        // given
        CollectingLogger logger = new CollectingLogger();
        LoggingOptions logging = new LoggingOptions();
        logging.setIgnoredHeaders(List.of("X-Internal"));
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{\"code\":\"0\"}"))
                .logger(logger)
                .logging(ExchangeLogOptions.of(logging))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").header("X-Internal", "hidden"), String.class);

        // then
        String headerLog = logger.entries().stream()
                .filter(e -> e.category().contains("请求头"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertFalse(headerLog.contains("X-Internal"));
        assertFalse(headerLog.contains("hidden"));
    }

    /** 脱敏匹配忽略大小写。 */
    @Test
    void maskingIgnoresHeaderNameCase() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{\"code\":\"0\"}"))
                .logger(logger)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").header("authorization", "Bearer secret"), String.class);

        // then
        String headerLog = logger.entries().stream()
                .filter(e -> e.category().contains("请求头"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(headerLog.contains("***"));
        assertFalse(headerLog.contains("Bearer secret"));
    }

    /** 关闭脱敏后打印原值。 */
    @Test
    void maskingDisabledPrintsOriginal() {
        // given
        CollectingLogger logger = new CollectingLogger();
        LoggingOptions logging = new LoggingOptions();
        logging.setMaskSensitive(false);
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{\"code\":\"0\"}"))
                .logger(logger)
                .logging(ExchangeLogOptions.of(logging))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").header("Authorization", "Bearer plain"), String.class);

        // then
        String headerLog = logger.entries().stream()
                .filter(e -> e.category().contains("请求头"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(headerLog.contains("Bearer plain"));
    }

    /** 报文按上限截断并带截断标记。 */
    @Test
    void bodyIsTruncatedWithMarker() {
        // given
        CollectingLogger logger = new CollectingLogger();
        LoggingOptions logging = new LoggingOptions();
        logging.setMaxBodyLength(10);
        String longBody = "x".repeat(100);
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respond(200, Map.of(), longBody))
                .logger(logger)
                .logging(ExchangeLogOptions.of(logging))
                .build();

        // when
        client.executeForText(HttpRequestSpec.get("/orders"));

        // then
        String bodyLog = logger.entries().stream()
                .filter(e -> e.category().contains("响应体"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(bodyLog.contains("truncated"));
        assertFalse(bodyLog.contains("x".repeat(50)));
    }

    /** 未超限的报文完整输出。 */
    @Test
    void shortBodyIsPrintedWhole() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{\"code\":\"0\"}"))
                .logger(logger)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(logger.entries().stream()
                .anyMatch(e -> e.category().contains("响应体") && e.message().contains("\"code\":\"0\"")));
    }

    /** 空报文不抛异常。 */
    @Test
    void emptyBodyDoesNotThrow() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respond(204, Map.of(), null))
                .logger(logger)
                .build();

        // when
        client.execute(HttpRequestSpec.delete("/orders/1"));

        // then
        assertFalse(logger.entries().isEmpty());
    }

    /** 响应头同样脱敏。 */
    @Test
    void responseHeadersAreAlsoMasked() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respond(200,
                        Map.of("Set-Cookie", List.of("sid=secret")), "{}"))
                .logger(logger)
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        String responseHeaderLog = logger.entries().stream()
                .filter(e -> e.category().contains("响应头"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(responseHeaderLog.contains("***"));
        assertFalse(responseHeaderLog.contains("sid=secret"));
    }

    /** 快照上限独立于日志上限：快照存完整内容，日志截断。 */
    @Test
    void snapshotKeepsWholeBodyWhileLogTruncates() {
        // given
        CollectingLogger logger = new CollectingLogger();
        LoggingOptions logging = new LoggingOptions();
        logging.setMaxBodyLength(10);
        String longBody = "y".repeat(100);
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respond(200, Map.of(), longBody))
                .logger(logger)
                .logging(ExchangeLogOptions.of(logging))
                .build();

        // when
        var result = client.executeForText(HttpRequestSpec.get("/orders"));

        // then
        // 快照按自己的上限（默认 64KB）保存完整内容
        assertTrue(result.getSnapshot().getResponseBody().length() >= 100);
        // 日志按 10 截断
        String bodyLog = logger.entries().stream()
                .filter(e -> e.category().contains("响应体"))
                .map(CollectingLogger.Entry::message)
                .findFirst()
                .orElse("");
        assertTrue(bodyLog.contains("truncated"));
    }

    /** 不向 commons 的 LoggingOptions 新增字段。 */
    @Test
    void commonsLoggingOptionsIsNotExtended() {
        // when
        List<String> fieldNames = java.util.Arrays.stream(LoggingOptions.class.getDeclaredFields())
                .map(java.lang.reflect.Field::getName)
                .filter(name -> !name.startsWith("this") && !name.equals("MASKED"))
                .toList();

        assertTrue(fieldNames.contains("maskSensitive"));
        assertTrue(fieldNames.contains("maskedHeaders"));
        assertTrue(fieldNames.contains("ignoredHeaders"));
        assertTrue(fieldNames.contains("maxBodyLength"));
        // 本模块的级别与开关不在 commons 的类型里
        assertFalse(fieldNames.contains("enabled"));
        assertFalse(fieldNames.contains("headerLevel"));
        assertFalse(fieldNames.contains("bodyLevel"));
        assertFalse(fieldNames.contains("summaryLevel"));
    }
}
