package cn.kennylee.banyan.commons.error;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 网关错误码消息测试：新增的错误码在两种 locale 下都能解析出非空文案。
 *
 * @author kennylee
 * @since 0.1.0
 */
class GatewayErrorMessagesTest {

    private static final String GATEWAY_KEY_PREFIX = "banyan.spring.gateway.";

    @AfterEach
    void resetLocale() {
        Messages.setLocale(Locale.getDefault());
    }

    /** 中文环境下每个网关错误码都有非空中文文案。 */
    @Test
    void resolvesChinese() {
        // given
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
        List<ErrorCode> codes = gatewayCodes();

        // when
        List<String> messages = codes.stream().map(code -> Messages.get(code, "x")).toList();

        // then
        assertFalse(codes.isEmpty());
        for (int i = 0; i < codes.size(); i++) {
            String message = messages.get(i);
            assertFalse(message.isBlank(), codes.get(i).name());
            assertNotEquals(codes.get(i).messageKey(), message, codes.get(i).name());
            assertFalse(message.contains("{0}"), codes.get(i).name());
        }
    }

    /** 英文环境下每个网关错误码都有非空英文文案。 */
    @Test
    void resolvesEnglish() {
        // given
        Messages.setLocale(Locale.ENGLISH);
        List<ErrorCode> codes = gatewayCodes();

        // when
        List<String> messages = codes.stream().map(code -> Messages.get(code, "x")).toList();

        // then
        assertFalse(codes.isEmpty());
        for (int i = 0; i < codes.size(); i++) {
            String message = messages.get(i);
            assertFalse(message.isBlank(), codes.get(i).name());
            assertNotEquals(codes.get(i).messageKey(), message, codes.get(i).name());
            assertFalse(message.contains("{0}"), codes.get(i).name());
        }
    }

    /** 网关错误码的消息键以 spring.gateway 为前缀，便于与其它模块区分。 */
    @Test
    void usesGatewayPrefix() {
        // when
        List<ErrorCode> codes = gatewayCodes();

        // then
        assertTrue(codes.contains(ErrorCode.SPRING_GATEWAY_INTERNAL_ERROR));
        assertTrue(codes.contains(ErrorCode.SPRING_GATEWAY_ROUTE_NOT_FOUND));
        assertTrue(codes.contains(ErrorCode.SPRING_GATEWAY_EXCEPTION_HANDLED));
    }

    private static List<ErrorCode> gatewayCodes() {
        return Arrays.stream(ErrorCode.values())
                .filter(code -> code.messageKey().startsWith(GATEWAY_KEY_PREFIX))
                .toList();
    }
}
