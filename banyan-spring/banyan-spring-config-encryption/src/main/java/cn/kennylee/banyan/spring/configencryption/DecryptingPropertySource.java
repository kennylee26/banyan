package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import org.springframework.boot.origin.Origin;
import org.springframework.boot.origin.OriginLookup;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 解密包装器：把一个配置源包起来，读取时解密其中的密文值。
 *
 * <p>形态上有三个硬要求，缺一个都会让 Spring 的绑定静默退化：</p>
 * <ol>
 *   <li>必须是 {@link EnumerablePropertySource} 子类——否则 {@code SpringConfigurationPropertySource}
 *       判定为不可完整枚举，宽松绑定失效；</li>
 *   <li>必须保留原 name——{@code MutablePropertySources.replace} 按 name 定位；</li>
 *   <li>必须实现 {@link OriginLookup} 并委托——否则丢失配置文件行号等来源信息。</li>
 * </ol>
 *
 * <p>启动时 {@link #preDecrypt()} 把源里所有密文解一遍，结果按密文本身缓存：
 * 密钥错误、密文被篡改、算法标识未知都在启动时暴露，后续读取不再付密钥派生的成本。
 * 缓存不用属性名做 key——底层源的值变了，缓存 key 跟着变，不会返回旧值。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class DecryptingPropertySource extends EnumerablePropertySource<Object> implements OriginLookup<String> {

    /** 被委托的原配置源。 */
    private final PropertySource<?> delegate;

    /** 解密器。 */
    private final ConfigDecryptor decryptor;

    /** 密文 → 明文缓存，按密文本身做 key。 */
    private final ConcurrentHashMap<String, String> decrypted = new ConcurrentHashMap<>();

    /**
     * 包装一个配置源。
     *
     * @param delegate  原配置源
     * @param decryptor 解密器
     */
    DecryptingPropertySource(PropertySource<?> delegate, ConfigDecryptor decryptor) {
        super(delegate.getName(), delegate.getSource());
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
     * 预解密源里所有密文，结果填进缓存。
     *
     * <p>在启动时调用一次：密钥错误、密文被篡改、算法标识未知都要在这里暴露，
     * 不能等到某个键被读到才炸。预解密后，后续读取直接命中缓存，不再付密钥派生的成本。</p>
     *
     * @throws IllegalArgumentException 任意密文解密失败
     */
    void preDecrypt() {
        if (!(delegate instanceof EnumerablePropertySource<?> enumerable)) {
            return;
        }
        for (String name : enumerable.getPropertyNames()) {
            Object value = enumerable.getProperty(name);
            if (value instanceof OriginTrackedValue tracked) {
                if (tracked.getValue() instanceof String text && decryptor.isCiphertext(text)) {
                    decryptText(name, text);
                }
            } else if (value instanceof String text && decryptor.isCiphertext(text)) {
                decryptText(name, text);
            }
        }
    }

    @Override
    public Object getProperty(String name) {
        Object value = delegate.getProperty(name);
        if (value instanceof OriginTrackedValue tracked) {
            return decryptTracked(name, tracked);
        }
        if (value instanceof String text) {
            return decryptText(name, text);
        }
        return value;
    }

    @Override
    public String[] getPropertyNames() {
        if (delegate instanceof EnumerablePropertySource<?> enumerable) {
            return enumerable.getPropertyNames();
        }
        return new String[0];
    }

    @Override
    public Origin getOrigin(String name) {
        if (delegate instanceof OriginLookup<?> originLookup) {
            @SuppressWarnings("unchecked")
            OriginLookup<String> typed = (OriginLookup<String>) originLookup;
            return typed.getOrigin(name);
        }
        return null;
    }

    @Override
    public boolean isImmutable() {
        if (delegate instanceof OriginLookup<?> originLookup) {
            return originLookup.isImmutable();
        }
        return false;
    }

    @Override
    public String getPrefix() {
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
                    name, getName(), e.getMessage()), e);
        }
    }
}
