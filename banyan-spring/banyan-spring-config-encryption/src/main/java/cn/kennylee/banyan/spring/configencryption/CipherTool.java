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
 * 密文生成器：把明文加密成配置里能用的密文片段 {@code <算法标识>:<负载>}。
 *
 * <p>输出不带 {@code BE(...)} 前缀外壳，写入配置时按配置前缀包裹成完整信封。</p>
 *
 * <p>用法（密钥优先从系统属性/环境变量读，取不到时交互提示；明文从标准输入读）：</p>
 * <pre>
 * BANYAN_ENCRYPT_PASSWORD=... java -cp ... cn.kennylee.banyan.spring.configencryption.CipherTool
 * # 标准输入传入明文，标准输出得到密文片段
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
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();
        String secret = KeySource.current(properties, systemProperties, environment, null);
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        if (secret == null) {
            out.println(Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_KEY_PROMPT));
            String keyLine = reader.readLine();
            if (keyLine == null || keyLine.isBlank()) {
                throw new IllegalArgumentException(Messages.get(
                        ErrorCode.CONFIG_ENCRYPTION_TOOL_KEY_MISSING,
                        properties.getPasswordEnv(), properties.getPasswordProperty()));
            }
            secret = keyLine.trim();
            out.println(Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_PLAINTEXT_PROMPT));
            String plaintext = reader.readLine();
            if (plaintext == null) {
                throw new IllegalArgumentException(
                        Messages.get(ErrorCode.CONFIG_ENCRYPTION_TOOL_PLAINTEXT_MISSING));
            }
            out.println(encryptFragment(plaintext.trim(), secret));
            return;
        }
        out.println(encryptFragment(readAll(reader), secret));
    }

    /** 读取传入 reader 的剩余整段内容，去掉首尾空白。 */
    private static String readAll(BufferedReader reader) throws IOException {
        StringBuilder content = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            if (content.length() > 0) {
                content.append('\n');
            }
            content.append(line);
        }
        return content.toString().trim();
    }

    /** 用给定密钥加密明文，返回不带前缀外壳的密文片段。 */
    private static String encryptFragment(String plaintext, String secret) {
        ConfigCipher cipher = ConfigDecryptor.builtInCiphers().get(AesGcmConfigCipher.NAME);
        return AesGcmConfigCipher.NAME + ':' + cipher.encrypt(plaintext, secret);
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
