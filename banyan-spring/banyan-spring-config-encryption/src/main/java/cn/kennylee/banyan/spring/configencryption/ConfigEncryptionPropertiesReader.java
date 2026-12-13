package cn.kennylee.banyan.spring.configencryption;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

import java.util.ArrayList;
import java.util.List;

/**
 * 在 Environment 装配阶段读取本模块的配置。
 *
 * <p>不用 {@code @ConfigurationProperties} 与 {@code @ConditionalOnProperty}：本模块的接入点是
 * {@code EnvironmentPostProcessor}，早于自动装配，条件注解此时还没生效。
 * 读取的只限本模块自己的开关与名字，密钥不在其中——密钥只从系统属性、环境变量与密钥文件直读。</p>
 *
 * <p>列表用 {@link Binder} 读：{@code Environment.getProperty} 只认逗号分隔形式，
 * 而 yml 里写的是 {@code items[0]} / {@code items[1]} 索引形式，只有 Binder 能聚合。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class ConfigEncryptionPropertiesReader {

    /** 布尔真值。 */
    private static final String TRUE = "true";

    /** 列表默认空值。 */
    private static final List<String> EMPTY = List.of();

    private ConfigEncryptionPropertiesReader() {
    }

    /**
     * 读取配置；未配置或空白值回落到默认值。
     *
     * @param environment 当前 Environment
     * @return 配置快照
     */
    static ConfigEncryptionProperties read(Environment environment) {
        String prefix = ConfigEncryptionProperties.PREFIX;
        Binder binder = Binder.get(environment);
        return new ConfigEncryptionProperties(
                booleanOf(environment, prefix + ".enabled", true),
                textOf(environment, prefix + ".prefix", ConfigEncryptionProperties.DEFAULT_CIPHER_PREFIX),
                textOf(environment, prefix + ".password-property",
                        ConfigEncryptionProperties.DEFAULT_PASSWORD_PROPERTY),
                textOf(environment, prefix + ".password-env", ConfigEncryptionProperties.DEFAULT_PASSWORD_ENV),
                textOf(environment, prefix + ".password-file", null),
                listOf(binder, prefix + ".previous-password-envs"),
                booleanOf(environment, prefix + ".strict", false),
                listOrDefault(binder, prefix + ".sensitive-keys",
                        ConfigEncryptionProperties.DEFAULT_SENSITIVE_KEYS));
    }

    /** 读布尔值；只有字面量 {@code true}（忽略大小写）为真。 */
    private static boolean booleanOf(Environment environment, String key, boolean defaultValue) {
        String value = environment.getProperty(key);
        return value == null ? defaultValue : TRUE.equalsIgnoreCase(value.trim());
    }

    /** 读文本；空白按未配置处理。 */
    private static String textOf(Environment environment, String key, String defaultValue) {
        String value = environment.getProperty(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value;
    }

    /** 读字符串列表；未配置返回空列表。 */
    private static List<String> listOf(Binder binder, String key) {
        return listOrDefault(binder, key, EMPTY);
    }

    /** 读字符串列表；未配置返回给定默认值。 */
    private static List<String> listOrDefault(Binder binder, String key, List<String> defaultValue) {
        List<String> bound = binder.bind(key, Bindable.listOf(String.class)).orElse(null);
        if (bound == null) {
            return defaultValue;
        }
        List<String> result = new ArrayList<>(bound.size());
        for (String value : bound) {
            if (value != null && !value.isBlank()) {
                result.add(value);
            }
        }
        return result;
    }
}
