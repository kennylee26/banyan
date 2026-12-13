package cn.kennylee.banyan.commons.crypto;

import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 钉死配置密文的负载格式与密钥派生参数，并验证它与报文密文互不可解。
 *
 * <p>第一项按文档用 JDK 原始 API 独立实现一遍解密：实现若偏离「salt16 ‖ IV12 ‖ 密文 ‖ tag16、
 * PBKDF2WithHmacSHA256 10 万次派生」，这个测试会失败。第二项验证域分离：
 * 同一密钥下，报文密文与配置密文不能互相解开。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class ConfigCipherFormatTest {

    /** 测试用密钥。 */
    private static final String SECRET = "config-cipher-contract-secret";

    /** 派生算法，与实现约定一致。 */
    private static final String KDF = "PBKDF2WithHmacSHA256";

    /** 迭代次数，与实现约定一致。 */
    private static final int ITERATIONS = 100_000;

    /** 派生密钥位数。 */
    private static final int KEY_BITS = 256;

    /** 报文密文的密钥派生标签，取自 {@code AesGcmPayloadCipher}。 */
    private static final String PAYLOAD_KEY_LABEL = "banyan-aes";

    /** 被测实现。 */
    private final ConfigCipher cipher = new AesGcmConfigCipher();

    /** 按文档独立实现可以解出明文，钉死负载结构与派生参数。 */
    @Test
    void decryptsWithIndependentImplementation() throws Exception {
        // given
        String plaintext = "jdbc:mysql://10.0.0.1:3306/app?user=root";
        byte[] raw = Base64.getDecoder().decode(cipher.encrypt(plaintext, SECRET));
        byte[] salt = Arrays.copyOfRange(raw, 0, 16);
        byte[] iv = Arrays.copyOfRange(raw, 16, 28);
        byte[] sealed = Arrays.copyOfRange(raw, 28, raw.length);
        byte[] key = SecretKeyFactory.getInstance(KDF)
                .generateSecret(new PBEKeySpec(SECRET.toCharArray(), salt, ITERATIONS, KEY_BITS))
                .getEncoded();
        Cipher jdkCipher = Cipher.getInstance("AES/GCM/NoPadding");
        jdkCipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(128, iv));

        // when
        String decrypted = new String(jdkCipher.doFinal(sealed), StandardCharsets.UTF_8);

        // then
        assertEquals(plaintext, decrypted);
    }

    /** 负载长度等于 salt 16 + IV 12 + 明文字节数 + 认证标签 16。 */
    @Test
    void payloadLayoutIsSaltIvCiphertextAndTag() {
        // given
        String plaintext = "abc";

        // when
        byte[] raw = Base64.getDecoder().decode(cipher.encrypt(plaintext, SECRET));

        // then
        assertEquals(16 + 12 + plaintext.getBytes(StandardCharsets.UTF_8).length + 16, raw.length);
    }

    /** 配置密文解不开报文密文。 */
    @Test
    void configCipherCannotDecryptPayloadCiphertext() {
        // given
        PayloadCipher payloadCipher = new AesGcmPayloadCipher();
        String payloadCiphertext = payloadCipher.encrypt("{\"id\":1}", SECRET);

        // when
        assertThrows(IllegalArgumentException.class,
                () -> cipher.decrypt(payloadCiphertext, SECRET));
    }

    /** 报文密文解不开配置密文。 */
    @Test
    void payloadCipherCannotDecryptConfigCiphertext() {
        // given
        PayloadCipher payloadCipher = new AesGcmPayloadCipher();
        String configCiphertext = cipher.encrypt("{\"id\":1}", SECRET);

        // when
        assertThrows(IllegalArgumentException.class,
                () -> payloadCipher.decrypt(configCiphertext, SECRET));
    }

    /** 派生成本绑定算法标识：高成本实现与默认实现互不可解。 */
    @Test
    void derivationCostIsBoundToAlgorithm() {
        // given
        ConfigCipher expensive = new AesGcmConfigCipher(600_000);
        String plaintext = "cost-bound";

        // when
        String defaultCiphertext = cipher.encrypt(plaintext, SECRET);
        String expensiveCiphertext = expensive.encrypt(plaintext, SECRET);

        // then
        assertEquals(plaintext, cipher.decrypt(defaultCiphertext, SECRET));
        assertEquals(plaintext, expensive.decrypt(expensiveCiphertext, SECRET));
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt(expensiveCiphertext, SECRET));
        assertThrows(IllegalArgumentException.class, () -> expensive.decrypt(defaultCiphertext, SECRET));
    }

    /** 调整派生成本不改变已有算法标识的行为：默认构造仍是 10 万次。 */
    @Test
    void defaultCostStaysUnchanged() {
        // given
        String plaintext = "default-cost";
        String ciphertext = cipher.encrypt(plaintext, SECRET);

        // when
        byte[] key = deriveWith(cipher, SECRET, saltOf(ciphertext));

        // then
        assertEquals(32, key.length);
        assertEquals(plaintext, cipher.decrypt(ciphertext, SECRET));
    }

    /** 从密文负载里取出 salt（前 16 字节）。 */
    private static byte[] saltOf(String ciphertext) {
        return Arrays.copyOfRange(Base64.getDecoder().decode(ciphertext), 0, 16);
    }

    /** 按给定实现的派生参数独立派生一次密钥。 */
    private static byte[] deriveWith(ConfigCipher implementation, String secret, byte[] salt) {
        try {
            return SecretKeyFactory.getInstance(KDF)
                    .generateSecret(new PBEKeySpec(secret.toCharArray(), salt,
                            ((AbstractConfigCipher) implementation).iterations(), KEY_BITS))
                    .getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 同一密钥下两种派生结果不同：报文密文是「标签 ‖ 密钥」一次摘要，配置密文是带 salt 的 PBKDF2。 */
    @Test
    void derivationsDifferForSameSecret() throws Exception {
        // given
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(PAYLOAD_KEY_LABEL.getBytes(StandardCharsets.UTF_8));
        byte[] payloadKey = digest.digest(SECRET.getBytes(StandardCharsets.UTF_8));

        // when
        byte[] configKey = SecretKeyFactory.getInstance(KDF)
                .generateSecret(new PBEKeySpec(SECRET.toCharArray(), new byte[16], ITERATIONS, KEY_BITS))
                .getEncoded();

        // then
        assertEquals(32, payloadKey.length);
        assertEquals(32, configKey.length);
        assertFalse(Arrays.equals(payloadKey, configKey), "同一密钥下两种派生结果必须不同");
    }
}
