package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.error.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 严格模式与失败策略的真实启动测试：走完整的 EPP 路径。
 *
 * <p>单独调 {@code StrictMode.verify} 的单元测试看不出顺序问题——严格模式判断的是
 * 「原始值有没有加密」，必须在包装配置源之前执行；包装之后读到的密文已是明文，
 * 已加密的敏感键会被误报。这里用真实启动钉住这个顺序。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@ExtendWith(OutputCaptureExtension.class)
class StrictModeStartupTest {

    /** 测试用密钥。 */
    private static final String SECRET = "correct-horse-battery-staple-strict-4f8b2c1e";

    /** 密钥系统属性名。 */
    private static final String PASSWORD_PROPERTY = "banyan.encrypt.password";

    /** 严格模式开关。 */
    private static final String STRICT = "banyan.spring.config-encryption.strict";

    @BeforeEach
    void fixLocale() {
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void cleanup() {
        System.clearProperty(PASSWORD_PROPERTY);
        Messages.setLocale(Locale.getDefault());
    }

    /** 严格模式开启、敏感键已加密：不告警，应用拿到明文。 */
    @Test
    void doesNotWarnWhenSensitiveKeyIsEncrypted(CapturedOutput output) {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        SpringApplication application = application("strict-encrypted", STRICT + "=true");

        // when
        try (ConfigurableApplicationContext context = application.run()) {
            // then
            assertEquals("hidden-value", context.getEnvironment().getProperty("spring.datasource.password"));
            assertFalse(output.getAll().contains("spring.datasource.password"),
                    "已加密的敏感键不应告警，实际输出：" + output.getAll());
        }
    }

    /** 严格模式开启、敏感键是明文：告警但不失败。 */
    @Test
    void warnsWhenSensitiveKeyIsPlaintext(CapturedOutput output) {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        SpringApplication application = application("strict-plain", STRICT + "=true");

        // when
        try (ConfigurableApplicationContext context = application.run()) {
            // then
            assertEquals("plain-value", context.getEnvironment().getProperty("spring.datasource.password"));
            assertTrue(output.getAll().contains("spring.datasource.password"),
                    "明文敏感键应告警，实际输出：" + output.getAll());
        }
    }

    /** 严格模式开启、缺密钥：启动失败。 */
    @Test
    void failsWithoutSecretWhenStrict() {
        // given
        SpringApplication application = application("strict-plain", STRICT + "=true");

        // when
        assertThrows(IllegalStateException.class, application::run);
    }

    /** 严格模式关闭时，明文敏感键不告警。 */
    @Test
    void doesNotWarnWhenStrictDisabled(CapturedOutput output) {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        SpringApplication application = application("strict-plain");

        // when
        try (ConfigurableApplicationContext context = application.run()) {
            // then
            assertEquals("plain-value", context.getEnvironment().getProperty("spring.datasource.password"));
            assertFalse(output.getAll().contains("spring.datasource.password"),
                    "严格模式关闭时不应告警，实际输出：" + output.getAll());
        }
    }

    /** 失败信息不泄漏密钥与明文。 */
    @Test
    void failureMessageOmitsSecretAndPlaintext() {
        // given
        SpringApplication application = application("strict-encrypted");

        // when
        IllegalStateException error = assertThrows(IllegalStateException.class, application::run);

        // then
        assertFalse(error.getMessage().contains("hidden-value"), "错误信息不应包含明文");
        assertTrue(error.getMessage().contains("BANYAN_ENCRYPT_PASSWORD"), "错误信息应指明密钥来源");
    }

    /** 构造一个非 Web 的最小应用。 */
    private static SpringApplication application(String configName, String... properties) {
        String[] all = new String[properties.length + 1];
        all[0] = "spring.config.name=" + configName;
        System.arraycopy(properties, 0, all, 1, properties.length);
        return new SpringApplicationBuilder(StrictModeStartupTest.class)
                .web(WebApplicationType.NONE)
                .properties(all)
                .build();
    }
}
