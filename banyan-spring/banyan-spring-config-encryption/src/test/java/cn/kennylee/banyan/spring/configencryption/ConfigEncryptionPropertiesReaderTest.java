package cn.kennylee.banyan.spring.configencryption;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 配置读取测试：EPP 阶段手工读取 {@code banyan.spring.config-encryption.*}。
 *
 * <p>模块的接入点早于自动装配，所以不用 {@code @ConfigurationProperties}，
 * 这里验证各键的默认值与覆盖值。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class ConfigEncryptionPropertiesReaderTest {

    /** 一个全空的 Environment。 */
    private static StandardEnvironment emptyEnvironment() {
        return new StandardEnvironment();
    }

    /** 带一组配置键的 Environment。 */
    private static StandardEnvironment environmentWith(Map<String, Object> values) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", new HashMap<>(values)));
        return environment;
    }

    /** 未配置任何键时全部取默认值。 */
    @Test
    void usesDefaultsWhenNothingConfigured() {
        // given
        StandardEnvironment environment = emptyEnvironment();

        // when
        ConfigEncryptionProperties properties = ConfigEncryptionPropertiesReader.read(environment);

        // then
        assertTrue(properties.isEnabled());
        assertEquals("BE(", properties.getCipherPrefix());
        assertEquals("BANYAN_ENCRYPT_PASSWORD", properties.getPasswordEnv());
        assertNull(properties.getPasswordFile());
        assertTrue(properties.getPreviousPasswordEnvs().isEmpty());
        assertFalse(properties.isStrict());
        assertEquals(ConfigEncryptionProperties.DEFAULT_SENSITIVE_KEYS, properties.getSensitiveKeys());
    }

    /** 各键都能被覆盖。 */
    @Test
    void readsConfiguredValues() {
        // given
        StandardEnvironment environment = environmentWith(Map.of(
                "banyan.spring.config-encryption.enabled", "false",
                "banyan.spring.config-encryption.prefix", "SEC(",
                "banyan.spring.config-encryption.password-env", "APP_CONFIG_KEY",
                "banyan.spring.config-encryption.password-file", "/run/secrets/app.key",
                "banyan.spring.config-encryption.previous-password-envs[0]", "OLD_KEY_1",
                "banyan.spring.config-encryption.previous-password-envs[1]", "OLD_KEY_2",
                "banyan.spring.config-encryption.strict", "true"));

        // when
        ConfigEncryptionProperties properties = ConfigEncryptionPropertiesReader.read(environment);

        // then
        assertFalse(properties.isEnabled());
        assertEquals("SEC(", properties.getCipherPrefix());
        assertEquals("APP_CONFIG_KEY", properties.getPasswordEnv());
        assertEquals("/run/secrets/app.key", properties.getPasswordFile());
        assertEquals(List.of("OLD_KEY_1", "OLD_KEY_2"), properties.getPreviousPasswordEnvs());
        assertTrue(properties.isStrict());
    }

    /** 密文后缀固定为右括号，不提供配置键。 */
    @Test
    void suffixIsFixed() {
        // given
        StandardEnvironment environment = environmentWith(Map.of(
                "banyan.spring.config-encryption.suffix", "]]"));

        // when
        ConfigEncryptionProperties properties = ConfigEncryptionPropertiesReader.read(environment);

        // then
        assertEquals(")", ConfigEncryptionProperties.CIPHER_SUFFIX);
        assertEquals("BE(", properties.getCipherPrefix());
    }

    /** 敏感键规则可整体替换。 */
    @Test
    void replacesSensitiveKeysWhenConfigured() {
        // given
        StandardEnvironment environment = environmentWith(Map.of(
                "banyan.spring.config-encryption.sensitive-keys[0]", "password",
                "banyan.spring.config-encryption.sensitive-keys[1]", "my-own-key"));

        // when
        ConfigEncryptionProperties properties = ConfigEncryptionPropertiesReader.read(environment);

        // then
        assertEquals(List.of("password", "my-own-key"), properties.getSensitiveKeys());
    }

    /** 旧密钥列表里只接受名字：读取的是键名而不是值。 */
    @Test
    void previousPasswordEnvsHoldsNamesOnly() {
        // given
        StandardEnvironment environment = environmentWith(Map.of(
                "banyan.spring.config-encryption.previous-password-envs[0]", "OLD_KEY"));

        // when
        ConfigEncryptionProperties properties = ConfigEncryptionPropertiesReader.read(environment);

        // then
        assertEquals(List.of("OLD_KEY"), properties.getPreviousPasswordEnvs());
        assertFalse(properties.getPreviousPasswordEnvs().contains("correct-horse-battery-staple"));
    }

    /** 配置快照持有列表的不可变副本：调用方之后修改原列表不影响快照。 */
    @Test
    void holdsImmutableCopiesOfLists() {
        // given
        List<String> previousEnvs = new java.util.ArrayList<>(List.of("OLD_KEY_1"));
        List<String> sensitiveKeys = new java.util.ArrayList<>(List.of("password"));

        // when
        ConfigEncryptionProperties properties = new ConfigEncryptionProperties(true, "BE(",
                "banyan.encrypt.password", "BANYAN_ENCRYPT_PASSWORD", null,
                previousEnvs, false, sensitiveKeys);
        previousEnvs.add("INJECTED");
        sensitiveKeys.clear();

        // then
        assertEquals(List.of("OLD_KEY_1"), properties.getPreviousPasswordEnvs());
        assertEquals(List.of("password"), properties.getSensitiveKeys());
    }

    /** 空白配置值按未配置处理，回落到默认值。 */
    @Test
    void blankValuesFallBackToDefaults() {
        // given
        StandardEnvironment environment = environmentWith(Map.of(
                "banyan.spring.config-encryption.prefix", "   ",
                "banyan.spring.config-encryption.password-env", ""));

        // when
        ConfigEncryptionProperties properties = ConfigEncryptionPropertiesReader.read(environment);

        // then
        assertEquals("BE(", properties.getCipherPrefix());
        assertEquals("BANYAN_ENCRYPT_PASSWORD", properties.getPasswordEnv());
    }
}
