package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher;
import cn.kennylee.banyan.commons.crypto.ConfigCipher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * EPP 与 Initializer 测试：注册、排序、真实启动后的解密行为。
 *
 * <p>EPP 覆盖本地配置与 {@code spring.config.import} 导入的配置源；
 * Initializer 补扫 EPP 之后才注入的远程配置源。两者共用同一段扫描逻辑，必须幂等。</p>
 *
 * <p>密钥通过系统属性注入——按设计密钥绝不从 Environment 读，
 * 所以不能用 {@code SpringApplicationBuilder.properties} 传密钥。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class ConfigEncryptionEnvironmentPostProcessorTest {

    /** 测试用密钥。 */
    private static final String SECRET = "test-only-config-cipher-key-9f3a7c1e5b2d8a46";

    /** 测试用算法标识。 */
    private static final String ALGORITHM = "aes-gcm";

    /** 明文值。 */
    private static final String PLAINTEXT = "s3cr3t-value";

    /** 密钥系统属性名。 */
    private static final String PASSWORD_PROPERTY = "banyan.encrypt.password";

    /** 老式 bootstrap 注入的远程配置源名。 */
    private static final String LATE_SOURCE_NAME = "bootstrapProperties-remote";

    /** 算法实现。 */
    private final ConfigCipher cipher = new AesGcmConfigCipher();

    @AfterEach
    void clearKey() {
        System.clearProperty(PASSWORD_PROPERTY);
    }

    /** EPP 的 order 必须晚于 config data 加载，否则看不到 spring.config.import 导入的源。 */
    @Test
    void postProcessorRunsAfterConfigData() {
        // given
        ConfigEncryptionEnvironmentPostProcessor processor = new ConfigEncryptionEnvironmentPostProcessor();

        // when
        int order = processor.getOrder();

        // then
        assertTrue(order > ConfigDataEnvironmentPostProcessor.ORDER,
                "EPP 必须晚于 ConfigDataEnvironmentPostProcessor（" + ConfigDataEnvironmentPostProcessor.ORDER
                        + "），实际 " + order);
    }

    /** Initializer 的 order 必须早于老式 bootstrap 的注入者，否则抓不到后注入的源。 */
    @Test
    void initializerRunsBeforeBootstrapInjection() {
        // given
        ConfigEncryptionBootstrapInitializer initializer = new ConfigEncryptionBootstrapInitializer();

        // when
        int order = initializer.getOrder();

        // then
        assertTrue(order < Ordered.HIGHEST_PRECEDENCE + 10,
                "Initializer 必须早于 PropertySourceBootstrapConfiguration（HIGHEST_PRECEDENCE + 10），实际 " + order);
    }

    /** 真实启动：本地配置文件里的密文被解密，明文原样透传。 */
    @Test
    void decryptsLocalConfigurationFile() {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        SpringApplication application = application("epp-probe");

        // when
        try (ConfigurableApplicationContext context = application.run()) {
            // then
            assertEquals(PLAINTEXT, context.getEnvironment().getProperty("app.password"));
            assertEquals("plain-value", context.getEnvironment().getProperty("app.plain"));
        }
    }

    /** 真实启动：spring.config.import 导入的配置源里的密文被解密。 */
    @Test
    void decryptsImportedConfigurationSource() {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        SpringApplication application = application("epp-import-host");

        // when
        try (ConfigurableApplicationContext context = application.run()) {
            // then
            assertEquals(PLAINTEXT, context.getEnvironment().getProperty("imported.password"));
        }
    }

    /** 真实启动：配置里没有密文且没有密钥时正常启动。 */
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

    /** 真实启动：出现密文而取不到密钥时启动失败。 */
    @Test
    void failsWhenCiphertextPresentWithoutSecret() {
        // given
        SpringApplication application = application("epp-probe");

        // when
        assertThrows(IllegalStateException.class, application::run);
    }

    /** 真实启动：密钥写在配置文件里不生效——密钥绝不从 Environment 读。 */
    @Test
    void ignoresSecretWrittenInConfiguration() {
        // given
        SpringApplication application = application("epp-probe",
                PASSWORD_PROPERTY + "=" + SECRET);

        // when
        assertThrows(IllegalStateException.class, application::run);
    }

    /** 真实启动：总开关关闭时密文原样交给应用。 */
    @Test
    void doesNotDecryptWhenDisabled() {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        SpringApplication application = application("epp-probe",
                "banyan.spring.config-encryption.enabled=false");

        // when
        try (ConfigurableApplicationContext context = application.run()) {
            // then
            String value = context.getEnvironment().getProperty("app.password");
            assertNotNull(value);
            assertTrue(value.startsWith("BE("), "关闭总开关后应拿到密文原值，实际 " + value);
        }
    }

    /** Initializer 补扫 EPP 之后注入的远程配置源。 */
    @Test
    void initializerDecryptsLateInjectedSource() {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        StandardEnvironment environment = environmentWithLateSource();
        GenericApplicationContext context = contextOf(environment);

        // when
        new ConfigEncryptionBootstrapInitializer().initialize(context);

        // then
        assertInstanceOf(DecryptingPropertySource.class,
                environment.getPropertySources().get(LATE_SOURCE_NAME));
        assertEquals(PLAINTEXT, environment.getProperty("remote.password"));
    }

    /** Initializer 对已包装的源不再包装，重复执行幂等。 */
    @Test
    void initializerIsIdempotent() {
        // given
        System.setProperty(PASSWORD_PROPERTY, SECRET);
        StandardEnvironment environment = environmentWithLateSource();
        GenericApplicationContext context = contextOf(environment);
        ConfigEncryptionBootstrapInitializer initializer = new ConfigEncryptionBootstrapInitializer();
        initializer.initialize(context);
        PropertySource<?> afterFirst = environment.getPropertySources().get(LATE_SOURCE_NAME);

        // when
        initializer.initialize(context);

        // then
        assertSame(afterFirst, environment.getPropertySources().get(LATE_SOURCE_NAME));
        assertEquals(PLAINTEXT, environment.getProperty("remote.password"));
    }

    /** 构造一个只带指定 Environment 的上下文，供 Initializer 使用。 */
    private static GenericApplicationContext contextOf(StandardEnvironment environment) {
        GenericApplicationContext context = new GenericApplicationContext();
        context.setEnvironment(environment);
        return context;
    }

    /** 构造一个带「后注入远程源」的环境。 */
    private StandardEnvironment environmentWithLateSource() {
        StandardEnvironment environment = new StandardEnvironment();
        Map<String, Object> values = new HashMap<>();
        values.put("remote.password", decryptor().encrypt(PLAINTEXT, SECRET, ALGORITHM));
        environment.getPropertySources().addFirst(new LateInjectedSource(LATE_SOURCE_NAME, values));
        return environment;
    }

    /** 模拟老式 bootstrap 注入的委托型源：名字带 bootstrapProperties- 前缀。 */
    private static final class LateInjectedSource extends EnumerablePropertySource<Map<String, Object>> {

        LateInjectedSource(String name, Map<String, Object> values) {
            super(name, new HashMap<>(values));
        }

        @Override
        public String[] getPropertyNames() {
            return getSource().keySet().toArray(new String[0]);
        }

        @Override
        public Object getProperty(String name) {
            return getSource().get(name);
        }
    }

    /** 构造一个非 Web 的最小应用。 */
    private static SpringApplication application(String configName, String... properties) {
        String[] all = new String[properties.length + 1];
        all[0] = "spring.config.name=" + configName;
        System.arraycopy(properties, 0, all, 1, properties.length);
        return new SpringApplicationBuilder(ConfigEncryptionEnvironmentPostProcessorTest.class)
                .web(WebApplicationType.NONE)
                .properties(all)
                .build();
    }

    /** 用默认密钥与默认信封构造解密器。 */
    private ConfigDecryptor decryptor() {
        return new ConfigDecryptor(cipher, SECRET, List.of());
    }
}
