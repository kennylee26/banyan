package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher;
import cn.kennylee.banyan.commons.crypto.ConfigCipher;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 换密钥测试：当前密钥解不开时依次试旧密钥，密文格式不变。
 *
 * <p>轮换三步且不停机：加入新密钥并把旧密钥移入列表 → 重新生成密文 → 从列表移除旧密钥。
 * 这里验证每一步的行为。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class KeyRotationTest {

    /** 旧密钥。 */
    private static final String OLD_SECRET = "correct-horse-battery-staple-old-h8vfn4c2";

    /** 新密钥。 */
    private static final String NEW_SECRET = "correct-horse-battery-staple-new-9x1a2k7d";

    /** 测试用明文。 */
    private static final String PLAINTEXT = "jdbc:mysql://10.0.0.1:3306/app";

    /** 测试用算法标识。 */
    private static final String ALGORITHM = "aes-gcm";

    /** 算法实现。 */
    private final ConfigCipher cipher = new AesGcmConfigCipher();

    /** 用当前密钥生成的密文能一次解出。 */
    @Test
    void currentSecretDecryptsNewCiphertext() {
        // given
        ConfigDecryptor decryptor = new ConfigDecryptor(cipher, NEW_SECRET, List.of(OLD_SECRET));
        String ciphertext = decryptor.encrypt(PLAINTEXT, NEW_SECRET, ALGORITHM);

        // when
        String decrypted = decryptor.decrypt(ciphertext);

        // then
        assertEquals(PLAINTEXT, decrypted);
    }

    /** 旧密钥列表能解旧密文。 */
    @Test
    void previousSecretDecryptsOldCiphertext() {
        // given
        ConfigDecryptor decryptor = new ConfigDecryptor(cipher, NEW_SECRET, List.of(OLD_SECRET));
        String ciphertext = decryptor.encrypt(PLAINTEXT, OLD_SECRET, ALGORITHM);

        // when
        String decrypted = decryptor.decrypt(ciphertext);

        // then
        assertEquals(PLAINTEXT, decrypted);
    }

    /** 旧密钥列表为空时行为不变：当前密钥解不开就失败。 */
    @Test
    void failsWithoutPreviousSecrets() {
        // given
        ConfigDecryptor decryptor = new ConfigDecryptor(cipher, NEW_SECRET, List.of());
        String ciphertext = decryptor.encrypt(PLAINTEXT, OLD_SECRET, ALGORITHM);

        // when
        assertThrows(IllegalArgumentException.class, () -> decryptor.decrypt(ciphertext));
    }

    /** 旧密钥已从列表移除后，旧密文失败。 */
    @Test
    void failsAfterPreviousSecretRemoved() {
        // given
        ConfigDecryptor decryptor = new ConfigDecryptor(cipher, NEW_SECRET, List.of());
        String ciphertext = decryptor.encrypt(PLAINTEXT, OLD_SECRET, ALGORITHM);

        // when
        assertThrows(IllegalArgumentException.class, () -> decryptor.decrypt(ciphertext));
    }

    /** 多个旧密钥按顺序尝试。 */
    @Test
    void triesPreviousSecretsInOrder() {
        // given
        String oldest = "correct-horse-battery-staple-oldest-3c5d9e1f";
        ConfigDecryptor decryptor = new ConfigDecryptor(cipher, NEW_SECRET, List.of(OLD_SECRET, oldest));
        String ciphertext = decryptor.encrypt(PLAINTEXT, oldest, ALGORITHM);

        // when
        String decrypted = decryptor.decrypt(ciphertext);

        // then
        assertEquals(PLAINTEXT, decrypted);
    }

    /** 轮换不改变密文格式：旧密文与新密文是同一种信封。 */
    @Test
    void rotationKeepsCiphertextFormat() {
        // given
        ConfigDecryptor decryptor = new ConfigDecryptor(cipher, NEW_SECRET, List.of(OLD_SECRET));
        String oldCiphertext = decryptor.encrypt(PLAINTEXT, OLD_SECRET, ALGORITHM);
        String newCiphertext = decryptor.encrypt(PLAINTEXT, NEW_SECRET, ALGORITHM);

        // when
        String oldHeader = oldCiphertext.substring(0, oldCiphertext.indexOf(':') + 1);
        String newHeader = newCiphertext.substring(0, newCiphertext.indexOf(':') + 1);

        // then
        assertEquals(PLAINTEXT, decryptor.decrypt(oldCiphertext));
        assertEquals(PLAINTEXT, decryptor.decrypt(newCiphertext));
        assertEquals("BE(" + ALGORITHM + ":", oldHeader);
        assertEquals(oldHeader, newHeader);
    }

    /** 旧密钥列表里只存名字：配置里出现密钥值时不被当作旧密钥。 */
    @Test
    void previousListHoldsNamesOnly() {
        // given
        ConfigEncryptionProperties properties = new ConfigEncryptionProperties(true, "BE(",
                "banyan.encrypt.password", "BANYAN_ENCRYPT_PASSWORD", null,
                List.of("OLD_KEY_1", "OLD_KEY_2"), false,
                ConfigEncryptionProperties.DEFAULT_SENSITIVE_KEYS);
        Map<String, String> environment = Map.of("OLD_KEY_1", OLD_SECRET, "OLD_KEY_2", NEW_SECRET);

        // when
        List<String> previous = KeySource.previous(properties, environment);

        // then
        assertEquals(List.of(OLD_SECRET, NEW_SECRET), previous);
        assertFalse(properties.getPreviousPasswordEnvs().contains(OLD_SECRET));
        assertTrue(properties.getPreviousPasswordEnvs().contains("OLD_KEY_1"));
    }

    /** 旧密钥环境变量未设置时被忽略，不影响当前密钥解密。 */
    @Test
    void missingPreviousSecretIsIgnored() {
        // given
        ConfigEncryptionProperties properties = new ConfigEncryptionProperties(true, "BE(",
                "banyan.encrypt.password", "BANYAN_ENCRYPT_PASSWORD", null,
                List.of("MISSING_KEY"), false, ConfigEncryptionProperties.DEFAULT_SENSITIVE_KEYS);

        // when
        List<String> previous = KeySource.previous(properties, Map.of());

        // then
        assertTrue(previous.isEmpty());
    }

    /** 全部密钥都解不开时失败，不降级为密文原值。 */
    @Test
    void failsWhenNoSecretMatches() {
        // given
        ConfigDecryptor decryptor = new ConfigDecryptor(cipher, NEW_SECRET, List.of(OLD_SECRET));
        String ciphertext = decryptor.encrypt(PLAINTEXT, "correct-horse-battery-staple-unmatched-5t2k8w4m", ALGORITHM);

        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> decryptor.decrypt(ciphertext));

        // then
        assertFalse(error.getMessage().contains(ciphertext));
        assertFalse(error.getMessage().contains(NEW_SECRET));
        assertFalse(error.getMessage().contains(OLD_SECRET));
    }
}
