package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher;
import cn.kennylee.banyan.commons.crypto.ConfigCipher;
import org.junit.jupiter.api.Test;
import org.springframework.boot.origin.Origin;
import org.springframework.boot.origin.OriginLookup;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.boot.origin.TextResourceOrigin;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 解密包装器测试：形态、委托、解密、明文透传、来源信息、按需解密与同键缓存。
 *
 * <p>包装器必须是 {@code EnumerablePropertySource} 子类，否则 Spring 的绑定会静默丢失宽松绑定；
 * 必须保留原 name，否则 {@code MutablePropertySources.replace} 定位不到。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class DecryptingPropertySourceTest {

    /** 测试用密钥。 */
    private static final String SECRET = "test-only-config-cipher-key-9f3a7c1e5b2d8a46";

    /** 测试用算法标识。 */
    private static final String ALGORITHM = "aes-gcm";

    /** 明文值。 */
    private static final String PLAINTEXT = "s3cr3t-value";

    /** 算法实现。 */
    private final ConfigCipher cipher = new AesGcmConfigCipher();

    /** 包装器是 EnumerablePropertySource 子类，保留原 name。 */
    @Test
    void isEnumerableAndKeepsName() {
        // given
        MapPropertySource delegate = source(Map.of("app.name", "demo"));

        // when
        DecryptingPropertySource wrapper = wrap(delegate);

        // then
        assertInstanceOf(EnumerablePropertySource.class, wrapper);
        assertEquals(delegate.getName(), wrapper.getName());
    }

    /** getPropertyNames 委托原配置源。 */
    @Test
    void delegatesPropertyNames() {
        // given
        MapPropertySource delegate = source(Map.of("app.name", "demo", "app.port", "8080"));

        // when
        DecryptingPropertySource wrapper = wrap(delegate);

        // then
        assertArrayEquals(delegate.getPropertyNames(), wrapper.getPropertyNames());
    }

    /** 密文被解密。 */
    @Test
    void decryptsCiphertext() {
        // given
        MapPropertySource delegate = source(Map.of("app.password", ciphertext(SECRET)));

        // when
        Object value = wrap(delegate).getProperty("app.password");

        // then
        assertEquals(PLAINTEXT, value);
    }

    /** 未被包裹的明文逐字符原样返回。 */
    @Test
    void passesThroughPlaintext() {
        // given
        String plaintext = "  spaced-plaintext  ";
        MapPropertySource delegate = source(Map.of("app.name", plaintext));

        // when
        Object value = wrap(delegate).getProperty("app.name");

        // then
        assertEquals(plaintext, value);
    }

    /** 其它库的包裹形式不被识别，原样返回。 */
    @Test
    void doesNotRecognizeForeignWrapper() {
        // given
        String foreign = "ENC(AbCdEf==)";
        MapPropertySource delegate = source(Map.of("app.password", foreign));

        // when
        Object value = wrap(delegate).getProperty("app.password");

        // then
        assertEquals(foreign, value);
    }

    /** 非字符串值原样返回。 */
    @Test
    void passesThroughNonStringValues() {
        // given
        Integer number = 8080;
        MapPropertySource delegate = source(Map.of("app.port", number));

        // when
        Object value = wrap(delegate).getProperty("app.port");

        // then
        assertSame(number, value);
    }

    /** 源里没有的键返回 null。 */
    @Test
    void returnsNullForAbsentKey() {
        // given
        MapPropertySource delegate = source(Map.of("app.name", "demo"));

        // when
        Object value = wrap(delegate).getProperty("app.missing");

        // then
        assertNull(value);
    }

    /** 解密后保留来源信息：OriginTrackedValue 的外层结构不变。 */
    @Test
    void preservesOriginTrackedValue() {
        // given
        Origin origin = origin(3, 13);
        OriginTrackedValue tracked = OriginTrackedValue.of(ciphertext(SECRET), origin);
        MapPropertySource delegate = source(Map.of("app.password", tracked));

        // when
        Object value = wrap(delegate).getProperty("app.password");

        // then
        assertInstanceOf(OriginTrackedValue.class, value);
        OriginTrackedValue result = (OriginTrackedValue) value;
        assertEquals(PLAINTEXT, result.getValue());
        assertEquals(origin, result.getOrigin());
    }

    /** getOrigin 委托原配置源。 */
    @Test
    void delegatesOriginLookup() {
        // given
        Origin origin = origin(5, 9);
        OriginAwareSource delegate = new OriginAwareSource("origin-source", Map.of("app.name", "demo"), origin);

        // when
        Origin result = wrap(delegate).getOrigin("app.name");

        // then
        assertEquals(origin, result);
    }

    /** 原配置源不实现 OriginLookup 时，getOrigin 返回 null。 */
    @Test
    void returnsNullOriginWhenDelegateHasNone() {
        // given
        MapPropertySource delegate = source(Map.of("app.name", "demo"));

        // when
        Origin result = wrap(delegate).getOrigin("app.name");

        // then
        assertNull(result);
    }

    /** 同一个键多次读取只解密一次。 */
    @Test
    void decryptsEachKeyOnlyOnce() {
        // given
        AtomicInteger decryptions = new AtomicInteger();
        MapPropertySource delegate = source(Map.of("app.password", ciphertext(SECRET)));
        DecryptingPropertySource wrapper = new DecryptingPropertySource(delegate,
                decryptor(counting(decryptions)));

        // when
        Object first = wrapper.getProperty("app.password");
        Object second = wrapper.getProperty("app.password");
        Object third = wrapper.getProperty("app.password");

        // then
        assertEquals(PLAINTEXT, first);
        assertEquals(PLAINTEXT, second);
        assertEquals(PLAINTEXT, third);
        assertEquals(1, decryptions.get(), "同一键应只解密一次");
    }

    /** 明文键不进缓存：每次读取都走原配置源，不触发解密。 */
    @Test
    void doesNotDecryptPlaintextKeys() {
        // given
        AtomicInteger decryptions = new AtomicInteger();
        MapPropertySource delegate = source(Map.of("app.name", "demo"));
        DecryptingPropertySource wrapper = new DecryptingPropertySource(delegate,
                decryptor(counting(decryptions)));

        // when
        wrapper.getProperty("app.name");
        wrapper.getProperty("app.name");

        // then
        assertEquals(0, decryptions.get());
    }

    /** 预解密：源里的密文在启动时全部解一遍，后续读取命中缓存不再派生。 */
    @Test
    void preDecryptsAllCiphertexts() {
        // given
        AtomicInteger decryptions = new AtomicInteger();
        MapPropertySource delegate = source(Map.of(
                "app.password", ciphertext(SECRET),
                "app.token", ciphertext(SECRET),
                "app.name", "demo"));
        DecryptingPropertySource wrapper = new DecryptingPropertySource(delegate,
                decryptor(counting(decryptions)));

        // when
        wrapper.preDecrypt();

        // then
        assertEquals(2, decryptions.get(), "源里的两个密文都应在预解密时解一遍");
        assertEquals(PLAINTEXT, wrapper.getProperty("app.password"));
        assertEquals(PLAINTEXT, wrapper.getProperty("app.token"));
        assertEquals(2, decryptions.get(), "预解密后读取不应再派生");
    }

    /** 预解密遇到解不开的密文时抛异常，不静默跳过。 */
    @Test
    void preDecryptFailsOnUndecryptableValue() {
        // given
        // 密文用包装器不知道的密钥加密，因此解不开。
        MapPropertySource delegate = source(Map.of("app.password",
                new ConfigDecryptor(cipher, "unknown-secret", List.of())
                        .encrypt(PLAINTEXT, "unknown-secret", ALGORITHM)));
        DecryptingPropertySource wrapper = new DecryptingPropertySource(delegate, decryptor());

        // when
        assertThrows(IllegalArgumentException.class, wrapper::preDecrypt);
    }

    /** 包装非 Enumerable 的源时 getPropertyNames 返回空数组，不抛异常。 */
    @Test
    void toleratesNonEnumerableDelegate() {
        // given
        PropertySource<String> delegate = new PropertySource<>("plain", "source") {
            @Override
            public Object getProperty(String name) {
                return "app.name".equals(name) ? "demo" : null;
            }
        };

        // when
        DecryptingPropertySource wrapper = wrap(delegate);

        // then
        assertEquals(0, wrapper.getPropertyNames().length);
        assertEquals("demo", wrapper.getProperty("app.name"));
    }

    /** 包装器不是幂等的来源：再包一层会把明文当密文处理，因此扫描时靠类型识别跳过。 */
    @Test
    void isRecognizableByType() {
        // given
        MapPropertySource delegate = source(Map.of("app.name", "demo"));

        // when
        PropertySource<?> wrapper = wrap(delegate);

        // then
        assertTrue(wrapper instanceof DecryptingPropertySource);
    }

    /** 构造一个「配置文件某行某列」的来源信息。 */
    private static Origin origin(int line, int column) {
        return new TextResourceOrigin(new ClassPathResource("application.yml"),
                new TextResourceOrigin.Location(line, column));
    }

    /** 构造一个具名 MapPropertySource。 */
    private static MapPropertySource source(Map<String, Object> values) {
        return new MapPropertySource("test-source", new HashMap<>(values));
    }

    /** 生成一个带信封的密文。 */
    private String ciphertext(String secret) {
        return decryptor().encrypt(PLAINTEXT, secret, ALGORITHM);
    }

    /** 用默认密钥与默认信封构造解密器。 */
    private ConfigDecryptor decryptor() {
        return new ConfigDecryptor(cipher, SECRET, List.of());
    }

    /** 用给定算法实现构造解密器。 */
    private ConfigDecryptor decryptor(ConfigCipher algorithm) {
        return new ConfigDecryptor(algorithm, SECRET, List.of());
    }

    /** 包装一个源。 */
    private DecryptingPropertySource wrap(PropertySource<?> delegate) {
        return new DecryptingPropertySource(delegate, decryptor());
    }

    /** 包一层计数：统计解密调用次数。 */
    private ConfigCipher counting(AtomicInteger counter) {
        return new ConfigCipher() {
            @Override
            public String name() {
                return cipher.name();
            }

            @Override
            public String encrypt(String plaintext, String secret) {
                return cipher.encrypt(plaintext, secret);
            }

            @Override
            public String decrypt(String ciphertext, String secret) {
                counter.incrementAndGet();
                return cipher.decrypt(ciphertext, secret);
            }
        };
    }

    /** 实现了 OriginLookup 的可枚举配置源。 */
    private static final class OriginAwareSource extends EnumerablePropertySource<Map<String, Object>>
            implements OriginLookup<String> {

        /** 固定的来源信息。 */
        private final Origin origin;

        OriginAwareSource(String name, Map<String, Object> values, Origin origin) {
            super(name, new HashMap<>(values));
            this.origin = origin;
        }

        @Override
        public String[] getPropertyNames() {
            return getSource().keySet().toArray(new String[0]);
        }

        @Override
        public Object getProperty(String name) {
            return getSource().get(name);
        }

        @Override
        public Origin getOrigin(String name) {
            return getSource().containsKey(name) ? origin : null;
        }
    }
}
