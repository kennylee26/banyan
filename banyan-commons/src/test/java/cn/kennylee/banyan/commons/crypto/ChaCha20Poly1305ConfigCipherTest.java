package cn.kennylee.banyan.commons.crypto;

/**
 * ChaCha20-Poly1305 配置密文实现的契约测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ChaCha20Poly1305ConfigCipherTest extends ConfigCipherContractTest {

    @Override
    ConfigCipher cipher() {
        return new ChaCha20Poly1305ConfigCipher();
    }

    @Override
    String expectedName() {
        return "chacha20-poly1305";
    }
}
