package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.error.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 失败策略的真实启动测试：解密失败必须终止启动，且不得降级。
 *
 * <p>「按需解密」与「失败即终止启动」有张力：只在属性被读到时才解密，
 * 密钥错误、密文被篡改、算法标识未知都不会在启动时暴露。这里钉住「启动即失败」，
 * 代价是启动时把所有密文解密一遍（结果进缓存，后续读取不再派生密钥）。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class FailurePolicyTest {

    /** 测试用密钥。 */
    private static final String SECRET = "correct-horse-battery-staple-strict-4f8b2c1e";

    /** 另一个密钥，用来制造「密钥错误」。 */
    private static final String OTHER_SECRET = "correct-horse-battery-staple-strict-4k9x2m";

    /** 密钥系统属性名。 */
    private static final String PASSWORD_PROPERTY = "banyan.encrypt.password";

    @BeforeEach
    void fixLocale() {
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void cleanup() {
        System.clearProperty(PASSWORD_PROPERTY);
        Messages.setLocale(Locale.getDefault());
    }

    /** 配置里没有密文且没有密钥：正常启动。 */
    @Test
    void startsWithoutSecretWhenNoCiphertext() {
        // given
        SpringApplication application = application("epp-plain");

        // when
        try (ConfigurableApplicationContext context = application.run()) {
            // then
            assertEquals("plain-value", context.getEnvironment().getProperty("app.plain"));
        }
    }

    /** 出现密文而取不到密钥：启动失败，不按 profile 放宽。 */
    @Test
    void failsWithoutSecretInProductionProfile() {
        // given
        SpringApplication application = application("epp-probe", "spring.profiles.active=prod");

        // when
        IllegalStateException error = assertThrows(IllegalStateException.class, application::run);

        // then
        assertFalse(messagesOf(error).contains("prod"), "失败不应与 profile 有关");
    }

    /** 密钥错误：启动失败。 */
    @Test
    void failsOnWrongSecret() {
        // given
        System.setProperty(PASSWORD_PROPERTY, OTHER_SECRET);
        SpringApplication application = application("failure-wrong-key");

        // when
        assertThrows(IllegalArgumentException.class, application::run);
    }

    /** 密文被篡改：启动失败。 */
    @Test
    void failsOnTamperedCiphertext() {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        SpringApplication application = application("failure-tampered");

        // when
        assertThrows(IllegalArgumentException.class, application::run);
    }

    /** 算法标识未知：启动失败。 */
    @Test
    void failsOnUnknownAlgorithm() {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        SpringApplication application = application("failure-unknown-algorithm");

        // when
        assertThrows(IllegalArgumentException.class, application::run);
    }

    /** 失败信息不泄漏密钥与明文。 */
    @Test
    void failureMessageOmitsSecretAndPlaintext() {
        // given
        System.setProperty(PASSWORD_PROPERTY, OTHER_SECRET);
        SpringApplication application = application("failure-wrong-key");

        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, application::run);

        // then
        String messages = messagesOf(error);
        assertFalse(messages.contains(OTHER_SECRET), "错误信息不应包含密钥");
        assertFalse(messages.contains(SECRET), "错误信息不应包含另一个密钥");
    }

    /** 沿异常链收集全部消息，避免包装层掩盖内容。 */
    private static String messagesOf(Throwable error) {
        StringBuilder messages = new StringBuilder();
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current.getMessage() != null) {
                messages.append(current.getMessage()).append('\n');
            }
        }
        return messages.toString();
    }

    /** 构造一个非 Web 的最小应用。 */
    private static SpringApplication application(String configName, String... properties) {
        String[] all = new String[properties.length + 1];
        all[0] = "spring.config.name=" + configName;
        System.arraycopy(properties, 0, all, 1, properties.length);
        return new SpringApplicationBuilder(FailurePolicyTest.class)
                .web(WebApplicationType.NONE)
                .properties(all)
                .build();
    }
}
