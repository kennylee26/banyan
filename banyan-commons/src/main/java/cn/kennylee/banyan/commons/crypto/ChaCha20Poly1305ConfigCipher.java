package cn.kennylee.banyan.commons.crypto;

import javax.crypto.spec.IvParameterSpec;
import java.security.spec.AlgorithmParameterSpec;

/**
 * 基于 JDK 原生 ChaCha20-Poly1305 的配置密文实现。
 *
 * <p>密钥派生与负载结构与 {@link AesGcmConfigCipher} 完全一致，只有 JCE 变换不同。
 * 它的存在让「算法可替换」成为可验证的事实，而不是单实现接口。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class ChaCha20Poly1305ConfigCipher extends AbstractConfigCipher {

    /** 算法标识。 */
    public static final String NAME = "chacha20-poly1305";

    /** JCE 变换名。 */
    private static final String TRANSFORMATION = "ChaCha20-Poly1305";

    /** JCE 密钥算法名。 */
    private static final String KEY_ALGORITHM = "ChaCha20";

    /** 用默认派生成本构造。 */
    public ChaCha20Poly1305ConfigCipher() {
        super();
    }

    /**
     * 用指定派生成本构造。
     *
     * <p>调整成本时用新的算法标识发布，不改已有标识的派生参数，旧密文照常可解。</p>
     *
     * @param iterations 派生迭代次数，必须为正
     */
    public ChaCha20Poly1305ConfigCipher(int iterations) {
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
        return new IvParameterSpec(iv);
    }
}
