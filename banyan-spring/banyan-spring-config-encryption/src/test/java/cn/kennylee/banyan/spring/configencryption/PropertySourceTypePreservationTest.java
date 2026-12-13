package cn.kennylee.banyan.spring.configencryption;

import org.junit.jupiter.api.Test;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 包装器必须保留原配置源的具体类型。
 *
 * <p>Spring Boot 的测试支持类 {@code SpringBootTestRandomPortEnvironmentPostProcessor}
 * 会把名为 {@code Inlined Test Properties} 的源强转成 {@link MapPropertySource}。
 * 包装器若只继承 {@link EnumerablePropertySource}，任何 {@code RANDOM_PORT} 的
 * {@code @SpringBootTest} 都会抛 {@link ClassCastException}。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class PropertySourceTypePreservationTest {

    /** 测试用密钥。 */
    private static final String SECRET = "correct-horse-battery-staple-strict-4k9x2m";

    /** 测试用算法标识。 */
    private static final String ALGORITHM = "aes-gcm";

    /** 明文值。 */
    private static final String PLAINTEXT = "s3cr3t-value";

    /** MapPropertySource 被包装后仍可强转成 MapPropertySource。 */
    @Test
    void wrappedMapPropertySourceStaysCastable() {
        // given
        MapPropertySource delegate = new MapPropertySource("inlined-test-properties",
                new HashMap<>(Map.of("app.password", ciphertext())));

        // when
        PropertySource<?> wrapped = wrap(delegate);

        // then
        assertInstanceOf(MapPropertySource.class, wrapped,
                "包装后必须仍能强转成 MapPropertySource");
        MapPropertySource asMap = (MapPropertySource) wrapped;
        assertEquals(PLAINTEXT, asMap.getProperty("app.password"));
    }

    /** 强转后 getProperty 读到解密后的值；getSource() 透传委托的 Map（里面仍是密文）。 */
    @Test
    void castedSourceStillDecrypts() {
        // given
        String ciphertext = ciphertext();
        MapPropertySource delegate = new MapPropertySource("inlined-test-properties",
                new HashMap<>(Map.of("app.password", ciphertext)));

        // when
        MapPropertySource wrapped = (MapPropertySource) wrap(delegate);

        // then
        assertEquals(PLAINTEXT, wrapped.getProperty("app.password"));
        assertEquals(ciphertext, wrapped.getSource().get("app.password"),
                "getSource() 透传委托的 Map，里面是原始密文");
    }

    /** getSource() 的写入穿透到委托：Spring Boot 会 getSource().put(...) 写回端口配置。 */
    @Test
    void writesToSourceMapReachDelegate() {
        // given
        MapPropertySource delegate = new MapPropertySource("inlined-test-properties",
                new HashMap<>(Map.of("app.name", "demo")));
        MapPropertySource wrapped = (MapPropertySource) wrap(delegate);

        // when
        wrapped.getSource().put("management.server.port", "0");

        // then
        assertEquals("0", delegate.getProperty("management.server.port"),
                "写入必须穿透到委托，否则 Spring Boot 的端口设置会丢");
        assertEquals("0", wrapped.getProperty("management.server.port"));
    }

    /** 明文键在 getSource() 与 getProperty 里一致。 */
    @Test
    void plaintextSurvivesInSourceMap() {
        // given
        MapPropertySource delegate = new MapPropertySource("inlined-test-properties",
                new HashMap<>(Map.of("app.name", "demo")));

        // when
        MapPropertySource wrapped = (MapPropertySource) wrap(delegate);

        // then
        assertEquals("demo", wrapped.getSource().get("app.name"));
        assertEquals("demo", wrapped.getProperty("app.name"));
    }

    /** Dynamic Test Properties 源不包装：Spring 的 instanceof 判断失败会抛 IllegalStateException。 */
    @Test
    void skipsDynamicTestPropertiesSource() {
        // given
        StandardEnvironment environment = new StandardEnvironment();
        MapPropertySource dynamic = new MapPropertySource("Dynamic Test Properties",
                new HashMap<>(Map.of("app.name", "demo")));
        environment.getPropertySources().addFirst(dynamic);

        // when
        ConfigSourceScanner.wrapAll(environment, decryptor());

        // then
        assertSame(dynamic, environment.getPropertySources().get("Dynamic Test Properties"),
                "动态属性源不应被包装");
    }

    /** 非 MapPropertySource 的源不强行变成 MapPropertySource。 */
    @Test
    void nonMapSourceIsNotTurnedIntoMapSource() {
        // given
        PropertySource<String> delegate = new PropertySource<>("plain", "src") {
            @Override
            public Object getProperty(String name) {
                return "app.name".equals(name) ? "demo" : null;
            }
        };

        // when
        PropertySource<?> wrapped = wrap(delegate);

        // then
        assertFalse(wrapped instanceof MapPropertySource, "非 Map 源不应被伪装成 MapPropertySource");
        assertEquals("demo", wrapped.getProperty("app.name"));
    }

    /** 包装后仍保留原 name。 */
    @Test
    void keepsName() {
        // given
        MapPropertySource delegate = new MapPropertySource("inlined-test-properties",
                new HashMap<>(Map.of("app.name", "demo")));

        // when
        PropertySource<?> wrapped = wrap(delegate);

        // then
        assertEquals("inlined-test-properties", wrapped.getName());
    }

    /** 包装后 getPropertyNames 委托原源。 */
    @Test
    void delegatesPropertyNames() {
        // given
        MapPropertySource delegate = new MapPropertySource("inlined-test-properties",
                new HashMap<>(Map.of("app.name", "demo", "app.port", "8080")));

        // when
        EnumerablePropertySource<?> wrapped = (EnumerablePropertySource<?>) wrap(delegate);

        // then
        assertEquals(2, wrapped.getPropertyNames().length);
        assertTrue(List.of(wrapped.getPropertyNames()).contains("app.name"));
    }

    /** 生成带信封的密文。 */
    private String ciphertext() {
        return new ConfigDecryptor(new cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher(),
                SECRET, List.of()).encrypt(PLAINTEXT, SECRET, ALGORITHM);
    }

    /** 包装一个源：Map 支撑的用 MapPropertySource 变体，其余用通用变体。 */
    private static PropertySource<?> wrap(PropertySource<?> delegate) {
        if (delegate instanceof MapPropertySource) {
            return new DecryptingMapPropertySource(delegate, decryptor());
        }
        return new DecryptingPropertySource(delegate, decryptor());
    }

    /** 构造解密器。 */
    private static ConfigDecryptor decryptor() {
        return new ConfigDecryptor(new cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher(),
                SECRET, List.of());
    }
}
