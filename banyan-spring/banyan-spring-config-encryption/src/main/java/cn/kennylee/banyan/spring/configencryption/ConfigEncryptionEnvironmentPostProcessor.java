package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.List;

/**
 * 配置项加密的 Environment 后置处理器：本模块的主接入点。
 *
 * <p>用 {@code META-INF/spring.factories} 注册（不是 {@code AutoConfiguration.imports}），
 * 因为 EPP 早于自动装配——这正是解密必须发生的时机：所有配置源已加载、绑定尚未开始。</p>
 *
 * <p>排序取 {@code ConfigDataEnvironmentPostProcessor.ORDER + 1}：晚于 config data 加载，
 * 才能看到 {@code spring.config.import} 导入的配置源（含远程配置中心）。</p>
 *
 * <p>老式 Spring Cloud bootstrap 下 EPP 会在 bootstrap 上下文与主上下文各跑一次；
 * 扫描逻辑靠「已包装的源直接跳过」保证幂等。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class ConfigEncryptionEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    /**
     * 排序值：晚于 {@link ConfigDataEnvironmentPostProcessor}。
     *
     * <p>本模块与 Spring Cloud 自带的 {@code DecryptEnvironmentPostProcessor}
     * （{@code LOWEST_PRECEDENCE}，密文前缀 {@code {cipher}}）相对顺序未定义；
     * 两者前缀不同，顺序互换不产生错误结果。</p>
     */
    static final int ORDER = ConfigDataEnvironmentPostProcessor.ORDER + 1;

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        apply(environment);
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    /** 密钥文件提示：未启用密钥文件时为空串。 */
    private static String keyFileHint(ConfigEncryptionProperties properties) {
        if (properties.getPasswordFile() == null) {
            return "";
        }
        return Messages.get(ErrorCode.CONFIG_ENCRYPTION_KEY_FILE_HINT, properties.getPasswordFile());
    }

    /**
     * 读取配置、解析密钥、包装配置源。总开关关闭时什么都不做。
     *
     * @param environment 当前 Environment
     */
    static void apply(ConfigurableEnvironment environment) {
        ConfigEncryptionProperties properties = ConfigEncryptionPropertiesReader.read(environment);
        if (!properties.isEnabled()) {
            return;
        }
        String secret = KeySource.current(properties);
        List<String> previous = KeySource.previous(properties);
        // 先确认「有没有密文」，再做别的：没有密文就不需要密钥，不该因缺密钥而失败。
        boolean hasCiphertext = ConfigSourceScanner.hasCiphertext(environment, properties.getCipherPrefix());
        if (hasCiphertext && secret == null && previous.isEmpty()) {
            throw new IllegalStateException(Messages.get(ErrorCode.CONFIG_ENCRYPTION_KEY_MISSING,
                    properties.getCipherPrefix(), properties.getPasswordProperty(),
                    properties.getPasswordEnv(), keyFileHint(properties)));
        }
        // 严格模式必须在包装之前校验：它判断的是「原始值有没有加密」，
        // 包装之后读到的密文已是明文，已加密的敏感键会被误报。
        StrictMode.verify(environment, properties, secret);
        ConfigDecryptor decryptor = new ConfigDecryptor(
                ConfigDecryptor.builtInCiphers(), properties.getCipherPrefix(),
                ConfigEncryptionProperties.CIPHER_SUFFIX, secret, previous);
        ConfigSourceScanner.wrapAll(environment, decryptor);
    }
}
