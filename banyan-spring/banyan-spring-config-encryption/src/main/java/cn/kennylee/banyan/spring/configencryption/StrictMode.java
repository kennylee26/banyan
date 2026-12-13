package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.Locale;

/**
 * 严格模式：用于生产等需要提醒的环境，默认关闭。
 *
 * <p>开启后做两件事：</p>
 * <ol>
 *   <li>强制要求能取到当前密钥，取不到就启动失败；</li>
 *   <li>全量扫描配置值，命中敏感键规则且值是明文时只打 WARN，不失败。</li>
 * </ol>
 *
 * <p>不提供「使用方声明必须加密的键」——规则本身就是声明，命中即提醒。</p>
 *
 * <p>扫描只识别信封形状、不解密，因此不付密钥派生的成本。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class StrictMode {

    private static final Logger LOG = LoggerFactory.getLogger(StrictMode.class);

    /** 属性名的分段分隔符。 */
    private static final char SEGMENT_SEPARATOR = '.';

    /** 归一化时忽略的字符：短横线。 */
    private static final char DASH = '-';

    /** 归一化时忽略的字符：下划线。 */
    private static final char UNDERSCORE = '_';

    private StrictMode() {
    }

    /**
     * 校验严格模式。开关关闭时什么都不做。
     *
     * @param environment  当前 Environment
     * @param properties   模块配置
     * @param currentSecret 当前密钥，可为 null
     * @throws IllegalStateException 严格模式开启且取不到当前密钥
     */
    static void verify(ConfigurableEnvironment environment, ConfigEncryptionProperties properties,
                       String currentSecret) {
        if (!properties.isStrict()) {
            return;
        }
        if (currentSecret == null || currentSecret.isBlank()) {
            throw new IllegalStateException(Messages.get(ErrorCode.CONFIG_ENCRYPTION_STRICT_KEY_MISSING,
                    properties.getPasswordProperty(), properties.getPasswordEnv(),
                    keyFileHint(properties)));
        }
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (!isScannable(source)) {
                continue;
            }
            EnumerablePropertySource<?> enumerable = (EnumerablePropertySource<?>) source;
            for (String name : enumerable.getPropertyNames()) {
                if (!isSensitive(name, properties)) {
                    continue;
                }
                // 读原始值：已包装的源要绕过包装器取原值，否则第二遍会把解出的明文误报。
                Object value = rawValue(source, name);
                if (isPlaintext(value, properties.getCipherPrefix())) {
                    LOG.warn(Messages.get(ErrorCode.CONFIG_ENCRYPTION_PLAINTEXT_SENSITIVE, name));
                }
            }
        }
    }

    /**
     * 哪些源参与扫描：配置源才扫，密钥来源不扫。
     *
     * <p>系统属性与环境变量里放的是密钥本身而不是配置项，
     * 扫它们会把密钥属性名打进告警日志。</p>
     */
    private static boolean isScannable(PropertySource<?> source) {
        if (!(source instanceof EnumerablePropertySource<?>)) {
            return false;
        }
        String name = source.getName();
        return !StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME.equals(name)
                && !StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME.equals(name);
    }

    /** 密钥文件提示：未启用密钥文件时为空串。 */
    private static String keyFileHint(ConfigEncryptionProperties properties) {
        if (properties.getPasswordFile() == null) {
            return "";
        }
        return Messages.get(ErrorCode.CONFIG_ENCRYPTION_KEY_FILE_HINT, properties.getPasswordFile());
    }

    /** 取原始值：已包装的源绕过包装器，其余直接读。 */
    private static Object rawValue(PropertySource<?> source, String name) {
        if (source instanceof DecryptingPropertySource decrypting) {
            return decrypting.delegate().getProperty(name);
        }
        return source.getProperty(name);
    }

    /**
     * 判断一个键名是否命中敏感键规则。
     *
     * <p>按点分段的精确匹配：只看最后一个点分段，这样
     * {@code app.password-policy.min-length} 不会因为含有 {@code password} 而误报。</p>
     *
     * <p>末段与规则都归一化成「小写、去掉短横线与下划线」再比对，因此
     * {@code privateKey}、{@code private-key}、{@code PRIVATE_KEY} 都命中规则 {@code private-key}。</p>
     *
     * @param name       属性名
     * @param properties 模块配置
     * @return 命中规则时为 true
     */
    static boolean isSensitive(String name, ConfigEncryptionProperties properties) {
        if (name == null) {
            return false;
        }
        String normalized = normalize(lastSegment(name));
        for (String rule : properties.getSensitiveKeys()) {
            if (rule != null && normalized.equals(normalize(rule))) {
                return true;
            }
        }
        return false;
    }

    /** 取属性名的最后一段：只按点号分段，短横线是段内字符。 */
    private static String lastSegment(String name) {
        int cut = name.lastIndexOf(SEGMENT_SEPARATOR);
        return cut < 0 ? name : name.substring(cut + 1);
    }

    /** 归一化：转小写并去掉短横线与下划线，让驼峰、短横线、下划线三种写法等价。 */
    private static String normalize(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current != DASH && current != UNDERSCORE) {
                result.append(Character.toLowerCase(current));
            }
        }
        return result.toString();
    }

    /**
     * 判断一个值是否是未加密的明文。判据与扫描器、解密器统一，走
     * {@link ConfigDecryptor#isCiphertext(String)}——三处各写一份时这里曾漏掉长度判断，
     * 把 {@code BE()} 这样的空信封误判成已加密。
     *
     * @param value  配置值
     * @param prefix 密文前缀
     * @return 是明文时为 true
     */
    static boolean isPlaintext(Object value, String prefix) {
        if (value instanceof OriginTrackedValue tracked) {
            return isPlaintext(tracked.getValue(), prefix);
        }
        if (!(value instanceof String text)) {
            return true;
        }
        return !ConfigDecryptor.matchesEnvelope(text, prefix, ConfigEncryptionProperties.CIPHER_SUFFIX);
    }
}
