package cn.kennylee.banyan.commons.crypto;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import cn.kennylee.banyan.commons.util.Strings;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Base64;

/**
 * 配置密文实现的公共骨架：PBKDF2 密钥派生、随机 salt 与 IV、负载拼装。
 *
 * <p>负载格式固定为 {@code Base64(salt ‖ IV ‖ 密文 ‖ 认证标签)}：salt 与 IV 随密文保存，
 * 解密不需要任何外部上下文。派生参数由子类通过算法标识绑定，外部配置改不了。</p>
 *
 * <p>包内私有，不属于公开 API。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
abstract class AbstractConfigCipher implements ConfigCipher {

    /** 派生算法。 */
    private static final String KEY_DERIVATION_ALGORITHM = "PBKDF2WithHmacSHA256";

    /** 默认派生迭代次数。绑定算法标识：调整成本时新增标识，不改已有标识的参数。 */
    static final int DEFAULT_ITERATIONS = 100_000;

    /** 派生密钥位数。 */
    private static final int KEY_BITS = 256;

    /** salt 字节数。 */
    static final int SALT_BYTES = 16;

    /** IV 字节数。 */
    static final int IV_BYTES = 12;

    /** 认证标签位数。 */
    static final int TAG_BITS = 128;

    /** 负载最小长度：salt + IV + 认证标签。 */
    static final int MIN_PAYLOAD_BYTES = SALT_BYTES + IV_BYTES + TAG_BITS / 8;

    /** 安全随机数。 */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 本实现的派生迭代次数。 */
    private final int iterations;

    /** 用默认派生成本构造。 */
    AbstractConfigCipher() {
        this(DEFAULT_ITERATIONS);
    }

    /**
     * 用指定派生成本构造。
     *
     * @param iterations 派生迭代次数，必须为正
     */
    AbstractConfigCipher(int iterations) {
        if (iterations <= 0) {
            throw new IllegalArgumentException("派生迭代次数必须为正，当前为 " + iterations);
        }
        this.iterations = iterations;
    }

    /**
     * 本实现的派生迭代次数。
     *
     * @return 迭代次数
     */
    int iterations() {
        return iterations;
    }

    /** JCE 变换名。 */
    abstract String transformation();

    /** JCE 密钥算法名。 */
    abstract String keyAlgorithm();

    /** 由 IV 构造算法参数。 */
    abstract AlgorithmParameterSpec parameterSpec(byte[] iv);

    @Override
    public String encrypt(String plaintext, String secret) {
        requireSecret(secret);
        if (plaintext == null) {
            return null;
        }
        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        RANDOM.nextBytes(salt);
        RANDOM.nextBytes(iv);
        byte[] key = deriveKey(secret, salt, iterations);
        try {
            Cipher cipher = Cipher.getInstance(transformation());
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, keyAlgorithm()), parameterSpec(iv));
            byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[SALT_BYTES + IV_BYTES + sealed.length];
            System.arraycopy(salt, 0, payload, 0, SALT_BYTES);
            System.arraycopy(iv, 0, payload, SALT_BYTES, IV_BYTES);
            System.arraycopy(sealed, 0, payload, SALT_BYTES + IV_BYTES, sealed.length);
            return Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(transformation() + " is required by the JDK", e);
        }
    }

    @Override
    public String decrypt(String ciphertext, String secret) {
        requireSecret(secret);
        if (ciphertext == null) {
            return null;
        }
        // 先做便宜的校验，再付派生的成本：非法负载不必派生密钥。
        byte[] payload = decode(ciphertext);
        if (payload.length < MIN_PAYLOAD_BYTES) {
            throw invalid(null);
        }
        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        System.arraycopy(payload, 0, salt, 0, SALT_BYTES);
        System.arraycopy(payload, SALT_BYTES, iv, 0, IV_BYTES);
        byte[] key = deriveKey(secret, salt, iterations);
        try {
            Cipher cipher = Cipher.getInstance(transformation());
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, keyAlgorithm()), parameterSpec(iv));
            byte[] plaintext = cipher.doFinal(payload, SALT_BYTES + IV_BYTES,
                    payload.length - SALT_BYTES - IV_BYTES);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw invalid(e);
        }
    }

    /** 密钥为 null、空串或纯空白时立即失败——先于任何 null 输入处理。 */
    private static void requireSecret(String secret) {
        if (Strings.isBlank(secret)) {
            throw new IllegalArgumentException(Messages.get(ErrorCode.CONFIG_CIPHER_KEY_REQUIRED));
        }
    }

    /** 派生 32 字节密钥。 */
    private static byte[] deriveKey(String secret, byte[] salt, int iterations) {
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(KEY_DERIVATION_ALGORITHM);
            PBEKeySpec spec = new PBEKeySpec(secret.toCharArray(), salt, iterations, KEY_BITS);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(KEY_DERIVATION_ALGORITHM + " is required by the JDK", e);
        }
    }

    /** 解析 Base64，失败时统一转换为解密失败。 */
    private static byte[] decode(String ciphertext) {
        try {
            return Base64.getDecoder().decode(ciphertext);
        } catch (IllegalArgumentException e) {
            throw invalid(e);
        }
    }

    /** 构造脱敏的解密失败异常：不含密钥，也不含明文。 */
    private static IllegalArgumentException invalid(Throwable cause) {
        return new IllegalArgumentException(Messages.get(ErrorCode.CONFIG_CIPHER_DECRYPT_FAILED), cause);
    }
}
