package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher;
import cn.kennylee.banyan.commons.crypto.ConfigCipher;
import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 密文生成器测试：明文从 stdin 读，密钥优先从环境变量或系统属性读，取不到时交互提示；命令行不传密钥与明文。
 *
 * <p>输出为不带前缀外壳的 {@code aes-gcm:<负载>}，写配置时按前缀包裹成完整信封。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class CipherToolTest {

    /** 测试用密钥。 */
    private static final String SECRET = "correct-horse-battery-staple-strict-4f8b2c1e";

    /** 测试用算法标识。 */
    private static final String ALGORITHM = "aes-gcm";

    /** 算法实现。 */
    private final ConfigCipher cipher = new AesGcmConfigCipher();

    @BeforeEach
    void fixLocale() {
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void resetLocale() {
        Messages.setLocale(Locale.getDefault());
    }

    /** 默认子命令是加密：stdin 的明文被加密后写到 stdout。 */
    @Test
    void encryptsPlaintextFromStdin() {
        // given
        Result result = run(List.of(), Map.of("BANYAN_ENCRYPT_PASSWORD", SECRET), "my-password");

        // when
        String ciphertext = result.out().trim();

        // then
        assertFragment(ciphertext);
        assertEquals("my-password", decryptor(SECRET).decrypt(withEnvelope(ciphertext)));
    }

    /** 密钥从系统属性读。 */
    @Test
    void readsSecretFromSystemProperty() {
        // given
        Result result = run(List.of(),
                Map.of("banyan.encrypt.password", SECRET), Map.of(), "from-property");

        // when
        String ciphertext = result.out().trim();

        // then
        assertEquals("from-property", decryptor(SECRET).decrypt(withEnvelope(ciphertext)));
    }

    /** stdin 的尾随换行被去掉。 */
    @Test
    void trimsTrailingNewlineFromStdin() {
        // given
        Result result = run(List.of(), Map.of("BANYAN_ENCRYPT_PASSWORD", SECRET), "value-with-newline\n");

        // when
        String ciphertext = result.out().trim();

        // then
        assertEquals("value-with-newline", decryptor(SECRET).decrypt(withEnvelope(ciphertext)));
    }

    /** 缺少密钥且没有输入时失败，不产出任何密文。 */
    @Test
    void failsWithoutSecret() {
        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> run(List.of(), Map.of(), ""));

        // then
        assertEquals(keyMissingMessage(), error.getMessage());
    }

    /** 未配置密钥时交互提问密钥与明文，输出不带前缀外壳的密文片段。 */
    @Test
    void promptsForSecretAndPlaintextWhenNoSecret() {
        // given
        Result result = run(List.of(), Map.of(), SECRET + "\ninteractive-value\n");

        // when
        List<String> lines = result.out().lines().toList();

        // then
        assertEquals(3, lines.size(), "输出应为两行提示与一行密文，实际：" + result.out());
        assertEquals(Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_KEY_PROMPT), lines.get(0));
        assertEquals(Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_PLAINTEXT_PROMPT), lines.get(1));
        assertFalse(result.out().contains(SECRET), "输出不应包含密钥");
        String ciphertext = lines.get(2);
        assertFragment(ciphertext);
        assertEquals("interactive-value", decryptor(SECRET).decrypt(withEnvelope(ciphertext)));
    }

    /** 交互模式下密钥为空行：失败并提示密钥来源。 */
    @Test
    void failsWhenBlankSecretInPrompt() {
        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> run(List.of(), Map.of(), "\ninteractive-value\n"));

        // then
        assertEquals(keyMissingMessage(), error.getMessage());
    }

    /** 交互模式下只输入密钥后 EOF：失败并提示未输入明文。 */
    @Test
    void failsWhenPlaintextMissingInPrompt() {
        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> run(List.of(), Map.of(), SECRET + "\n"));

        // then
        assertEquals(Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_PLAINTEXT_MISSING), error.getMessage());
    }

    /** 命令行里出现密钥参数时被拒绝。 */
    @Test
    void rejectsSecretAsCommandLineArgument() {
        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> run(List.of("--password", SECRET), Map.of("BANYAN_ENCRYPT_PASSWORD", SECRET), "x"));

        // then
        assertTrue(error.getMessage().contains("命令行"), "错误信息应说明不接受命令行密钥，实际：" + error.getMessage());
    }

    /** 命令行里出现明文参数时被拒绝。 */
    @Test
    void rejectsPlaintextAsCommandLineArgument() {
        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> run(List.of("my-secret-plaintext"), Map.of("BANYAN_ENCRYPT_PASSWORD", SECRET), "x"));

        // then
        assertTrue(error.getMessage().contains("标准输入"),
                "错误信息应说明明文只从标准输入读，实际：" + error.getMessage());
    }

    /** 未知子命令被拒绝。 */
    @Test
    void rejectsUnknownSubcommand() {
        // when
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> run(List.of("decrypt"), Map.of("BANYAN_ENCRYPT_PASSWORD", SECRET), "x"));

        // then
        assertTrue(error.getMessage().contains("decrypt"), "错误信息应点名未知子命令，实际：" + error.getMessage());
    }

    /** genkey 子命令输出随机密钥，每次不同。 */
    @Test
    void genkeyOutputsRandomSecret() {
        // when
        String first = run(List.of("genkey"), Map.of(), "").out().trim();
        String second = run(List.of("genkey"), Map.of(), "").out().trim();

        // then
        assertFalse(first.isEmpty());
        assertNotEquals(first, second, "两次生成的密钥应不同");
        assertTrue(first.length() >= 32, "密钥长度应足够，实际 " + first.length());
    }

    /** genkey 产出的密钥能用来加密，并能解回。 */
    @Test
    void genkeyOutputWorksAsSecret() {
        // given
        String generated = run(List.of("genkey"), Map.of(), "").out().trim();

        // when
        String ciphertext = run(List.of(), Map.of("BANYAN_ENCRYPT_PASSWORD", generated), "round-trip")
                .out().trim();

        // then
        assertEquals("round-trip", decryptor(generated).decrypt(withEnvelope(ciphertext)));
    }

    /** genkey 不需要密钥，也不读 stdin。 */
    @Test
    void genkeyNeedsNoSecret() {
        // when
        Result result = run(List.of("genkey"), Map.of(), "");

        // then
        assertFalse(result.out().trim().isEmpty());
    }

    /** 生成的密文与运行时解密路径一致：同一条信封能被模块解密器解开。 */
    @Test
    void outputIsDecryptableByRuntimePath() {
        // given
        String ciphertext = run(List.of(), Map.of("BANYAN_ENCRYPT_PASSWORD", SECRET), "runtime-consistent")
                .out().trim();

        // when
        String decrypted = new ConfigDecryptor(cipher, SECRET, List.of()).decrypt(withEnvelope(ciphertext));

        // then
        assertEquals("runtime-consistent", decrypted);
    }

    /** 输出里不出现密钥。 */
    @Test
    void outputOmitsSecret() {
        // when
        Result result = run(List.of(), Map.of("BANYAN_ENCRYPT_PASSWORD", SECRET), "my-password");

        // then
        assertFalse(result.out().contains(SECRET), "输出不应包含密钥");
        assertFalse(result.err().contains(SECRET), "错误输出不应包含密钥");
    }

    /** 用默认信封构造解密器。 */
    private ConfigDecryptor decryptor(String secret) {
        return new ConfigDecryptor(cipher, secret, List.of());
    }

    /** 把生成器输出的密文片段包成完整信封。 */
    private static String withEnvelope(String fragment) {
        ConfigEncryptionProperties defaults = ConfigEncryptionProperties.defaults();
        return defaults.getCipherPrefix() + ConfigEncryptionProperties.CIPHER_OPEN
                + fragment + ConfigEncryptionProperties.CIPHER_SUFFIX;
    }

    /** 断言输出是不带前缀外壳的密文片段。 */
    private static void assertFragment(String ciphertext) {
        assertTrue(ciphertext.startsWith(ALGORITHM + ":"), "应产出密文片段，实际：" + ciphertext);
        assertFalse(ciphertext.contains("BE("), "输出不应带 BE 前缀，实际：" + ciphertext);
    }

    /** 密钥缺失时的完整错误文案。 */
    private static String keyMissingMessage() {
        return Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_KEY_MISSING,
                ConfigEncryptionProperties.DEFAULT_PASSWORD_ENV,
                ConfigEncryptionProperties.DEFAULT_PASSWORD_PROPERTY);
    }

    /** 运行一次生成器，返回标准输出与错误输出。 */
    private static Result run(List<String> args, Map<String, String> environment, String stdin) {
        return run(args, Map.of(), environment, stdin);
    }

    /** 运行一次生成器，系统属性与环境变量都由调用方给。 */
    private static Result run(List<String> args, Map<String, String> systemProperties,
                              Map<String, String> environment, String stdin) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        InputStream in = new ByteArrayInputStream(stdin.getBytes(StandardCharsets.UTF_8));
        try (PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
             PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            CipherTool.run(args.toArray(new String[0]), in, outStream, errStream,
                    systemProperties, environment);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return new Result(out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    /** 一次运行的标准输出与错误输出。 */
    private record Result(String out, String err) {
    }
}
