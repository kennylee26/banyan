package cn.kennylee.banyan.spring.configencryption;

import org.junit.jupiter.api.Test;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 信封形状判断的一致性测试：扫描器、严格模式与解密器必须用同一套判据。
 *
 * <p>三处曾各写一份，其中严格模式少了长度判断，导致 {@code BE()} 被判成密文。
 * 收敛后统一走 {@code ConfigDecryptor.isCiphertext}，这里逐个边界值钉住。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class EnvelopeShapeTest {

    /** 默认前缀。 */
    private static final String PREFIX = "BE(";

    /** 解密器：只借它的形状判断，不解密。 */
    private final ConfigDecryptor decryptor = new ConfigDecryptor(
            ConfigDecryptor.builtInCiphers(), PREFIX, ConfigEncryptionProperties.CIPHER_SUFFIX,
            "irrelevant-secret", List.of());

    /** 完整信封被三处一致识别为密文。 */
    @Test
    void fullEnvelopeIsCiphertextEverywhere() {
        // given
        String value = "BE(aes-gcm:AAAA)";

        // when
        boolean byDecryptor = decryptor.isCiphertext(value);
        boolean byScanner = ConfigSourceScanner.hasCiphertext(environmentWith("k", value), PREFIX);

        // then
        assertTrue(byDecryptor);
        assertTrue(byScanner);
        assertFalse(StrictMode.isPlaintext(value, PREFIX), "严格模式应判为已加密");
    }

    /** 空信封 BE() 不是密文：长度不足，三处必须一致。 */
    @Test
    void emptyEnvelopeIsNotCiphertext() {
        // given
        String value = "BE()";

        // when
        boolean byDecryptor = decryptor.isCiphertext(value);
        boolean byScanner = ConfigSourceScanner.hasCiphertext(environmentWith("k", value), PREFIX);

        // then
        assertFalse(byDecryptor, "BE() 长度不足，不是密文");
        assertFalse(byScanner, "BE() 不应让扫描器认为存在密文");
        assertTrue(StrictMode.isPlaintext(value, PREFIX), "严格模式应把 BE() 判为明文");
    }

    /** 只有前缀没有后缀：不是密文。 */
    @Test
    void prefixOnlyIsNotCiphertext() {
        // given
        String value = "BE(aes-gcm:AAAA";

        // when
        boolean byDecryptor = decryptor.isCiphertext(value);
        boolean byScanner = ConfigSourceScanner.hasCiphertext(environmentWith("k", value), PREFIX);

        // then
        assertFalse(byDecryptor);
        assertFalse(byScanner);
        assertTrue(StrictMode.isPlaintext(value, PREFIX));
    }

    /** 只有后缀没有前缀：不是密文。 */
    @Test
    void suffixOnlyIsNotCiphertext() {
        // given
        String value = "aes-gcm:AAAA)";

        // when
        boolean byDecryptor = decryptor.isCiphertext(value);
        boolean byScanner = ConfigSourceScanner.hasCiphertext(environmentWith("k", value), PREFIX);

        // then
        assertFalse(byDecryptor);
        assertFalse(byScanner);
        assertTrue(StrictMode.isPlaintext(value, PREFIX));
    }

    /** 其它库的包裹形式：不是密文。 */
    @Test
    void foreignWrapperIsNotCiphertext() {
        // given
        String value = "ENC(AAAA)";

        // when
        boolean byDecryptor = decryptor.isCiphertext(value);
        boolean byScanner = ConfigSourceScanner.hasCiphertext(environmentWith("k", value), PREFIX);

        // then
        assertFalse(byDecryptor);
        assertFalse(byScanner);
        assertTrue(StrictMode.isPlaintext(value, PREFIX));
    }

    /** 首尾空白不影响判断。 */
    @Test
    void surroundingWhitespaceIsIgnored() {
        // given
        String value = "  BE(aes-gcm:AAAA)  ";

        // when
        boolean byDecryptor = decryptor.isCiphertext(value);
        boolean byScanner = ConfigSourceScanner.hasCiphertext(environmentWith("k", value), PREFIX);

        // then
        assertTrue(byDecryptor);
        assertTrue(byScanner);
        assertFalse(StrictMode.isPlaintext(value, PREFIX));
    }

    /** 带来源信息的值与裸字符串判断一致。 */
    @Test
    void originTrackedValueMatchesPlainString() {
        // given
        String ciphertext = "BE(aes-gcm:AAAA)";
        String empty = "BE()";

        // when
        boolean trackedFull = ConfigSourceScanner.hasCiphertext(
                environmentWith("k", OriginTrackedValue.of(ciphertext)), PREFIX);
        boolean trackedEmpty = ConfigSourceScanner.hasCiphertext(
                environmentWith("k", OriginTrackedValue.of(empty)), PREFIX);

        // then
        assertTrue(trackedFull);
        assertFalse(trackedEmpty);
        assertFalse(StrictMode.isPlaintext(OriginTrackedValue.of(ciphertext), PREFIX));
        assertTrue(StrictMode.isPlaintext(OriginTrackedValue.of(empty), PREFIX));
    }

    /** 自定义前缀时三处仍一致。 */
    @Test
    void customPrefixIsHonouredEverywhere() {
        // given
        String customPrefix = "SEC(";
        String value = "SEC(aes-gcm:AAAA)";
        ConfigDecryptor custom = new ConfigDecryptor(ConfigDecryptor.builtInCiphers(), customPrefix,
                ConfigEncryptionProperties.CIPHER_SUFFIX, "irrelevant-secret", List.of());

        // when
        boolean byDecryptor = custom.isCiphertext(value);
        boolean byScanner = ConfigSourceScanner.hasCiphertext(environmentWith("k", value), customPrefix);

        // then
        assertTrue(byDecryptor);
        assertTrue(byScanner);
        assertFalse(StrictMode.isPlaintext(value, customPrefix));
        assertFalse(decryptor.isCiphertext(value), "默认前缀的解密器不应识别自定义前缀");
    }

    /** 非字符串值三处都不当作密文。 */
    @Test
    void nonStringValueIsNotCiphertext() {
        // given
        Integer number = 8080;

        // when
        boolean byScanner = ConfigSourceScanner.hasCiphertext(environmentWith("k", number), PREFIX);

        // then
        assertFalse(byScanner);
        assertTrue(StrictMode.isPlaintext(number, PREFIX), "非字符串没有明文可言，判为明文不告警");
    }

    /** 构造一个带单个键的环境。 */
    private static ConfigurableEnvironment environmentWith(String key, Object value) {
        StandardEnvironment environment = new StandardEnvironment();
        Map<String, Object> values = new HashMap<>();
        values.put(key, value);
        environment.getPropertySources().addFirst(new MapPropertySource("shape-test", values));
        return environment;
    }

    /** 断言三个判断入口存在且可用（防止收敛时被误删）。 */
    @Test
    void allThreeEntryPointsExist() {
        // when
        boolean decryptorEntry = decryptor.isCiphertext("BE(x:y)");
        boolean scannerEntry = ConfigSourceScanner.hasCiphertext(environmentWith("k", "plain"), PREFIX);
        boolean strictEntry = StrictMode.isPlaintext("plain", PREFIX);

        // then
        assertTrue(decryptorEntry);
        assertFalse(scannerEntry);
        assertTrue(strictEntry);
        assertEquals(PREFIX, ConfigEncryptionProperties.DEFAULT_CIPHER_PREFIX);
    }
}
