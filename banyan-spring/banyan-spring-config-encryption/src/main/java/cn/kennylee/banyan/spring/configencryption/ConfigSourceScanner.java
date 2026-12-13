package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 扫描 Environment 里的配置源，把未包装的源换成解密包装器。
 *
 * <p>EPP 与 {@code ApplicationContextInitializer} 共用这一段逻辑：前者覆盖本地配置与
 * {@code spring.config.import} 导入的配置源，后者补扫 EPP 之后才注入的远程配置源。
 * 同一段逻辑跑两次，因此必须幂等——已包装的源直接跳过。</p>
 *
 * <p>四类源不包装：</p>
 * <ul>
 *   <li>{@code configurationProperties}：Spring 已 attach 的适配源，包装它会破坏绑定链；</li>
 *   <li>{@code StubPropertySource}：占位源，Spring 的迭代器按类型跳过它；</li>
 *   <li>{@code systemEnvironment}：密钥通常正来自环境变量，给它加密无安全收益，
 *       且包装它必须继承 {@code SystemEnvironmentPropertySource} 才能保住宽松映射；</li>
 *   <li>{@code systemProperties}：密钥的系统属性入口就在这里。</li>
 * </ul>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class ConfigSourceScanner {

    private static final Logger LOG = LoggerFactory.getLogger(ConfigSourceScanner.class);

    /** 已 attach 的配置属性适配源，包装它会破坏绑定链。 */
    private static final String ATTACHED_SOURCE_NAME = "configurationProperties";

    /**
     * {@code @DynamicPropertySource} 的源名。Spring 的 {@code DynamicValuesPropertySource.getOrCreate}
     * 用 {@code instanceof} 判断它，不是就抛 {@link IllegalStateException}——包装它会让
     * 动态属性源直接失败。该源由测试代码写入动态值，不含配置文件密文。
     */
    private static final String DYNAMIC_VALUES_SOURCE_NAME = "Dynamic Test Properties";

    /** 不包装的源名。 */
    private static final Set<String> SKIPPED_NAMES = Set.of(
            ATTACHED_SOURCE_NAME,
            DYNAMIC_VALUES_SOURCE_NAME,
            StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
            StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);

    private ConfigSourceScanner() {
    }

    /**
     * 把 Environment 里所有未包装的配置源换成解密包装器，并预解密其中的密文。
     *
     * <p>预解密保证「失败即终止启动」：密钥错误、密文被篡改、算法标识未知都要在启动时暴露，
     * 不能等到某个键被读到才炸。解密结果填进包装器的缓存，后续读取不再付密钥派生的成本。</p>
     *
     * @param environment 当前 Environment
     * @param decryptor   解密器
     * @throws IllegalArgumentException 任意密文解密失败
     */
    static void wrapAll(ConfigurableEnvironment environment, ConfigDecryptor decryptor) {
        MutablePropertySources sources = environment.getPropertySources();
        List<PropertySource<?>> candidates = new ArrayList<>();
        for (PropertySource<?> source : sources) {
            if (isWrappable(source)) {
                candidates.add(source);
            }
        }
        for (PropertySource<?> source : candidates) {
            // 先收集再替换：replace 会改动 sources，遍历中修改不安全。
            DecryptingSource wrapper = wrap(source, decryptor);
            sources.replace(source.getName(), (PropertySource<?>) wrapper);
            wrapper.preDecrypt();
        }
        if (!candidates.isEmpty() && LOG.isDebugEnabled()) {
            LOG.debug(Messages.get(ErrorCode.CONFIG_ENCRYPTION_SOURCES_WRAPPED, candidates.size()));
        }
    }

    /**
     * 判断 Environment 里是否存在任何密文值。
     *
     * <p>只识别信封、不解密，因此不付密钥派生的成本。它回答的是「这份配置需不需要密钥」——
     * 没有密文就不需要密钥，不该因缺密钥而启动失败；有密文而没密钥则必须立即失败，
     * 不能等到某个键被读到才炸。</p>
     *
     * @param environment 当前 Environment
     * @param prefix      密文前缀
     * @return 存在密文时为 true
     */
    static boolean hasCiphertext(ConfigurableEnvironment environment, String prefix) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (!isWrappable(source)) {
                continue;
            }
            for (String name : namesOf(source)) {
                if (looksLikeCiphertext(source.getProperty(name), prefix)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 源里的全部键名；既不可枚举、底层也不是 Map 时返回空数组。 */
    private static String[] namesOf(PropertySource<?> source) {
        if (source instanceof EnumerablePropertySource<?> enumerable) {
            return enumerable.getPropertyNames();
        }
        if (source.getSource() instanceof Map<?, ?> map) {
            return map.keySet().toArray(new String[0]);
        }
        return new String[0];
    }

    /** 判断一个值是否形如密文：只看形状、不解析内容，判据统一走 {@link ConfigDecryptor#isCiphertext(String)}。 */
    private static boolean looksLikeCiphertext(Object value, String prefix) {
        if (value instanceof OriginTrackedValue tracked) {
            return looksLikeCiphertext(tracked.getValue(), prefix);
        }
        if (!(value instanceof String text)) {
            return false;
        }
        return ConfigDecryptor.matchesEnvelope(text, prefix, ConfigEncryptionProperties.CIPHER_SUFFIX);
    }

    /**
     * 按源的类型选包装器变体。
     *
     * <p>Map 支撑的源用 {@link DecryptingMapPropertySource}：Spring 生态里有代码按名字取源后
     * 强转成 {@code MapPropertySource}（任何 {@code @SpringBootTest} 都会走到），
     * 非 Map 变体不满足那些强转。</p>
     *
     * @param source    原配置源
     * @param decryptor 解密器
     * @return 包装器
     */
    private static DecryptingSource wrap(PropertySource<?> source, ConfigDecryptor decryptor) {
        if (source instanceof MapPropertySource) {
            return new DecryptingMapPropertySource(source, decryptor);
        }
        return new DecryptingPropertySource(source, decryptor);
    }

    /** 判断一个源是否该被包装。 */
    private static boolean isWrappable(PropertySource<?> source) {
        if (source instanceof DecryptingSource) {
            return false;
        }
        if (source instanceof PropertySource.StubPropertySource) {
            return false;
        }
        return !SKIPPED_NAMES.contains(source.getName());
    }
}
