package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher;
import cn.kennylee.banyan.commons.error.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 严格模式测试：默认关闭；开启后强制取到密钥，敏感键明文只告警。
 *
 * <p>告警文案随语言变化，断言前固定 locale。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@ExtendWith(OutputCaptureExtension.class)
class StrictModeTest {

    /** 当前密钥。 */
    private static final String SECRET = "correct-horse-battery-staple-strict-4f8b2c1e";

    @BeforeEach
    void fixLocale() {
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void resetLocale() {
        Messages.setLocale(Locale.getDefault());
    }

    /** 默认关闭：缺密钥且无密文时通过。 */
    @Test
    void isDisabledByDefault() {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();

        // when
        StrictMode.verify(environment(Map.of("app.name", "demo")), properties, null);

        // then
        assertFalse(properties.isStrict());
    }

    /** 开启后缺当前密钥时启动失败，错误信息含密钥来源的名字。 */
    @Test
    void failsWithoutSecretWhenEnabled() {
        // given
        ConfigEncryptionProperties properties = strictProperties();

        // when
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> StrictMode.verify(environment(Map.of("app.name", "demo")), properties, null));

        // then
        assertTrue(error.getMessage().contains(properties.getPasswordEnv()),
                "错误信息应包含密钥环境变量名，实际：" + error.getMessage());
    }

    /** 开启后有密钥时通过，不因没有密文而报错。 */
    @Test
    void passesWithSecret() {
        // given
        ConfigEncryptionProperties properties = strictProperties();

        // when
        assertDoesNotThrow(() -> StrictMode.verify(
                environment(Map.of("app.name", "demo")), properties, SECRET));

        // then
        assertTrue(properties.isStrict());
    }

    /** 敏感键的明文只打 WARN，不失败。 */
    @Test
    void warnsOnPlaintextSensitiveKey(CapturedOutput output) {
        // given
        ConfigEncryptionProperties properties = strictProperties();

        // when
        StrictMode.verify(environment(Map.of("spring.datasource.password", "plain-secret")), properties, SECRET);

        // then
        assertTrue(output.getAll().contains("spring.datasource.password"),
                "告警应点名具体的键，实际输出：" + output.getAll());
    }

    /** 非敏感键的明文不告警。 */
    @Test
    void doesNotWarnOnNonSensitiveKey(CapturedOutput output) {
        // given
        ConfigEncryptionProperties properties = strictProperties();

        // when
        StrictMode.verify(environment(Map.of("app.password-policy.min-length", "12")), properties, SECRET);

        // then
        assertFalse(output.getAll().contains("app.password-policy.min-length"),
                "非敏感键不应告警，实际输出：" + output.getAll());
    }

    /** 敏感键已加密时不告警。 */
    @Test
    void doesNotWarnOnEncryptedSensitiveKey(CapturedOutput output) {
        // given
        ConfigEncryptionProperties properties = strictProperties();
        String ciphertext = new ConfigDecryptor(new AesGcmConfigCipher(), SECRET, List.of())
                .encrypt("hidden", SECRET, "aes-gcm");
        // 生成器产出的已是新格式（前缀 BE + 左括号 + 算法:负载 + 右括号）

        // when
        StrictMode.verify(environment(Map.of("spring.datasource.password", ciphertext)), properties, SECRET);

        // then
        assertFalse(output.getAll().contains("spring.datasource.password"),
                "已加密的键不应告警，实际输出：" + output.getAll());
    }

    /** 规则按点分段精确匹配：末段命中才算敏感键。 */
    @Test
    void matchesLastSegmentOnly() {
        // given
        ConfigEncryptionProperties properties = strictProperties();

        // when
        boolean sensitive = StrictMode.isSensitive("spring.datasource.password", properties);
        boolean insensitive = StrictMode.isSensitive("password.policy.min-length", properties);

        // then
        assertTrue(sensitive);
        assertFalse(insensitive);
    }

    /** 大小写不敏感。 */
    @Test
    void matchesIgnoringCase() {
        // given
        ConfigEncryptionProperties properties = strictProperties();

        // when
        boolean sensitive = StrictMode.isSensitive("spring.datasource.PASSWORD", properties);

        // then
        assertTrue(sensitive);
    }

    /** 规则可增删：使用方自定义的键名命中。 */
    @Test
    void customRulesApply() {
        // given
        ConfigEncryptionProperties properties = new ConfigEncryptionProperties(true, "BE",
                "banyan.encrypt.password", "BANYAN_ENCRYPT_PASSWORD", null,
                List.of(), true, List.of("my-own-key"));

        // when
        boolean custom = StrictMode.isSensitive("app.my-own-key", properties);
        boolean removed = StrictMode.isSensitive("spring.datasource.password", properties);

        // then
        assertTrue(custom);
        assertFalse(removed);
    }

    /** 告警不打印明文值。 */
    @Test
    void warningOmitsPlaintextValue(CapturedOutput output) {
        // given
        ConfigEncryptionProperties properties = strictProperties();
        String plaintext = "do-not-log-this-value";

        // when
        StrictMode.verify(environment(Map.of("spring.datasource.password", plaintext)), properties, SECRET);

        // then
        assertFalse(output.getAll().contains(plaintext), "告警不应打印明文值，实际输出：" + output.getAll());
    }

    /** 构造一个带给定键的环境。 */
    private static StandardEnvironment environment(Map<String, Object> values) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("strict-test", new HashMap<>(values)));
        return environment;
    }

    /** 构造一个开启严格模式的配置。 */
    private static ConfigEncryptionProperties strictProperties() {
        return new ConfigEncryptionProperties(true, "BE", "banyan.encrypt.password",
                "BANYAN_ENCRYPT_PASSWORD", null, List.of(), true,
                ConfigEncryptionProperties.DEFAULT_SENSITIVE_KEYS);
    }
}
