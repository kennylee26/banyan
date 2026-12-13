package cn.kennylee.banyan.spring.configencryption;

import lombok.Getter;

import java.util.List;

/**
 * 配置项加密模块的配置快照。
 *
 * <p>在 Environment 装配阶段手工读取后传给各组件，取代 {@code @ConfigurationProperties}——
 * 本模块的接入点是 {@code EnvironmentPostProcessor}，早于自动装配；
 * 更关键的是密钥绝不能从 Environment 读，否则会形成「解密配置源依赖密钥、密钥依赖配置源」的循环。</p>
 *
 * <p>本对象里的每个键都必须以明文书写在配置文件里。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@Getter
public class ConfigEncryptionProperties {

    /** 配置前缀。 */
    public static final String PREFIX = "banyan.spring.config-encryption";

    /**
     * 默认密文前缀。配置时只写标识本身（{@code BE}），不带括号——
     * 完整的信封形态是 {@code BE(算法:负载)}：前缀后跟固定的 {@link #CIPHER_OPEN}，
     * 结尾是固定的 {@link #CIPHER_SUFFIX}。
     */
    public static final String DEFAULT_CIPHER_PREFIX = "BE";

    /** 信封的左括号，固定不可配置。 */
    public static final String CIPHER_OPEN = "(";

    /** 信封的右括号，固定不可配置。 */
    public static final String CIPHER_SUFFIX = ")";

    /** 默认密钥环境变量名。 */
    public static final String DEFAULT_PASSWORD_ENV = "BANYAN_ENCRYPT_PASSWORD";

    /** 默认密钥系统属性名。 */
    public static final String DEFAULT_PASSWORD_PROPERTY = "banyan.encrypt.password";

    /** 默认内置敏感键规则：按点分段的精确匹配。 */
    public static final List<String> DEFAULT_SENSITIVE_KEYS = List.of(
            "password", "secret", "token", "credential",
            "private-key", "access-key", "secret-key", "api-key");

    /** 总开关，默认开启。 */
    private final boolean enabled;

    /** 密文前缀。 */
    private final String cipherPrefix;

    /** 当前密钥的系统属性名。 */
    private final String passwordProperty;

    /** 当前密钥的环境变量名。 */
    private final String passwordEnv;

    /** 当前密钥的密钥文件路径；为空表示不启用。 */
    private final String passwordFile;

    /** 旧密钥的环境变量名列表，只存名字不存密钥值。 */
    private final List<String> previousPasswordEnvs;

    /** 严格模式开关，默认关闭。 */
    private final boolean strict;

    /** 敏感键规则。 */
    private final List<String> sensitiveKeys;

    /**
     * 构造配置快照。列表参数取不可变副本，调用方之后修改原列表不影响快照。
     *
     * @param enabled              总开关
     * @param cipherPrefix         密文前缀
     * @param passwordProperty     当前密钥的系统属性名
     * @param passwordEnv          当前密钥的环境变量名
     * @param passwordFile         当前密钥的密钥文件路径，可为 null
     * @param previousPasswordEnvs 旧密钥的环境变量名列表
     * @param strict               严格模式开关
     * @param sensitiveKeys        敏感键规则
     */
    public ConfigEncryptionProperties(boolean enabled, String cipherPrefix, String passwordProperty,
                                      String passwordEnv, String passwordFile,
                                      List<String> previousPasswordEnvs, boolean strict,
                                      List<String> sensitiveKeys) {
        this.enabled = enabled;
        this.cipherPrefix = cipherPrefix;
        this.passwordProperty = passwordProperty;
        this.passwordEnv = passwordEnv;
        this.passwordFile = passwordFile;
        this.previousPasswordEnvs = List.copyOf(previousPasswordEnvs);
        this.strict = strict;
        this.sensitiveKeys = List.copyOf(sensitiveKeys);
    }

    /**
     * 全部取默认值的配置。
     *
     * @return 默认配置
     */
    public static ConfigEncryptionProperties defaults() {
        return new ConfigEncryptionProperties(true, DEFAULT_CIPHER_PREFIX, DEFAULT_PASSWORD_PROPERTY,
                DEFAULT_PASSWORD_ENV, null, List.of(), false, DEFAULT_SENSITIVE_KEYS);
    }

}
