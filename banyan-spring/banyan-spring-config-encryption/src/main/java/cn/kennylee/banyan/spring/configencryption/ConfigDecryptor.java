package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher;
import cn.kennylee.banyan.commons.crypto.ChaCha20Poly1305ConfigCipher;
import cn.kennylee.banyan.commons.crypto.ConfigCipher;
import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 密文解密器：识别信封、按算法标识选实现、依次试当前密钥与旧密钥。
 *
 * <p>信封形如 {@code <前缀><算法标识>:<Base64 负载><后缀>}，例如 {@code BE(aes-gcm:AbC...)}。
 * 算法标识写在密文里，所以不同算法的密文可以共存；换算法不破坏旧密文。</p>
 *
 * <p>解密顺序：当前密钥 → 旧密钥列表。全部失败时抛 {@link IllegalArgumentException}，
 * 绝不降级为原始密文字符串。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class ConfigDecryptor {

    /** 算法标识与负载之间的分隔符。 */
    private static final char ALGORITHM_SEPARATOR = ':';

    /** 内置算法实现，按算法标识索引。 */
    private static final Map<String, ConfigCipher> BUILT_IN = Map.of(
            AesGcmConfigCipher.NAME, new AesGcmConfigCipher(),
            ChaCha20Poly1305ConfigCipher.NAME, new ChaCha20Poly1305ConfigCipher());

    /** 密文前缀。 */
    private final String prefix;

    /** 密文后缀。 */
    private final String suffix;

    /** 算法实现表。 */
    private final Map<String, ConfigCipher> ciphers;

    /** 当前密钥；为 null 表示取不到密钥。 */
    private final String currentSecret;

    /** 旧密钥列表。 */
    private final List<String> previousSecrets;

    /**
     * 用单个算法实现构造解密器。
     *
     * @param cipher          算法实现
     * @param currentSecret   当前密钥，可为 null
     * @param previousSecrets 旧密钥列表
     */
    ConfigDecryptor(ConfigCipher cipher, String currentSecret, List<String> previousSecrets) {
        this(Map.of(cipher.name(), cipher), ConfigEncryptionProperties.DEFAULT_CIPHER_PREFIX,
                ConfigEncryptionProperties.CIPHER_SUFFIX, currentSecret, previousSecrets);
    }

    /**
     * 用自定义算法表构造解密器。
     *
     * <p>使用方提供自己的 {@link ConfigCipher} 实现时用它接入：算法标识取 {@code name()}，
     * 密文里的算法标识决定用哪个实现，内置实现不在表里就不会介入。</p>
     *
     * @param ciphers         算法实现表，键为算法标识
     * @param prefix          密文前缀
     * @param suffix          密文后缀
     * @param currentSecret   当前密钥，可为 null
     * @param previousSecrets 旧密钥列表
     */
    public ConfigDecryptor(Map<String, ConfigCipher> ciphers, String prefix, String suffix,
                           String currentSecret, List<String> previousSecrets) {
        this.ciphers = Map.copyOf(ciphers);
        this.prefix = prefix;
        this.suffix = suffix;
        this.currentSecret = currentSecret;
        this.previousSecrets = List.copyOf(previousSecrets);
    }

    /**
     * 判断一个值是否是密文。
     *
     * @param value 配置值，可为 null
     * @return 是密文时为 true
     */
    boolean isCiphertext(String value) {
        return matchesEnvelope(value, prefix, suffix);
    }

    /**
     * 信封形状判断：被前缀与后缀包裹，且中间非空。
     *
     * <p>全模块唯一的形状判据——扫描器、严格模式与本类都走这里，
     * 避免三处各写一份时漏掉长度判断（曾把 {@code BE()} 这样的空信封误判成密文）。</p>
     *
     * @param value  配置值，可为 null
     * @param prefix 密文前缀
     * @param suffix 密文后缀
     * @return 形如密文时为 true
     */
    static boolean matchesEnvelope(String value, String prefix, String suffix) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        if (!trimmed.startsWith(prefix) || !trimmed.endsWith(suffix)) {
            return false;
        }
        // 前缀之后必须是固定的左括号，结尾是固定的右括号，中间非空。
        int open = prefix.length();
        int close = trimmed.length() - suffix.length();
        return close > open + ConfigEncryptionProperties.CIPHER_OPEN.length()
                && trimmed.startsWith(ConfigEncryptionProperties.CIPHER_OPEN, open);
    }

    /**
     * 解密一个密文值。
     *
     * @param value 密文值
     * @return 明文
     * @throws IllegalArgumentException 取不到密钥、算法标识未知、格式非法或全部密钥都解不开
     */
    String decrypt(String value) {
        String trimmed = value.trim();
        int open = prefix.length();
        if (!trimmed.startsWith(ConfigEncryptionProperties.CIPHER_OPEN, open)) {
            throw invalid();
        }
        String body = trimmed.substring(open + ConfigEncryptionProperties.CIPHER_OPEN.length(),
                trimmed.length() - suffix.length());
        int separator = body.indexOf(ALGORITHM_SEPARATOR);
        if (separator <= 0 || separator == body.length() - 1) {
            throw invalid();
        }
        String algorithm = body.substring(0, separator);
        String payload = body.substring(separator + 1);
        ConfigCipher cipher = ciphers.get(algorithm);
        if (cipher == null) {
            throw new IllegalArgumentException(
                    Messages.get(ErrorCode.CONFIG_CIPHER_UNKNOWN_ALGORITHM, algorithm));
        }
        for (String secret : candidateSecrets()) {
            try {
                return cipher.decrypt(payload, secret);
            } catch (IllegalArgumentException e) {
                // 当前密钥解不开，换下一个；全部失败后统一抛脱敏异常。
            }
        }
        throw invalid();
    }

    /**
     * 当前密钥与旧密钥的尝试顺序；取不到任何密钥时抛异常。
     *
     * @return 候选密钥
     * @throws IllegalArgumentException 取不到任何密钥
     */
    private List<String> candidateSecrets() {
        List<String> candidates = new ArrayList<>();
        if (currentSecret != null && !currentSecret.isBlank()) {
            candidates.add(currentSecret);
        }
        for (String previous : previousSecrets) {
            if (previous != null && !previous.isBlank() && !previous.equals(currentSecret)) {
                candidates.add(previous);
            }
        }
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException(Messages.get(ErrorCode.CONFIG_CIPHER_KEY_REQUIRED));
        }
        return candidates;
    }

    /**
     * 加密一个明文值，产出与运行时一致的信封。供生成器与测试复用。
     *
     * @param plaintext 明文
     * @param secret    密钥
     * @param algorithm 算法标识
     * @return 完整密文
     * @throws IllegalArgumentException 算法标识未知
     */
    String encrypt(String plaintext, String secret, String algorithm) {
        ConfigCipher cipher = ciphers.get(algorithm);
        if (cipher == null) {
            throw new IllegalArgumentException(
                    Messages.get(ErrorCode.CONFIG_CIPHER_UNKNOWN_ALGORITHM, algorithm));
        }
        return prefix + ConfigEncryptionProperties.CIPHER_OPEN + algorithm + ALGORITHM_SEPARATOR
                + cipher.encrypt(plaintext, secret) + suffix;
    }

    /** 构造脱敏的解密失败异常：不含密钥，也不含密文或明文。 */
    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException(Messages.get(ErrorCode.CONFIG_CIPHER_DECRYPT_FAILED));
    }

    /** 内置算法实现表，供模块装配复用。 */
    static Map<String, ConfigCipher> builtInCiphers() {
        return new HashMap<>(BUILT_IN);
    }
}
