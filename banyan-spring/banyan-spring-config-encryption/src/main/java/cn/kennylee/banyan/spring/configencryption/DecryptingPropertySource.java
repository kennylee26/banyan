package cn.kennylee.banyan.spring.configencryption;

import org.springframework.boot.origin.Origin;
import org.springframework.boot.origin.OriginLookup;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

/**
 * 非 Map 支撑的配置源的解密包装器。
 *
 * <p>形态上有三个硬要求，缺一个都会让 Spring 的绑定静默退化：</p>
 * <ol>
 *   <li>必须是 {@link EnumerablePropertySource} 子类——否则 {@code SpringConfigurationPropertySource}
 *       判定为不可完整枚举，宽松绑定失效；</li>
 *   <li>必须保留原 name——{@code MutablePropertySources.replace} 按 name 定位；</li>
 *   <li>必须实现 {@link OriginLookup} 并委托——否则丢失配置文件行号等来源信息。</li>
 * </ol>
 *
 * <p>Map 支撑的源由 {@link DecryptingMapPropertySource} 处理：Spring 生态里有代码按名字取源后
 * 强转成 {@code MapPropertySource}，本变体不满足那些强转。</p>
 *
 * <p>启动时 {@link #preDecrypt()} 把源里所有密文解一遍，结果按密文本身缓存：
 * 密钥错误、密文被篡改、算法标识未知都在启动时暴露，后续读取不再付密钥派生的成本。
 * 缓存不用属性名做 key——底层源的值变了，缓存 key 跟着变，不会返回旧值。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class DecryptingPropertySource extends EnumerablePropertySource<Object>
        implements DecryptingSource, OriginLookup<String> {

    /** 解密逻辑。 */
    private final DecryptingValues values;

    /**
     * 包装一个配置源。
     *
     * @param delegate  原配置源
     * @param decryptor 解密器
     */
    DecryptingPropertySource(PropertySource<?> delegate, ConfigDecryptor decryptor) {
        super(delegate.getName(), delegate.getSource());
        this.values = new DecryptingValues(delegate, decryptor);
    }

    @Override
    public PropertySource<?> delegate() {
        return values.delegate();
    }

    @Override
    public void preDecrypt() {
        values.preDecrypt();
    }

    @Override
    public Object getProperty(String name) {
        return values.get(name);
    }

    @Override
    public String[] getPropertyNames() {
        return values.names();
    }

    @Override
    public Origin getOrigin(String name) {
        return values.origin(name);
    }

    @Override
    public boolean isImmutable() {
        return values.immutable();
    }

    @Override
    public String getPrefix() {
        return values.prefix();
    }
}
