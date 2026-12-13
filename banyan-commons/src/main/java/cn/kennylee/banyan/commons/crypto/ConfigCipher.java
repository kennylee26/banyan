package cn.kennylee.banyan.commons.crypto;

/**
 * 配置密文算法扩展点：加密配置文件里要落盘的敏感值，解密时还原。
 *
 * <p>窄接口，只暴露「任何实现都能兑现」的三件事：算法标识、加密、解密。
 * 派生参数（迭代次数、salt 长度、负载结构）由实现自行持有，不通过本接口配置，
 * 也不由外部配置改变——密文里带着算法标识，换成本用另一个标识。</p>
 *
 * <p>与报文加密的 {@link PayloadCipher} 是两个独立扩展点：报文密文面向单次请求、
 * 密钥派生无 salt 无迭代；配置密文要长期存放、必须拉伸密钥。两者密文格式不同，
 * 同一密钥下互不可解。</p>
 *
 * <p>实现必须处理 {@code null} 输入（原样返回），并对无法解密的内容抛出
 * {@link IllegalArgumentException}；失败信息不得包含密钥或明文。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public interface ConfigCipher {

    /**
     * 算法标识，写进密文信封并用于选择解密实现。
     *
     * @return 算法标识，如 {@code aes-gcm}
     */
    String name();

    /**
     * 加密配置值。
     *
     * @param plaintext 明文，可为 null
     * @param secret    用户密钥，不可为空白
     * @return 密文负载（不含信封前缀与算法标识）；输入为 null 时返回 null
     * @throws IllegalArgumentException 密钥为 null、空串或纯空白
     */
    String encrypt(String plaintext, String secret);

    /**
     * 解密配置值。
     *
     * @param ciphertext 密文负载，可为 null
     * @param secret     用户密钥，不可为空白
     * @return 明文；输入为 null 时返回 null
     * @throws IllegalArgumentException 密钥为空白、负载非法、认证失败或算法标识未知
     */
    String decrypt(String ciphertext, String secret);
}
