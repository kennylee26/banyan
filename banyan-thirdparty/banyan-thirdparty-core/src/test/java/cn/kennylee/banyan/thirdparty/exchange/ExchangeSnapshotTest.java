package cn.kennylee.banyan.thirdparty.exchange;

import cn.kennylee.banyan.commons.log.LoggingOptions;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.NotSerializableException;
import java.io.ObjectOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 交换快照与结果对象测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ExchangeSnapshotTest {

    /** 成功快照的字段完整。 */
    @Test
    void successfulSnapshotCarriesAllFields() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .exchangeId("a1b2c3d4")
                .clientName("demo")
                .logCoordinate("[DEMO-ORDER-001]")
                .method("POST")
                .url("https://api.example.com/orders?page=1")
                .rawRequestHeaders(Map.of("Content-Type", List.of("application/json")))
                .requestHeaders(Map.of("Content-Type", List.of("application/json")))
                .requestBody("{\"orderNo\":\"X1\"}")
                .status(200)
                .rawResponseHeaders(Map.of("Content-Type", List.of("application/json")))
                .responseHeaders(Map.of("Content-Type", List.of("application/json")))
                .responseBody("{\"code\":\"0\"}")
                .durationMillis(120L)
                .totalDurationMillis(180L)
                .attempts(2)
                .maxAttempts(3)
                .authRetries(1)
                .degraded(false)
                .build();

        // then
        assertEquals("a1b2c3d4", snapshot.getExchangeId());
        assertEquals("demo", snapshot.getClientName());
        assertEquals("[DEMO-ORDER-001]", snapshot.getLogCoordinate());
        assertEquals("POST", snapshot.getMethod());
        assertEquals("https://api.example.com/orders?page=1", snapshot.getUrl());
        assertEquals("{\"orderNo\":\"X1\"}", snapshot.getRequestBody());
        assertEquals(200, snapshot.getStatus());
        assertEquals("{\"code\":\"0\"}", snapshot.getResponseBody());
        assertEquals(120L, snapshot.getDurationMillis());
        assertEquals(180L, snapshot.getTotalDurationMillis());
        assertEquals(2, snapshot.getAttempts());
        assertEquals(3, snapshot.getMaxAttempts());
        assertEquals(1, snapshot.getAuthRetries());
        assertFalse(snapshot.isDegraded());
    }

    /** 无响应时状态码为 0，响应头与响应体为空。 */
    @Test
    void noResponseMeansStatusZeroAndEmptyResponse() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .clientName("demo")
                .method("POST")
                .url("https://api.example.com/orders")
                .requestBody("{}")
                .durationMillis(30L)
                .build();

        // then
        assertEquals(0, snapshot.getStatus());
        assertTrue(snapshot.getRawResponseHeaders().isEmpty());
        assertTrue(snapshot.getResponseHeaders().isEmpty());
        assertNull(snapshot.getResponseBody());
        assertEquals(30L, snapshot.getDurationMillis());
    }

    /** 快照携带本次生效的读取超时与连接超时。 */
    @Test
    void snapshotCarriesEffectiveTimeouts() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .readTimeout(Duration.ofSeconds(20))
                .connectTimeout(Duration.ofSeconds(3))
                .build();

        // then
        assertEquals(Duration.ofSeconds(20), snapshot.getReadTimeout());
        assertEquals(Duration.ofSeconds(3), snapshot.getConnectTimeout());
    }

    /** 未设置超时阈值时两个字段为空。 */
    @Test
    void snapshotWithoutTimeoutsHasNulls() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder().build();

        // then
        assertNull(snapshot.getReadTimeout());
        assertNull(snapshot.getConnectTimeout());
    }

    /** 每次尝试都有摘要记录。 */
    @Test
    void attemptRecordsCarryPerAttemptSummary() {
        // given
        AttemptRecord first = AttemptRecord.of(1, 401, 40L,
                Failure.of(FailureCategory.AUTH, "400001", "令牌失效"), "令牌失效");
        AttemptRecord second = AttemptRecord.of(2, 200, 90L, null, null);

        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .attemptRecords(List.of(first, second))
                .attempts(2)
                .build();

        // then
        assertEquals(2, snapshot.getAttemptRecords().size());
        AttemptRecord record = snapshot.getAttemptRecords().get(0);
        assertEquals(1, record.getAttemptNumber());
        assertEquals(401, record.getStatus());
        assertEquals(40L, record.getDurationMillis());
        assertEquals(FailureCategory.AUTH, record.getCategory());
        assertEquals("400001", record.getVendorCode());
        assertEquals("令牌失效", record.getVendorMessage());
        assertEquals("令牌失效", record.getReason());
        assertNull(snapshot.getAttemptRecords().get(1).getCategory());
    }

    /** 尝试记录列表不可修改。 */
    @Test
    void attemptRecordsAreUnmodifiable() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .attemptRecords(List.of(AttemptRecord.of(1, 200, 10L, null, null)))
                .build();

        // when
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.getAttemptRecords().add(AttemptRecord.of(2, 200, 10L, null, null)));
    }

    /** 敏感头在脱敏副本中被替换，原始头保留原值。 */
    @Test
    void maskedHeadersAreReplacedInCopyOnly() {
        // given
        Map<String, List<String>> raw = new LinkedHashMap<>();
        raw.put("Authorization", List.of("Bearer secret"));
        raw.put("X-Tenant", List.of("t1"));

        LoggingOptions options = new LoggingOptions();
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .rawRequestHeaders(raw)
                .sanitizeHeaders(options)
                .build();

        // then
        assertEquals(List.of("Bearer secret"), snapshot.getRawRequestHeaders().get("Authorization"));
        assertEquals(List.of("***"), snapshot.getRequestHeaders().get("Authorization"));
        assertEquals(List.of("t1"), snapshot.getRequestHeaders().get("X-Tenant"));
    }

    /** 忽略名单中的头不出现在脱敏副本里。 */
    @Test
    void ignoredHeadersAreDroppedFromCopy() {
        // given
        Map<String, List<String>> raw = new LinkedHashMap<>();
        raw.put("X-Internal", List.of("hidden"));
        raw.put("X-Tenant", List.of("t1"));

        LoggingOptions options = new LoggingOptions();
        options.setIgnoredHeaders(List.of("X-Internal"));
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .rawRequestHeaders(raw)
                .sanitizeHeaders(options)
                .build();

        // then
        assertFalse(snapshot.getRequestHeaders().containsKey("X-Internal"));
        assertEquals(List.of("hidden"), snapshot.getRawRequestHeaders().get("X-Internal"));
    }

    /** 脱敏匹配忽略大小写。 */
    @Test
    void sanitizingIgnoresHeaderNameCase() {
        // given
        Map<String, List<String>> raw = Map.of("authorization", List.of("Bearer secret"));

        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .rawRequestHeaders(raw)
                .sanitizeHeaders(new LoggingOptions())
                .build();

        // then
        assertEquals(List.of("***"), snapshot.getRequestHeaders().get("authorization"));
    }

    /** 关闭脱敏后副本保留原值。 */
    @Test
    void maskingDisabledKeepsOriginalValues() {
        // given
        Map<String, List<String>> raw = Map.of("Authorization", List.of("Bearer secret"));

        LoggingOptions options = new LoggingOptions();
        options.setMaskSensitive(false);
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .rawRequestHeaders(raw)
                .sanitizeHeaders(options)
                .build();

        // then
        assertEquals(List.of("Bearer secret"), snapshot.getRequestHeaders().get("Authorization"));
    }

    /** 报文超过上限时截断并标记。 */
    @Test
    void bodyOverLimitIsTruncatedAndMarked() {
        // given
        String longBody = "x".repeat(100);

        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .requestBody(longBody)
                .responseBody(longBody)
                .bodyLimit(10)
                .build();

        // then
        assertEquals(10, snapshot.getRequestBody().length());
        assertTrue(snapshot.isRequestBodyTruncated());
        assertEquals(10, snapshot.getResponseBody().length());
        assertTrue(snapshot.isResponseBodyTruncated());
    }

    /** 报文未超限时不截断。 */
    @Test
    void bodyWithinLimitIsKeptWhole() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .requestBody("short")
                .responseBody("short")
                .bodyLimit(64 * 1024)
                .build();

        // then
        assertEquals("short", snapshot.getRequestBody());
        assertEquals("short", snapshot.getResponseBody());
        assertFalse(snapshot.isRequestBodyTruncated());
        assertFalse(snapshot.isResponseBodyTruncated());
    }

    /** 快照上限不小于日志上限。 */
    @Test
    void bodyLimitIsNotBelowLogLimit() {
        // given
        int logLimit = new LoggingOptions().getMaxBodyLength();

        // then
        assertTrue(ExchangeSnapshot.DEFAULT_BODY_LIMIT >= logLimit);
    }

    /** 响应按声明的字符集解码。 */
    @Test
    void responseDecodesByDeclaredCharset() {
        // given
        Charset gbk = Charset.forName("GBK");
        byte[] bytes = "中文".getBytes(gbk);

        // when
        String decoded = ExchangeSnapshot.decode(bytes, "application/json;charset=GBK");

        // then
        assertEquals("中文", decoded);
    }

    /** 响应未声明字符集时按 UTF-8 解码。 */
    @Test
    void responseDefaultsToUtf8() {
        // given
        byte[] bytes = "中文".getBytes(StandardCharsets.UTF_8);

        // when
        assertEquals("中文", ExchangeSnapshot.decode(bytes, "application/json"));

        // then
        assertEquals("中文", ExchangeSnapshot.decode(bytes, null));
    }

    /** 二进制响应不保存内容，只记字节数。 */
    @Test
    void binaryResponseKeepsByteCountOnly() {
        // given
        byte[] bytes = new byte[1024];

        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .binaryResponse(bytes.length)
                .build();

        // then
        assertNull(snapshot.getResponseBody());
        assertEquals(1024, snapshot.getResponseBodyBytes());
    }

    /** 快照不实现序列化。 */
    @Test
    void snapshotIsNotSerializable() {
        // when
        assertFalse(java.io.Serializable.class.isAssignableFrom(ExchangeSnapshot.class));
    }

    /** 快照无法被对象流写入。 */
    @Test
    void snapshotCannotBeWrittenToObjectStream() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .clientName("demo")
                .url("https://api.example.com/orders")
                .requestBody("{}")
                .build();

        // when
        assertThrows(NotSerializableException.class, () -> {
            try (ObjectOutputStream out = new ObjectOutputStream(new ByteArrayOutputStream())) {
                out.writeObject(snapshot);
            }
        });
    }

    /** 快照的文本输出不含报文与请求头。 */
    @Test
    void snapshotToStringExcludesPayloadAndHeaders() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .clientName("demo")
                .method("POST")
                .url("https://api.example.com/orders")
                .rawRequestHeaders(Map.of("Authorization", List.of("Bearer secret")))
                .requestHeaders(Map.of("Authorization", List.of("***")))
                .requestBody("{\"cardNo\":\"6222000000000000\"}")
                .status(200)
                .responseBody("{\"token\":\"abcdef\"}")
                .build();

        // when
        String text = snapshot.toString();

        // then
        assertFalse(text.contains("Bearer secret"));
        assertFalse(text.contains("6222000000000000"));
        assertFalse(text.contains("abcdef"));
        assertFalse(text.contains("Authorization"));
        assertTrue(text.contains("demo"));
        assertTrue(text.contains("POST"));
    }

    /** 结果对象携带业务数据与快照。 */
    @Test
    void resultCarriesDataAndSnapshot() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder().clientName("demo").build();

        // when
        ExchangeResult<String> result = ExchangeResult.of("ok", snapshot);

        // then
        assertEquals("ok", result.getData());
        assertEquals(snapshot, result.getSnapshot());
        assertFalse(result.isDegraded());
        assertNull(result.getFailure());
    }

    /** 降级结果保留原始失败并标记已降级。 */
    @Test
    void degradedResultKeepsOriginalFailure() {
        // given
        Failure failure = Failure.of(FailureCategory.TIMEOUT);
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder().clientName("demo").degraded(true).build();

        // when
        ExchangeResult<String> result = ExchangeResult.degraded("fallback", snapshot, failure);

        // then
        assertEquals("fallback", result.getData());
        assertTrue(result.isDegraded());
        assertEquals(failure, result.getFailure());
    }

    /** 快照始终非空。 */
    @Test
    void resultSnapshotIsNeverNull() {
        // when
        assertNotNull(ExchangeResult.of("ok", ExchangeSnapshot.builder().build()).getSnapshot());

        // then
        assertThrows(NullPointerException.class, () -> ExchangeResult.of("ok", null));
    }

    /** 快照的请求头视图不可修改。 */
    @Test
    void headerViewsAreUnmodifiable() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .rawRequestHeaders(Map.of("H", List.of("v")))
                .sanitizeHeaders(new LoggingOptions())
                .build();

        // when
        assertThrows(UnsupportedOperationException.class, () -> snapshot.getRawRequestHeaders().put("X", List.of("v")));

        // then
        assertThrows(UnsupportedOperationException.class, () -> snapshot.getRequestHeaders().put("X", List.of("v")));
    }

    /** 脱敏副本的多值头逐个脱敏。 */
    @Test
    void multiValuedHeadersAreMaskedValueByValue() {
        // given
        Map<String, List<String>> raw = Map.of("Cookie", List.of("a=1", "b=2"));

        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .rawRequestHeaders(raw)
                .sanitizeHeaders(new LoggingOptions())
                .build();

        // then
        assertEquals(List.of("***", "***"), snapshot.getRequestHeaders().get("Cookie"));
        assertEquals(List.of("a=1", "b=2"), snapshot.getRawRequestHeaders().get("Cookie"));
    }

    /** 未提供脱敏选项时副本等于原始头。 */
    @Test
    void copyEqualsRawWhenNoSanitizing() {
        // given
        Map<String, List<String>> raw = Map.of("Authorization", List.of("Bearer secret"));

        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .rawRequestHeaders(raw)
                .build();

        // then
        assertEquals(raw, snapshot.getRequestHeaders());
    }

    /** 响应头同样脱敏。 */
    @Test
    void responseHeadersAreAlsoSanitized() {
        // given
        Map<String, List<String>> raw = Map.of("Set-Cookie", List.of("sid=1"));

        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .rawResponseHeaders(raw)
                .sanitizeHeaders(new LoggingOptions())
                .build();

        // then
        assertEquals(List.of("***"), snapshot.getResponseHeaders().get("Set-Cookie"));
        assertEquals(List.of("sid=1"), snapshot.getRawResponseHeaders().get("Set-Cookie"));
    }

    /** 未提供响应头时两个视图都为空。 */
    @Test
    void missingResponseHeadersGiveEmptyViews() {
        // given
        ExchangeSnapshot snapshot = ExchangeSnapshot.builder()
                .sanitizeHeaders(new LoggingOptions())
                .build();

        // then
        assertTrue(snapshot.getRawResponseHeaders().isEmpty());
        assertTrue(snapshot.getResponseHeaders().isEmpty());
    }
}
