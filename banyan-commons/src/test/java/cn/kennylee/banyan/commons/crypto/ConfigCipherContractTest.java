package cn.kennylee.banyan.commons.crypto;

import cn.kennylee.banyan.commons.error.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 配置密文算法 Provider 的契约测试：每个实现都必须通过同一套用例。
 *
 * <p>只断言外部可观察行为（加密、解密、失败），不触碰实现内部结构；
 * 密文格式与派生参数由 {@code ConfigCipherFormatTest} 与独立实现测试另行钉死。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
abstract class ConfigCipherContractTest {

    /** 测试用密钥。 */
    static final String SECRET = "config-cipher-contract-secret";

    /** 负载最小长度：salt 16 字节 + IV 12 字节 + 认证标签 16 字节。 */
    private static final int MIN_PAYLOAD_BYTES = 44;

    /** 被测实现。 */
    private final ConfigCipher cipher = cipher();

    /** 构造被测实现。 */
    abstract ConfigCipher cipher();

    /** 期望的算法标识。 */
    abstract String expectedName();

    @BeforeEach
    void fixLocale() {
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void resetLocale() {
        Messages.setLocale(Locale.getDefault());
    }

    /** 算法标识与实现约定的一致。 */
    @Test
    void exposesAlgorithmName() {
        // when
        String name = cipher.name();

        // then
        assertEquals(expectedName(), name);
    }

    /** 加密后可解回明文。 */
    @Test
    void roundTripsPlaintext() {
        // given
        String plaintext = "jdbc:mysql://10.0.0.1:3306/app?user=root";

        // when
        String encrypted = cipher.encrypt(plaintext, SECRET);

        // then
        assertNotEquals(plaintext, encrypted);
        assertEquals(plaintext, cipher.decrypt(encrypted, SECRET));
    }

    /** 每次加密使用随机 salt 与 IV，同一明文密文不同且都能解回。 */
    @Test
    void producesDifferentCiphertextForSamePlaintext() {
        // given
        String plaintext = "{\"id\":1}";

        // when
        String first = cipher.encrypt(plaintext, SECRET);
        String second = cipher.encrypt(plaintext, SECRET);

        // then
        assertNotEquals(first, second);
        assertEquals(plaintext, cipher.decrypt(first, SECRET));
        assertEquals(plaintext, cipher.decrypt(second, SECRET));
    }

    /** 密文自包含：换一个全新实例也能解出明文，不依赖任何外部保存的 salt 或 IV。 */
    @Test
    void ciphertextIsSelfContained() {
        // given
        String plaintext = "self-contained";
        String encrypted = cipher.encrypt(plaintext, SECRET);

        // when
        String decrypted = cipher().decrypt(encrypted, SECRET);

        // then
        assertEquals(plaintext, decrypted);
    }

    /** 中文与 emoji 往返一致。 */
    @Test
    void roundTripsUtf8Text() {
        // given
        String plaintext = "订单：榕树 🌳";

        // when
        String decrypted = cipher.decrypt(cipher.encrypt(plaintext, SECRET), SECRET);

        // then
        assertEquals(plaintext, decrypted);
    }

    /** 空串可以加密与解密，不会被当作 null。 */
    @Test
    void roundTripsEmptyString() {
        // when
        String encrypted = cipher.encrypt("", SECRET);

        // then
        assertFalse(encrypted.isEmpty());
        assertEquals("", cipher.decrypt(encrypted, SECRET));
    }

    /** null 输入原样返回。 */
    @Test
    void keepsNullAsNull() {
        // when
        String encrypted = cipher.encrypt(null, SECRET);
        String decrypted = cipher.decrypt(null, SECRET);

        // then
        assertNull(encrypted);
        assertNull(decrypted);
    }

    /** 密钥为 null、空串或纯空白时立即失败。 */
    @Test
    void rejectsBlankSecret() {
        // when
        assertThrows(IllegalArgumentException.class, () -> cipher.encrypt("{}", null));
        assertThrows(IllegalArgumentException.class, () -> cipher.encrypt("{}", ""));
        assertThrows(IllegalArgumentException.class, () -> cipher.encrypt("{}", "   "));
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt("AAAA", null));
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt("AAAA", ""));
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt("AAAA", "   "));
    }

    /** 密钥校验先于 null 输入处理：明文与密钥同时无效时抛异常，不返回 null。 */
    @Test
    void validatesSecretBeforeNullInput() {
        // when
        assertThrows(IllegalArgumentException.class, () -> cipher.encrypt(null, null));
        assertThrows(IllegalArgumentException.class, () -> cipher.encrypt(null, ""));
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt(null, "   "));

        // then
        assertNull(cipher.encrypt(null, SECRET), "密钥有效且明文为 null 时返回 null");
        assertNull(cipher.decrypt(null, SECRET), "密钥有效且密文为 null 时返回 null");
    }

    /** 篡改任意字节后解密失败。 */
    @Test
    void rejectsTamperedCiphertext() {
        // given
        byte[] raw = Base64.getDecoder().decode(cipher.encrypt("{\"id\":1}", SECRET));
        raw[raw.length - 1] ^= 1;
        String tampered = Base64.getEncoder().encodeToString(raw);

        // when
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt(tampered, SECRET));
    }

    /** 错误密钥无法解密。 */
    @Test
    void rejectsWrongSecret() {
        // given
        String encrypted = cipher.encrypt("{\"id\":1}", SECRET);

        // when
        assertThrows(IllegalArgumentException.class,
                () -> cipher.decrypt(encrypted, "another-secret"));
    }

    /** 非法 Base64 被拒绝。 */
    @Test
    void rejectsMalformedBase64() {
        // when
        assertThrows(IllegalArgumentException.class,
                () -> cipher.decrypt("not-base64!!", SECRET));
    }

    /** 长度不足的负载被拒绝。 */
    @Test
    void rejectsTooShortPayload() {
        // given
        String tooShort = Base64.getEncoder()
                .encodeToString(new byte[MIN_PAYLOAD_BYTES - 1]);

        // when
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt(tooShort, SECRET));
    }

    /** 失败信息不泄漏密钥，也不泄漏明文。 */
    @Test
    void failureMessageOmitsSecretAndPlaintext() {
        // given
        String plaintext = "leak-probe-plaintext";
        String encrypted = cipher.encrypt(plaintext, SECRET);

        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> cipher.decrypt(encrypted, "wrong-secret"));

        // then
        assertFalse(error.getMessage().contains(SECRET), "失败信息不应包含密钥");
        assertFalse(error.getMessage().contains("wrong-secret"), "失败信息不应包含传入的密钥");
        assertFalse(error.getMessage().contains(plaintext), "失败信息不应包含明文");
    }

    /** 失败时不降级为原始密文、空串或 null。 */
    @Test
    void failureDoesNotDegradeToRawValue() {
        // given
        String tampered = Base64.getEncoder().encodeToString(new byte[MIN_PAYLOAD_BYTES]);

        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> cipher.decrypt(tampered, SECRET));

        // then
        assertTrue(error.getMessage() != null && !error.getMessage().isEmpty());
        assertNotEquals(tampered, error.getMessage());
    }

    /** 密文是可直接放进配置文件的文本：合法 Base64，且不含换行。 */
    @Test
    void payloadIsSingleLineBase64() {
        // when
        String encrypted = cipher.encrypt("line-probe", SECRET);

        // then
        assertFalse(encrypted.contains("\n"), "密文不应含换行");
        assertFalse(encrypted.contains("\r"), "密文不应含回车");
        assertEquals(encrypted, Base64.getEncoder().encodeToString(
                Base64.getDecoder().decode(encrypted)), "密文应是规范 Base64");
        assertTrue(encrypted.getBytes(StandardCharsets.UTF_8).length > 0);
    }
}
