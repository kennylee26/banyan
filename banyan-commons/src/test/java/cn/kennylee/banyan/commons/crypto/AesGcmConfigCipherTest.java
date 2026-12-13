package cn.kennylee.banyan.commons.crypto;

/**
 * AES-256-GCM 配置密文实现的契约测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class AesGcmConfigCipherTest extends ConfigCipherContractTest {

    @Override
    ConfigCipher cipher() {
        return new AesGcmConfigCipher();
    }

    @Override
    String expectedName() {
        return "aes-gcm";
    }
}
