package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import org.springframework.boot.origin.Origin;
import org.springframework.boot.origin.OriginLookup;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 解密逻辑的唯一实现，两个包装器变体共用。
 *
 * <p>包装器必须分两种，因为 Spring 生态里有代码按名字取配置源后**强转成具体类型**：
 * {@code SpringBootTestRandomPortEnvironmentPostProcessor} 强转 {@code MapPropertySource}，
 * {@code DynamicValuesPropertySource} 要求 {@code instanceof DynamicValuesPropertySource}。
 * 包装器若一律继承 {@link EnumerablePropertySource}，任何 {@code @SpringBootTest} 都会抛
 * {@link ClassCastException}。所以 Map 支撑的源用 {@code MapPropertySource} 变体，
 * 其余用 {@code EnumerablePropertySource} 变体。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class DecryptingValues {

    /** 被委托的原配置源。 */
    private final PropertySource<?> delegate;

    /** 解密器。 */
    private final ConfigDecryptor decryptor;

    /** 密文 → 明文缓存，按密文本身做 key。 */
    private final ConcurrentHashMap<String, String> decrypted = new ConcurrentHashMap<>();

    /**
     * 构造解密逻辑。
     *
     * @param delegate  原配置源
     * @param decryptor 解密器
     */
    DecryptingValues(PropertySource<?> delegate, ConfigDecryptor decryptor) {
        this.delegate = delegate;
        this.decryptor = decryptor;
    }

    /**
     * 被委托的原配置源。
     *
     * @return 原配置源
     */
    PropertySource<?> delegate() {
        return delegate;
    }

    /**
     * 读取一个键的值：密文解密，明文与其它类型原样返回。
     *
     * @param name 键名
     * @return 值；源里没有该键时为 null
     */
    Object get(String name) {
        Object value = delegate.getProperty(name);
        if (value instanceof OriginTrackedValue tracked) {
            return decryptTracked(name, tracked);
        }
        if (value instanceof String text) {
            return decryptText(name, text);
        }
        return value;
    }

    /**
     * 把源里所有密文解一遍，结果填进缓存。
     *
     * <p>在启动时调用一次：密钥错误、密文被篡改、算法标识未知都要在这里暴露，
     * 不能等到某个键被读到才炸。</p>
     *
     * @throws IllegalArgumentException 任意密文解密失败
     */
    void preDecrypt() {
        for (String name : names()) {
            Object value = delegate.getProperty(name);
            if (value instanceof OriginTrackedValue tracked) {
                if (tracked.getValue() instanceof String text && decryptor.isCiphertext(text)) {
                    decryptText(name, text);
                }
            } else if (value instanceof String text && decryptor.isCiphertext(text)) {
                decryptText(name, text);
            }
        }
    }

    /**
     * 源里的全部键名。
     *
     * @return 键名数组；源既不可枚举、底层也不是 Map 时为空数组
     */
    String[] names() {
        if (delegate instanceof EnumerablePropertySource<?> enumerable) {
            return enumerable.getPropertyNames();
        }
        if (delegate.getSource() instanceof Map<?, ?> map) {
            return map.keySet().toArray(new String[0]);
        }
        return new String[0];
    }

    /**
     * 键的来源信息，委托原配置源。
     *
     * @param name 键名
     * @return 来源信息；原源不提供时为 null
     */
    Origin origin(String name) {
        if (delegate instanceof OriginLookup<?> originLookup) {
            @SuppressWarnings("unchecked")
            OriginLookup<String> typed = (OriginLookup<String>) originLookup;
            return typed.getOrigin(name);
        }
        return null;
    }

    /**
     * 原配置源是否不可变。
     *
     * @return 不可变时为 true
     */
    boolean immutable() {
        if (delegate instanceof OriginLookup<?> originLookup) {
            return originLookup.isImmutable();
        }
        return false;
    }

    /**
     * 原配置源的前缀。
     *
     * @return 前缀；原源不提供时为 null
     */
    String prefix() {
        if (delegate instanceof OriginLookup<?> originLookup) {
            return originLookup.getPrefix();
        }
        return null;
    }

    /** 解密一个带来源信息的值：保留 {@code OriginTrackedValue} 的外层结构。 */
    private Object decryptTracked(String name, OriginTrackedValue tracked) {
        Object inner = tracked.getValue();
        if (!(inner instanceof String text)) {
            return tracked;
        }
        if (!decryptor.isCiphertext(text)) {
            return tracked;
        }
        return OriginTrackedValue.of(decryptText(name, text), tracked.getOrigin());
    }

    /** 解密一个字符串值；非密文原样返回。 */
    private String decryptText(String name, String text) {
        if (!decryptor.isCiphertext(text)) {
            return text;
        }
        try {
            return decrypted.computeIfAbsent(text, ciphertext -> decryptor.decrypt(ciphertext));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(Messages.get(ErrorCode.CONFIG_ENCRYPTION_DECRYPT_FAILED,
                    name, delegate.getName(), e.getMessage()), e);
        }
    }
}
