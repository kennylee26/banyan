package cn.kennylee.banyan.spring.configencryption;

import org.springframework.boot.origin.Origin;
import org.springframework.boot.origin.OriginLookup;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

import java.util.Map;

/**
 * Map 支撑的配置源的解密包装器。
 *
 * <p>Spring 生态里有代码按名字取配置源后强转成 {@link MapPropertySource}：
 * {@code SpringBootTestRandomPortEnvironmentPostProcessor}（任何 {@code @SpringBootTest} 都会走到）、
 * {@code TestPropertySourceUtils.addInlinedPropertiesToEnvironment}，以及
 * {@code ServerPortInfoApplicationContextInitializer} 等写 {@code server.ports} 的初始化器。
 * 本变体让这些强转继续成立。</p>
 *
 * <p>{@code getSource()} 透传委托的 Map：那些代码会 {@code getSource().put(...)} 写回，
 * 写入必须穿透到委托，否则 {@code delegate.getProperty()} 读不到。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class DecryptingMapPropertySource extends MapPropertySource implements DecryptingSource, OriginLookup<String> {

    /** 解密逻辑。 */
    private final DecryptingValues values;

    /**
     * 包装一个 Map 支撑的配置源。
     *
     * @param delegate  原配置源，其 {@code getSource()} 必须是 Map
     * @param decryptor 解密器
     */
    @SuppressWarnings("unchecked")
    DecryptingMapPropertySource(PropertySource<?> delegate, ConfigDecryptor decryptor) {
        super(delegate.getName(), (Map<String, Object>) delegate.getSource());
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
