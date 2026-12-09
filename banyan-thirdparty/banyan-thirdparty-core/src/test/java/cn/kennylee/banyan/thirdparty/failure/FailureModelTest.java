package cn.kennylee.banyan.thirdparty.failure;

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
        Failure failure = Failure.of(FailureCategory.BUSINESS, 400001, "令牌失效");

        assertEquals("400001", failure.getVendorCode());
        assertEquals("令牌失效", failure.getVendorMessage());
    }

    /** 第三方原始消息原样保留。 */
    @Test
    void vendorMessageKeepsOriginal() {
        String message = "余额不足，当前余额 0.00";

        Failure failure = Failure.of(FailureCategory.CUSTOM, "INSUFFICIENT_BALANCE", message);

        assertEquals(message, failure.getVendorMessage());
    }

    /** 自定义类别可附带自定义标签。 */
    @Test
    void customCategoryCarriesTag() {
        Failure failure = Failure.ofCustom("INSUFFICIENT_BALANCE", "1001", "余额不足");

        assertEquals(FailureCategory.CUSTOM, failure.getCategory());
        assertEquals("INSUFFICIENT_BALANCE", failure.getCustomTag());
        assertEquals("1001", failure.getVendorCode());
        assertEquals("余额不足", failure.getVendorMessage());
    }

    /** 非自定义类别不带标签。 */
    @Test
    void nonCustomCategoryHasNoTag() {
        assertNull(Failure.of(FailureCategory.BUSINESS, "1001", "失败").getCustomTag());
    }

    /** 服务器类失败抛服务器异常。 */
    @Test
    void serverSideFailureThrowsServerException() {
        ThirdPartyException exception = ThirdPartyException.ofServer("mixue",
                Failure.of(FailureCategory.HTTP_STATUS, "500", "server error"));

        assertInstanceOfServer(exception);
        assertTrue(exception.getFailure().isServerSide());
    }

    /** 业务类失败抛业务异常。 */
    @Test
    void businessFailureThrowsBusinessException() {
        ThirdPartyException exception = ThirdPartyException.ofBusiness("mixue",
                Failure.of(FailureCategory.BUSINESS, "1001", "失败"));

        assertInstanceOfBusiness(exception);
        assertFalse(exception.getFailure().isServerSide());
    }

    /** 两类异常是同一父类型的子类，只捕获父类型即可。 */
    @Test
    void bothExceptionsShareParentType() {
        ThirdPartyException server = ThirdPartyException.ofServer("a",
                Failure.of(FailureCategory.TIMEOUT));
        ThirdPartyException business = ThirdPartyException.ofBusiness("b",
                Failure.of(FailureCategory.BUSINESS));

        assertEquals(ThirdPartyServerException.class, server.getClass());
        assertEquals(ThirdPartyBusinessException.class, business.getClass());
        assertEquals(ThirdPartyException.class, server.getClass().getSuperclass());
        assertEquals(ThirdPartyException.class, business.getClass().getSuperclass());
        assertTrue(ThirdPartyException.class.isInstance(server));
        assertTrue(ThirdPartyException.class.isInstance(business));
    }

    /** 异常提供失败分类、原始码与消息、快照与可重试标记。 */
    @Test
    void exceptionExposesFailureAndRetryableFlag() {
        Failure failure = Failure.of(FailureCategory.TIMEOUT);
        ThirdPartyException exception = ThirdPartyException.ofServer("mixue", failure);

        assertSame(failure, exception.getFailure());
        assertEquals(FailureCategory.TIMEOUT, exception.getFailure().getCategory());
        assertFalse(exception.isRetryable());
        assertNull(exception.getSnapshot());
    }

    /** 异常消息含摘要信息。 */
    @Test
    void exceptionMessageContainsSummary() {
        ThirdPartyException exception = ThirdPartyException.ofBusiness("mixue",
                Failure.of(FailureCategory.BUSINESS, "1001", "余额不足"));

        String message = exception.getMessage();

        assertTrue(message.contains("mixue"));
        assertTrue(message.contains("1001"));
        assertTrue(message.contains("余额不足"));
    }

    /** 异常消息与 toString 不含报文与请求头。 */
    @Test
    void exceptionMessageAndToStringExcludePayload() {
        ThirdPartyException exception = ThirdPartyException.ofBusiness("mixue",
                Failure.of(FailureCategory.BUSINESS, "1001", "余额不足"));
        exception.withSummary("POST", "https://api.example.com/orders", 200, 2, 35L);

        String message = exception.getMessage();
        String text = exception.toString();

        assertFalse(message.contains("Authorization"));
        assertFalse(message.contains("Bearer"));
        assertFalse(text.contains("Authorization"));
        assertFalse(text.contains("Bearer"));
    }

    /** 摘要信息进入异常消息。 */
    @Test
    void summaryEntersExceptionMessage() {
        ThirdPartyException exception = ThirdPartyException.ofBusiness("mixue",
                Failure.of(FailureCategory.BUSINESS, "1001", "余额不足"));
        exception.withSummary("POST", "https://api.example.com/orders", 200, 2, 35L);

        String message = exception.getMessage();

        assertTrue(message.contains("POST"));
        assertTrue(message.contains("https://api.example.com/orders"));
        assertTrue(message.contains("200"));
        assertTrue(message.contains("2"));
        assertTrue(message.contains("35"));
    }

    /** 可重试标记可设置。 */
    @Test
    void retryableFlagCanBeSet() {
        ThirdPartyException exception = ThirdPartyException.ofServer("mixue",
                Failure.of(FailureCategory.TIMEOUT));

        assertFalse(exception.isRetryable());
        assertTrue(exception.asRetryable().isRetryable());
    }

    /** 异常链保留原始异常。 */
    @Test
    void exceptionKeepsCause() {
        RuntimeException cause = new RuntimeException("socket closed");

        ThirdPartyException exception = ThirdPartyException.ofServer("mixue",
                Failure.of(FailureCategory.TRANSPORT), cause);

        assertSame(cause, exception.getCause());
    }

    /** 失败类别为必填。 */
    @Test
    void categoryIsRequired() {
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
