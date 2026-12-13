package cn.kennylee.banyan.commons.crypto;

import javax.crypto.spec.GCMParameterSpec;
import java.security.spec.AlgorithmParameterSpec;

/**
 * 基于 JDK 原生 AES-256-GCM 的配置密文实现，本库默认算法。
 *
 * <p>密钥由 {@code PBKDF2WithHmacSHA256} 派生，每个密文一个随机 salt；负载为
 * {@code Base64(salt16 ‖ IV12 ‖ 密文 ‖ tag16)}。同一明文每次密文不同，篡改任一字节即认证失败。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class AesGcmConfigCipher extends AbstractConfigCipher {

    /** 算法标识。 */
    public static final String NAME = "aes-gcm";

    /** JCE 变换名。 */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /** JCE 密钥算法名。 */
    private static final String KEY_ALGORITHM = "AES";

    /** 用默认派生成本构造。 */
    public AesGcmConfigCipher() {
        super();
    }

    /**
     * 用指定派生成本构造。
     *
     * <p>调整成本时用新的算法标识发布，不改已有标识的派生参数，旧密文照常可解。</p>
     *
     * @param iterations 派生迭代次数，必须为正
     */
    public AesGcmConfigCipher(int iterations) {
        super(iterations);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    String transformation() {
        return TRANSFORMATION;
    }

    @Override
    String keyAlgorithm() {
        return KEY_ALGORITHM;
    }

    @Override
    AlgorithmParameterSpec parameterSpec(byte[] iv) {
        return new GCMParameterSpec(TAG_BITS, iv);
    }
}
