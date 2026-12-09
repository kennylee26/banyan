package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.log.CollectingLogger;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 默认业务失败码的字段名兼容与组装失败归类测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class FailureCodeFieldsTest {

    /** TSP 的 status / message 字段能取到。 */
    @Test
    void readsStatusAndMessageFields() {
        // given
        ThirdPartyException exception = businessFailure("{\"status\":101,\"message\":\"令牌失效\"}");

        // when
        assertEquals("101", exception.getFailure().getVendorCode());
        assertEquals("令牌失效", exception.getFailure().getVendorMessage());
    }

    /** 行致的 code / message 字段能取到。 */
    @Test
    void readsCodeAndMessageFields() {
        // given
        ThirdPartyException exception = businessFailure("{\"code\":\"1001\",\"message\":\"余额不足\"}");

        // when
        assertEquals("1001", exception.getFailure().getVendorCode());
        assertEquals("余额不足", exception.getFailure().getVendorMessage());
    }

    /** 中石油的 errcode / errmsg 字段能取到。 */
    @Test
    void readsErrcodeAndErrmsgFields() {
        // given
        ThirdPartyException exception = businessFailure("{\"errcode\":40001,\"errmsg\":\"签名错误\"}");

        // when
        assertEquals("40001", exception.getFailure().getVendorCode());
        assertEquals("签名错误", exception.getFailure().getVendorMessage());
    }

    /** 蜜雪的 retCode / retMsg 字段能取到。 */
    @Test
    void readsRetCodeAndRetMsgFields() {
        // given
        ThirdPartyException exception = businessFailure("{\"retCode\":\"2\",\"retMsg\":\"未知\"}");

        // when
        assertEquals("2", exception.getFailure().getVendorCode());
        assertEquals("未知", exception.getFailure().getVendorMessage());
    }

    /** 汇理的 resultCode 字段能取到。 */
    @Test
    void readsResultCodeField() {
        // given
        ThirdPartyException exception = businessFailure("{\"resultCode\":\"10001\",\"msg\":\"失败\"}");

        // when
        assertEquals("10001", exception.getFailure().getVendorCode());
        assertEquals("失败", exception.getFailure().getVendorMessage());
    }

    /** OAuth 的 error / error_description 字段能取到。 */
    @Test
    void readsOAuthErrorFields() {
        // given
        ThirdPartyException exception = businessFailure(
                "{\"error\":\"invalid_grant\",\"error_description\":\"code expired\"}");

        // when
        assertEquals("invalid_grant", exception.getFailure().getVendorCode());
        assertEquals("code expired", exception.getFailure().getVendorMessage());
    }

    /** 字段优先级：code 优先于 status。 */
    @Test
    void codeTakesPrecedenceOverStatus() {
        // given
        ThirdPartyException exception = businessFailure(
                "{\"code\":\"C1\",\"status\":9,\"msg\":\"m\"}");

        // when
        assertEquals("C1", exception.getFailure().getVendorCode());
    }

    /** 字段优先级：msg 优先于 message。 */
    @Test
    void msgTakesPrecedenceOverMessage() {
        // given
        ThirdPartyException exception = businessFailure(
                "{\"code\":\"C1\",\"msg\":\"from-msg\",\"message\":\"from-message\"}");

        // when
        assertEquals("from-msg", exception.getFailure().getVendorMessage());
    }

    /** 空值字段被跳过，取下一个候选。 */
    @Test
    void blankFieldsAreSkipped() {
        // given
        ThirdPartyException exception = businessFailure(
                "{\"code\":\"\",\"status\":7,\"msg\":null,\"message\":\"real\"}");

        // when
        assertEquals("7", exception.getFailure().getVendorCode());
        assertEquals("real", exception.getFailure().getVendorMessage());
    }

    /** 都不存在时原始码与消息为 null。 */
    @Test
    void missingFieldsGiveNull() {
        // given
        ThirdPartyException exception = businessFailure("{\"data\":\"x\"}");

        // when
        assertNull(exception.getFailure().getVendorCode());
        assertNull(exception.getFailure().getVendorMessage());
    }

    /** 组装或签名失败归类为组装失败（服务器类）。 */
    @Test
    void assemblyFailureIsServerSide() {
        // given
        ThirdPartyClient client = TestClients.builder("kst")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{}"))
                .requestSigner(request -> {
                    throw new IllegalStateException("PBKDF2 密钥派生失败");
                })
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(FailureCategory.ASSEMBLY, exception.getFailure().getCategory());
        assertTrue(exception.getFailure().isServerSide());
    }

    /** 组装失败在默认可降级类别里。 */
    @Test
    void assemblyFailureIsDegradableByDefault() {
        // given
        ThirdPartyClient client = TestClients.builder("kst")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{}"))
                .requestSigner(request -> {
                    throw new IllegalStateException("加密失败");
                })
                .fallback(cn.kennylee.banyan.thirdparty.fallback.Fallbacks.on(
                        cn.kennylee.banyan.thirdparty.fallback.Fallbacks.defaultCategories(),
                        ctx -> "degraded"))
                .build();

        // when
        var result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertTrue(result.isDegraded());
        assertEquals("degraded", result.getData());
    }

    /** 组装失败的摘要为 ERROR 级别。 */
    @Test
    void assemblyFailureSummaryIsError() {
        // given
        CollectingLogger logger = new CollectingLogger();
        ThirdPartyClient client = TestClients.builder("kst")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{}"))
                .logger(logger)
                .requestSigner(request -> {
                    throw new IllegalStateException("加密失败");
                })
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertTrue(logger.has(org.slf4j.event.Level.ERROR, "摘要"));
    }

    private static ThirdPartyException businessFailure(String body) {
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk(body))
                .successWhen(response -> false)
                .build();

        return assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }
}
