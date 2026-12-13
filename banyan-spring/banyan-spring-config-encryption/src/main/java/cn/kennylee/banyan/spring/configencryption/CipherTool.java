package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.crypto.AesGcmConfigCipher;
import cn.kennylee.banyan.commons.crypto.ConfigCipher;
import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * 密文生成器：把明文加密成配置里能用的 {@code BE(...)} 形式。
 *
 * <p>用法（密钥只从环境变量或系统属性读，明文只从标准输入读）：</p>
 * <pre>
 * BANYAN_ENCRYPT_PASSWORD=... java -cp ... cn.kennylee.banyan.spring.configencryption.CipherTool
 * # 然后在标准输入里输入明文，回车后标准输出得到密文
 *
 * java -cp ... cn.kennylee.banyan.spring.configencryption.CipherTool genkey
 * # 输出一个随机密钥
 * </pre>
 *
 * <p>密钥与明文都不接受命令行参数：参数会进 shell 历史、进程列表与 CI 日志。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class CipherTool {

    /** 生成随机密钥的子命令。 */
    private static final String GENKEY = "genkey";

    /** 随机密钥的字节数。 */
    private static final int KEY_BYTES = 32;

    /** 安全随机数。 */
    private static final SecureRandom RANDOM = new SecureRandom();

    private CipherTool() {
    }

    /**
     * 命令行入口。
     *
     * @param args 命令行参数
     * @throws IOException 读标准输入失败
     */
    public static void main(String[] args) throws IOException {
        run(args, System.in, System.out, System.err, System.getenv());
    }

    /**
     * 执行一次生成器，读真实的系统属性与环境变量。
     *
     * @param args        命令行参数
     * @param in          标准输入
     * @param out         标准输出
     * @param err         错误输出
     * @param environment 环境变量表
     * @throws IOException 读标准输入失败
     */
    static void run(String[] args, InputStream in, PrintStream out, PrintStream err,
                    Map<String, String> environment) throws IOException {
        run(args, in, out, err, systemProperties(), environment);
    }

    /**
     * 执行一次生成器。系统属性与环境变量都由调用方给，便于测试。
     *
     * @param args            命令行参数
     * @param in              标准输入
     * @param out             标准输出
     * @param err             错误输出
     * @param systemProperties 系统属性表
     * @param environment     环境变量表
     * @throws IOException 读标准输入失败
     */
    static void run(String[] args, InputStream in, PrintStream out, PrintStream err,
                    Map<String, String> systemProperties, Map<String, String> environment) throws IOException {
        if (args.length > 1) {
            throw new IllegalArgumentException(
                    Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_TOO_MANY_ARGS));
        }
        if (args.length == 1) {
            if (GENKEY.equals(args[0])) {
                out.println(generateKey());
                return;
            }
            throw new IllegalArgumentException(Messages.get(
                    ErrorCode.CONFIG_ENCRYPTION_TOOL_UNKNOWN_SUBCOMMAND, args[0], GENKEY));
        }
        out.println(encrypt(readStdin(in), systemProperties, environment));
    }

    /** 读标准输入的整段内容，去掉首尾空白。 */
    private static String readStdin(InputStream in) throws IOException {
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (content.length() > 0) {
                    content.append('\n');
                }
                content.append(line);
            }
        }
        return content.toString().trim();
    }

    /** 用系统属性或环境变量里的密钥加密明文。 */
    private static String encrypt(String plaintext, Map<String, String> systemProperties,
                                  Map<String, String> environment) {
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();
        String secret = KeySource.current(properties, systemProperties, environment, null);
        if (secret == null) {
            throw new IllegalArgumentException(Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_KEY_MISSING,
                    properties.getPasswordEnv(), properties.getPasswordProperty()));
        }
        ConfigCipher cipher = ConfigDecryptor.builtInCiphers().get(AesGcmConfigCipher.NAME);
        return properties.getCipherPrefix() + ConfigEncryptionProperties.CIPHER_OPEN
                + AesGcmConfigCipher.NAME + ':'
                + cipher.encrypt(plaintext, secret) + ConfigEncryptionProperties.CIPHER_SUFFIX;
    }

    /** 生成一个随机密钥。 */
    private static String generateKey() {
        byte[] key = new byte[KEY_BYTES];
        RANDOM.nextBytes(key);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key);
    }

    /** 读系统属性表。 */
    private static Map<String, String> systemProperties() {
        Map<String, String> result = new HashMap<>();
        for (String name : System.getProperties().stringPropertyNames()) {
            result.put(name, System.getProperty(name));
        }
        return result;
    }
}
