package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher;
import cn.kennylee.banyan.commons.crypto.ConfigCipher;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * 扫描包装逻辑测试：哪些源被包装、哪些被跳过、重复执行是否幂等。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ConfigSourceScannerTest {

    /** 测试用密钥。 */
    private static final String SECRET = "test-only-config-cipher-key-9f3a7c1e5b2d8a46";

    /** 测试用算法标识。 */
    private static final String ALGORITHM = "aes-gcm";

    /** 明文值。 */
    private static final String PLAINTEXT = "s3cr3t-value";

    /** 算法实现。 */
    private final ConfigCipher cipher = new AesGcmConfigCipher();

    /** 具名的可枚举源被包装，name 保留。 */
    @Test
    void wrapsEnumerableSourceKeepingName() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(source("app-source", Map.of("app.name", "demo")));

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        PropertySource<?> wrapped = environment.getPropertySources().get("app-source");
        assertInstanceOf(DecryptingSource.class, wrapped);
        assertInstanceOf(EnumerablePropertySource.class, wrapped, "必须可枚举，否则宽松绑定失效");
        assertEquals("app-source", wrapped.getName());
    }

    /** 密文经扫描包装后可读出明文。 */
    @Test
    void wrappedSourceDecrypts() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(source("app-source",
                Map.of("app.password", decryptor().encrypt(PLAINTEXT, SECRET, ALGORITHM))));

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        assertEquals(PLAINTEXT, environment.getProperty("app.password"));
    }

    /** StubPropertySource 被跳过：Spring 的绑定链依赖它不被包装。 */
    @Test
    void skipsStubPropertySource() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addLast(new PropertySource.StubPropertySource("stub-source"));

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        assertFalse(environment.getPropertySources().get("stub-source") instanceof DecryptingPropertySource);
    }

    /** configurationProperties（已 attach 的适配源）被跳过。 */
    @Test
    void skipsConfigurationPropertySources() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource(
                "configurationProperties", new HashMap<>(Map.of("app.name", "demo"))));

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        assertFalse(environment.getPropertySources().get("configurationProperties")
                instanceof DecryptingPropertySource);
    }

    /** systemEnvironment 源不被包装：密钥通常正来自环境变量，给它加密无安全收益。 */
    @Test
    void skipsSystemEnvironmentSource() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        PropertySource<?> original = environment.getPropertySources()
                .get(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        assertNotNull(original, "StandardEnvironment 应带 systemEnvironment 源");

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        assertSame(original, environment.getPropertySources()
                .get(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME));
    }

    /** systemProperties 源同样不被包装：密钥的系统属性入口就在这里。 */
    @Test
    void skipsSystemPropertiesSource() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        PropertySource<?> original = environment.getPropertySources()
                .get(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        assertNotNull(original);

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        assertSame(original, environment.getPropertySources()
                .get(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME));
    }

    /** 重复执行幂等：已包装的源不被二次包装，值仍只解密一次。 */
    @Test
    void isIdempotent() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(source("app-source",
                Map.of("app.password", decryptor().encrypt(PLAINTEXT, SECRET, ALGORITHM))));
        ConfigSourceScanner.wrapAll(environment, decryptor());
        PropertySource<?> afterFirst = environment.getPropertySources().get("app-source");

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        assertSame(afterFirst, environment.getPropertySources().get("app-source"),
                "第二次执行不应重新包装");
        assertEquals(PLAINTEXT, environment.getProperty("app.password"));
    }

    /** 包装后宽松绑定仍生效：Binder 的绑定结果与包装前相同。 */
    @Test
    void relaxedBindingSurvivesWrapping() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(source("app-source",
                Map.of("app.camelCaseValue", "demo")));
        String before = Binder.get(environment).bind("app.camel-case-value", String.class).get();

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        assertEquals("demo", before);
        assertEquals(before, Binder.get(environment).bind("app.camel-case-value", String.class).get());
        assertEquals("demo", environment.getProperty("app.camelCaseValue"));
    }

    /** 非 Enumerable 的源也被包装，getPropertyNames 为空但取值正常。 */
    @Test
    void wrapsNonEnumerableSource() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new PropertySource<>("plain-source", "src") {
            @Override
            public Object getProperty(String name) {
                return "app.name".equals(name) ? "demo" : null;
            }
        });

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        PropertySource<?> wrapped = environment.getPropertySources().get("plain-source");
        assertInstanceOf(DecryptingSource.class, wrapped);
        assertEquals("demo", environment.getProperty("app.name"));
    }

    /** 构造一个具名 MapPropertySource。 */
    private static MapPropertySource source(String name, Map<String, Object> values) {
        return new MapPropertySource(name, new HashMap<>(values));
    }

    /** 用默认密钥与默认信封构造解密器。 */
    private ConfigDecryptor decryptor() {
        return new ConfigDecryptor(cipher, SECRET, List.of());
    }
}

