package cn.kennylee.banyan.thirdparty.log;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 查询参数与报文字段脱敏测试，含开关。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ExchangeMaskingTest {

    /** 默认开启三类脱敏。 */
    @Test
    void maskingIsOnByDefault() {
        // given
        ExchangeLogOptions options = ExchangeLogOptions.defaults();

        // when
        assertTrue(options.getLogging().isMaskSensitive());
        assertTrue(options.isMaskBody());
        assertTrue(options.isMaskUrl());
    }

    /** 默认脱敏头覆盖第三方常见凭据头。 */
    @Test
    void defaultMaskedHeadersCoverThirdPartyCredentials() {
        // given
        List<String> masked = ExchangeLogOptions.defaults().getLogging().getMaskedHeaders();

        // when
        assertTrue(masked.contains("Authorization"));
        assertTrue(masked.contains("Cookie"));
        assertTrue(masked.contains("Set-Cookie"));
        // 第三方自定义凭据头
        assertTrue(masked.contains("token"));
        assertTrue(masked.contains("apiKey"));
        assertTrue(masked.contains("privateKey"));
        assertTrue(masked.contains("client_id"));
        assertTrue(masked.contains("client_secret"));
        assertTrue(masked.contains("sign"));
        assertTrue(masked.contains("signature"));
        assertTrue(masked.contains("accessToken"));
    }

    /** 地址里的敏感查询参数被脱敏。 */
    @Test
    void sensitiveQueryParamsAreMasked() {
        // given
        String url = "https://api.example.com/orders?page=1&sign=abc123&token=secret";

        // when
        String masked = ExchangeMasking.url(url, ExchangeLogOptions.defaults());

        // then
        assertEquals("https://api.example.com/orders?page=1&sign=***&token=***", masked);
    }

    /** 查询参数名匹配忽略大小写。 */
    @Test
    void queryParamMaskingIgnoresCase() {
        // given
        String url = "https://api.example.com/a?SIGN=abc&AccessToken=xyz";

        // when
        String masked = ExchangeMasking.url(url, ExchangeLogOptions.defaults());

        // then
        assertEquals("https://api.example.com/a?SIGN=***&AccessToken=***", masked);
    }

    /** 无查询串的地址原样返回。 */
    @Test
    void urlWithoutQueryIsUnchanged() {
        // when
        assertEquals("https://api.example.com/orders",
                ExchangeMasking.url("https://api.example.com/orders", ExchangeLogOptions.defaults()));
        assertNull(ExchangeMasking.url(null, ExchangeLogOptions.defaults()));
    }

    /** 关闭地址脱敏后原样返回。 */
    @Test
    void urlMaskingCanBeDisabled() {
        // given
        String url = "https://api.example.com/a?sign=abc";

        // when
        String masked = ExchangeMasking.url(url, ExchangeLogOptions.defaults().maskUrl(false));

        // then
        assertEquals(url, masked);
    }

    /** 清空脱敏查询参数名单后地址原样返回。 */
    @Test
    void emptyQueryParamListKeepsUrl() {
        // given
        String url = "https://api.example.com/a?sign=abc";

        // when
        String masked = ExchangeMasking.url(url,
                ExchangeLogOptions.defaults().maskedQueryParams(List.of()));

        // then
        assertEquals(url, masked);
    }

    /** 自定义脱敏查询参数名单。 */
    @Test
    void customQueryParamList() {
        // given
        String url = "https://api.example.com/a?mySecret=v1&other=v2";

        // when
        String masked = ExchangeMasking.url(url,
                ExchangeLogOptions.defaults().maskedQueryParams(List.of("mySecret")));

        // then
        assertEquals("https://api.example.com/a?mySecret=***&other=v2", masked);
    }

    /** JSON 报文里的敏感字段被脱敏。 */
    @Test
    void sensitiveBodyFieldsAreMasked() {
        // given
        String body = "{\"orderNo\":\"X1\",\"clientSecret\":\"s3cr3t\",\"amount\":100}";

        // when
        String masked = ExchangeMasking.body(body, ExchangeLogOptions.defaults());

        // then
        assertFalse(masked.contains("s3cr3t"));
        assertTrue(masked.contains("\"orderNo\":\"X1\""));
        assertTrue(masked.contains("\"amount\":100"));
        assertTrue(masked.contains("\"clientSecret\": ***"));
    }

    /** 嵌套对象里的敏感字段被脱敏。 */
    @Test
    void nestedSensitiveFieldsAreMasked() {
        // given
        String body = "{\"data\":{\"clientSecret\":\"s3cr3t\",\"name\":\"k\"},\"ok\":true}";

        // when
        String masked = ExchangeMasking.body(body, ExchangeLogOptions.defaults());

        // then
        assertFalse(masked.contains("s3cr3t"));
        assertTrue(masked.contains("\"name\":\"k\""));
        assertTrue(masked.contains("\"ok\":true"));
    }

    /** 数组里的敏感字段被脱敏。 */
    @Test
    void sensitiveFieldsInArrayAreMasked() {
        // given
        String body = "{\"items\":[{\"cardNo\":\"62220000\"},{\"cardNo\":\"62220001\"}]}";

        // when
        String masked = ExchangeMasking.body(body, ExchangeLogOptions.defaults());

        // then
        assertFalse(masked.contains("62220000"));
        assertFalse(masked.contains("62220001"));
    }

    /** 字段名匹配忽略大小写。 */
    @Test
    void bodyFieldMaskingIgnoresCase() {
        // given
        String body = "{\"ClientSecret\":\"v1\"}";

        // when
        String masked = ExchangeMasking.body(body, ExchangeLogOptions.defaults());

        // then
        assertFalse(masked.contains("v1"));
    }

    /** 敏感字段名出现在字符串值里不误伤。 */
    @Test
    void fieldNameInsideStringValueIsNotMasked() {
        // given
        String body = "{\"note\":\"clientSecret 是敏感字段\",\"clientSecret\":\"real\"}";

        // when
        String masked = ExchangeMasking.body(body, ExchangeLogOptions.defaults());

        // then
        assertTrue(masked.contains("clientSecret 是敏感字段"));
        assertFalse(masked.contains("real"));
    }

    /** 嵌套对象作为敏感字段的值时整体替换。 */
    @Test
    void objectValueOfSensitiveFieldIsReplacedWhole() {
        // given
        String body = "{\"cardInfo\":{\"cardNo\":\"6222\",\"cvv\":\"123\"},\"amount\":1}";

        // when
        String masked = ExchangeMasking.body(body, ExchangeLogOptions.defaults());

        // then
        assertFalse(masked.contains("6222"));
        assertFalse(masked.contains("123"));
        assertTrue(masked.contains("\"amount\":1"));
    }

    /** 关闭报文脱敏后原样返回。 */
    @Test
    void bodyMaskingCanBeDisabled() {
        // given
        String body = "{\"clientSecret\":\"s3cr3t\"}";

        // when
        String masked = ExchangeMasking.body(body, ExchangeLogOptions.defaults().maskBody(false));

        // then
        assertEquals(body, masked);
    }

    /** 自定义脱敏字段名单。 */
    @Test
    void customBodyFieldList() {
        // given
        String body = "{\"myField\":\"v1\",\"other\":\"v2\"}";

        // when
        String masked = ExchangeMasking.body(body,
                ExchangeLogOptions.defaults().maskedBodyFields(List.of("myField")));

        // then
        assertFalse(masked.contains("v1"));
        assertTrue(masked.contains("v2"));
    }

    /** 空报文与 null 不抛异常。 */
    @Test
    void emptyAndNullBodyAreHandled() {
        // given
        ExchangeLogOptions options = ExchangeLogOptions.defaults();

        // when
        assertNull(ExchangeMasking.body(null, options));
        assertEquals("", ExchangeMasking.body("", options));
    }

    /** 非 JSON 文本原样返回（不抛异常）。 */
    @Test
    void nonJsonTextIsUnchanged() {
        // given
        String text = "<xml><clientSecret>v</clientSecret></xml>";

        // when
        String masked = ExchangeMasking.body(text, ExchangeLogOptions.defaults());

        // then
        assertEquals(text, masked);
    }

    /** withoutMasking 关闭全部脱敏：排查问题时用。 */
    @Test
    void withoutMaskingDisablesAll() {
        // given
        ExchangeLogOptions options = ExchangeLogOptions.defaults().withoutMasking();

        // when
        assertFalse(options.getLogging().isMaskSensitive());
        assertFalse(options.isMaskBody());
        assertFalse(options.isMaskUrl());

        assertEquals("https://api.example.com/a?sign=abc",
                ExchangeMasking.url("https://api.example.com/a?sign=abc", options));
        assertEquals("{\"clientSecret\":\"v\"}",
                ExchangeMasking.body("{\"clientSecret\":\"v\"}", options));
    }

    /** withoutMasking 保留级别与截断配置。 */
    @Test
    void withoutMaskingKeepsLevelsAndTruncation() {
        // given
        ExchangeLogOptions options = ExchangeLogOptions.defaults()
                .bodyLevel(org.slf4j.event.Level.INFO)
                .withoutMasking();

        // when
        assertEquals(org.slf4j.event.Level.INFO, options.getBodyLevel());
        assertTrue(options.isEnabled());
        assertEquals(2048, options.getLogging().getMaxBodyLength());
    }

    /** 脱敏开关互相独立。 */
    @Test
    void maskingSwitchesAreIndependent() {
        // given
        ExchangeLogOptions options = ExchangeLogOptions.defaults()
                .maskBody(true)
                .maskUrl(false);

        // when
        assertTrue(options.isMaskBody());
        assertFalse(options.isMaskUrl());
        assertTrue(options.getLogging().isMaskSensitive());
    }

    /** 脱敏名单不可修改。 */
    @Test
    void maskedListsAreUnmodifiable() {
        // given
        ExchangeLogOptions options = ExchangeLogOptions.defaults();

        // when
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> options.getMaskedQueryParams().add("x"));
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> options.getMaskedBodyFields().add("x"));
    }

    /** 数字与布尔值作为敏感字段的值时也被替换。 */
    @Test
    void numericAndBooleanSensitiveValuesAreMasked() {
        // given
        String body = "{\"cvv\":123,\"secret\":true}";

        // when
        String masked = ExchangeMasking.body(body, ExchangeLogOptions.defaults());

        // then
        assertFalse(masked.contains("123"));
        assertTrue(masked.contains("\"cvv\": ***"));
    }
}
