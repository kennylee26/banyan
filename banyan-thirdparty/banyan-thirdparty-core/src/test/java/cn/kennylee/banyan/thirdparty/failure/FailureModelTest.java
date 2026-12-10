package cn.kennylee.banyan.thirdparty.failure;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 失败模型与异常类型测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class FailureModelTest {

    /** 固定消息语言，避免断言依赖运行环境。 */
    @BeforeEach
    void fixLocale() {
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    /** 复位消息语言。 */
    @AfterEach
    void resetLocale() {
        Messages.setLocale(Locale.getDefault());
    }

    /** 失败类别是一组固定取值。 */
    @Test
    void categoriesAreFixed() {
        // when
        assertEquals(9, FailureCategory.values().length);
        assertNotNull(FailureCategory.valueOf("TRANSPORT"));
        assertNotNull(FailureCategory.valueOf("TIMEOUT"));
        assertNotNull(FailureCategory.valueOf("HTTP_STATUS"));
        assertNotNull(FailureCategory.valueOf("UNPARSEABLE"));
        assertNotNull(FailureCategory.valueOf("ASSEMBLY"));
        assertNotNull(FailureCategory.valueOf("BUSINESS"));
        assertNotNull(FailureCategory.valueOf("RATE_LIMITED"));
        assertNotNull(FailureCategory.valueOf("AUTH"));
        assertNotNull(FailureCategory.valueOf("CUSTOM"));
    }

    /** 服务器类与业务类按类别区分。 */
    @Test
    void serverSideFlagFollowsCategory() {
        // when
        assertTrue(Failure.of(FailureCategory.TRANSPORT).isServerSide());
        assertTrue(Failure.of(FailureCategory.TIMEOUT).isServerSide());
        assertTrue(Failure.of(FailureCategory.HTTP_STATUS).isServerSide());
        assertTrue(Failure.of(FailureCategory.UNPARSEABLE).isServerSide());
        assertTrue(Failure.of(FailureCategory.ASSEMBLY).isServerSide());
        assertFalse(Failure.of(FailureCategory.BUSINESS).isServerSide());
        assertFalse(Failure.of(FailureCategory.RATE_LIMITED).isServerSide());
        assertFalse(Failure.of(FailureCategory.AUTH).isServerSide());
        assertFalse(Failure.of(FailureCategory.CUSTOM).isServerSide());
    }

    /** 第三方原始码以字符串原样保存。 */
    @Test
    void vendorCodeKeepsStringForm() {
        // given
        Failure failure = Failure.of(FailureCategory.BUSINESS, 400001, "令牌失效");

        // when
        assertEquals("400001", failure.getVendorCode());
        assertEquals("令牌失效", failure.getVendorMessage());
    }

    /** 第三方原始消息原样保留。 */
    @Test
    void vendorMessageKeepsOriginal() {
        // given
        String message = "余额不足，当前余额 0.00";

        Failure failure = Failure.of(FailureCategory.CUSTOM, "INSUFFICIENT_BALANCE", message);

        // when
        assertEquals(message, failure.getVendorMessage());
    }

    /** 自定义类别可附带自定义标签。 */
    @Test
    void customCategoryCarriesTag() {
        // given
        Failure failure = Failure.ofCustom("INSUFFICIENT_BALANCE", "1001", "余额不足");

        // when
        assertEquals(FailureCategory.CUSTOM, failure.getCategory());
        assertEquals("INSUFFICIENT_BALANCE", failure.getCustomTag());
        assertEquals("1001", failure.getVendorCode());
        assertEquals("余额不足", failure.getVendorMessage());
    }

    /** 非自定义类别不带标签。 */
    @Test
    void nonCustomCategoryHasNoTag() {
        // when
        assertNull(Failure.of(FailureCategory.BUSINESS, "1001", "失败").getCustomTag());
    }

    /** 服务器类失败抛服务器异常。 */
    @Test
    void serverSideFailureThrowsServerException() {
        // given
        ThirdPartyException exception = ThirdPartyException.ofServer("demo",
                Failure.of(FailureCategory.HTTP_STATUS, "500", "server error"));

        // when
        assertInstanceOfServer(exception);
        assertTrue(exception.getFailure().isServerSide());
    }

    /** 业务类失败抛业务异常。 */
    @Test
    void businessFailureThrowsBusinessException() {
        // given
        ThirdPartyException exception = ThirdPartyException.ofBusiness("demo",
                Failure.of(FailureCategory.BUSINESS, "1001", "失败"));

        // when
        assertInstanceOfBusiness(exception);
        assertFalse(exception.getFailure().isServerSide());
    }

    /** 两类异常是同一父类型的子类，只捕获父类型即可。 */
    @Test
    void bothExceptionsShareParentType() {
        // given
        ThirdPartyException server = ThirdPartyException.ofServer("a",
                Failure.of(FailureCategory.HTTP_STATUS));
        ThirdPartyException business = ThirdPartyException.ofBusiness("b",
                Failure.of(FailureCategory.BUSINESS));

        // when
        assertEquals(ThirdPartyServerException.class, server.getClass());
        assertEquals(ThirdPartyBusinessException.class, business.getClass());
        assertEquals(ThirdPartyException.class, server.getClass().getSuperclass());
        assertEquals(ThirdPartyException.class, business.getClass().getSuperclass());
        assertTrue(ThirdPartyException.class.isInstance(server));
        assertTrue(ThirdPartyException.class.isInstance(business));
    }

    /** 超时失败抛专门的超时异常，且仍是服务器异常子类。 */
    @Test
    void timeoutFailureThrowsTimeoutException() {
        // given
        Failure failure = Failure.of(FailureCategory.TIMEOUT);

        // when
        ThirdPartyException exception = ThirdPartyException.of("demo",
                failure, ErrorCode.THIRDPARTY_CALL_FAILED, null);

        // then
        assertEquals(ThirdPartyTimeoutException.class, exception.getClass());
        assertTrue(exception instanceof ThirdPartyServerException);
        assertEquals(FailureCategory.TIMEOUT, exception.getFailure().getCategory());
    }

    /** 非超时类别保持原有异常子类。 */
    @Test
    void nonTimeoutFailureKeepsOriginalExceptionType() {
        // given
        Failure serverFailure = Failure.of(FailureCategory.HTTP_STATUS);
        Failure businessFailure = Failure.of(FailureCategory.BUSINESS);

        // when
        ThirdPartyException server = ThirdPartyException.of("demo",
                serverFailure, ErrorCode.THIRDPARTY_CALL_FAILED, null);
        ThirdPartyException business = ThirdPartyException.of("demo",
                businessFailure, ErrorCode.THIRDPARTY_CALL_FAILED, null);

        // then
        assertEquals(ThirdPartyServerException.class, server.getClass());
        assertEquals(ThirdPartyBusinessException.class, business.getClass());
    }

    /** 显式服务器入口与业务入口遇到超时类别，同样返回超时异常。 */
    @Test
    void explicitFactoriesAlsoReturnTimeoutException() {
        // given
        Failure failure = Failure.of(FailureCategory.TIMEOUT);

        // when
        ThirdPartyException server = ThirdPartyException.ofServer("demo", failure);
        ThirdPartyException business = ThirdPartyException.ofBusiness("demo", failure);

        // then
        assertEquals(ThirdPartyTimeoutException.class, server.getClass());
        assertEquals(ThirdPartyTimeoutException.class, business.getClass());
    }

    /** 异常提供失败分类、原始码与消息、快照与可重试标记。 */
    @Test
    void exceptionExposesFailureAndRetryableFlag() {
        // given
        Failure failure = Failure.of(FailureCategory.TIMEOUT);
        ThirdPartyException exception = ThirdPartyException.ofServer("demo", failure);

        // when
        assertSame(failure, exception.getFailure());
        assertEquals(FailureCategory.TIMEOUT, exception.getFailure().getCategory());
        assertFalse(exception.isRetryable());
        assertNull(exception.getSnapshot());
    }

    /** 异常消息含摘要信息。 */
    @Test
    void exceptionMessageContainsSummary() {
        // given
        ThirdPartyException exception = ThirdPartyException.ofBusiness("demo",
                Failure.of(FailureCategory.BUSINESS, "1001", "余额不足"));

        // when
        String message = exception.getMessage();

        // then
        assertTrue(message.contains("demo"));
        assertTrue(message.contains("1001"));
        assertTrue(message.contains("余额不足"));
    }

    /** 异常消息与 toString 不含报文与请求头。 */
    @Test
    void exceptionMessageAndToStringExcludePayload() {
        // given
        ThirdPartyException exception = ThirdPartyException.ofBusiness("demo",
                Failure.of(FailureCategory.BUSINESS, "1001", "余额不足"));
        exception.withSummary("POST", "https://api.example.com/orders", 200, 2, 35L);

        // when
        String message = exception.getMessage();
        String text = exception.toString();

        // then
        assertFalse(message.contains("Authorization"));
        assertFalse(message.contains("Bearer"));
        assertFalse(text.contains("Authorization"));
        assertFalse(text.contains("Bearer"));
    }

    /** 摘要信息进入异常消息。 */
    @Test
    void summaryEntersExceptionMessage() {
        // given
        ThirdPartyException exception = ThirdPartyException.ofBusiness("demo",
                Failure.of(FailureCategory.BUSINESS, "1001", "余额不足"));
        exception.withSummary("POST", "https://api.example.com/orders", 200, 2, 35L);

        // when
        String message = exception.getMessage();

        // then
        assertTrue(message.contains("POST"));
        assertTrue(message.contains("https://api.example.com/orders"));
        assertTrue(message.contains("200"));
        assertTrue(message.contains("2"));
        assertTrue(message.contains("35"));
    }

    /** 可重试标记可设置。 */
    @Test
    void retryableFlagCanBeSet() {
        // given
        ThirdPartyException exception = ThirdPartyException.ofServer("demo",
                Failure.of(FailureCategory.TIMEOUT));

        // when
        assertFalse(exception.isRetryable());
        assertTrue(exception.asRetryable().isRetryable());
    }

    /** 异常链保留原始异常。 */
    @Test
    void exceptionKeepsCause() {
        // given
        RuntimeException cause = new RuntimeException("socket closed");

        ThirdPartyException exception = ThirdPartyException.ofServer("demo",
                Failure.of(FailureCategory.TRANSPORT), cause);

        // when
        assertSame(cause, exception.getCause());
    }

    /** 失败类别为必填。 */
    @Test
    void categoryIsRequired() {
        // when
        assertThrows(NullPointerException.class, () -> Failure.of(null));
    }

    private static void assertInstanceOfServer(ThirdPartyException exception) {
        assertTrue(exception instanceof ThirdPartyServerException,
                "应为服务器异常，实际为 " + exception.getClass().getSimpleName());
    }

    private static void assertInstanceOfBusiness(ThirdPartyException exception) {
        assertTrue(exception instanceof ThirdPartyBusinessException,
                "应为业务异常，实际为 " + exception.getClass().getSimpleName());
    }
}
