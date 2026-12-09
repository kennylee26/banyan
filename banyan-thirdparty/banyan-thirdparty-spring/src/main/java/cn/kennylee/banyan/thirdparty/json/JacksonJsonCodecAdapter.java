package cn.kennylee.banyan.thirdparty.json;

import cn.kennylee.banyan.commons.spring.json.JsonCodec;

import java.lang.reflect.Type;
import java.util.Objects;

/**
 * 把 core 的 JSON 编解码接口适配到 commons-spring 的实现。
 *
 * <p>两个接口的签名不同：core 用 {@link TypeReference} 并返回带类型的值，
 * commons-spring 用 {@link Type} 并返回 {@code Object}。本适配器完成类型转换后委托。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class JacksonJsonCodecAdapter implements cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec {

    /** 被委托的 commons-spring 编解码。 */
    private final JsonCodec delegate;

    /**
     * 构造适配器，使用 commons-spring 的默认 Jackson 实现。
     */
    public JacksonJsonCodecAdapter() {
        this(new cn.kennylee.banyan.commons.spring.json.JacksonJsonCodec());
    }

    /**
     * 构造适配器，委托给定的编解码。
     *
     * @param delegate 被委托的编解码，非空
     */
    public JacksonJsonCodecAdapter(JsonCodec delegate) {
        this.delegate = Objects.requireNonNull(delegate, "被委托的编解码不能为空");
    }

    @Override
    public String toJson(Object value) {
        return delegate.toJson(value);
    }

    @Override
    public <T> T fromJson(String json, Class<T> type) {
        return delegate.fromJson(json, type);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T fromJson(String json, TypeReference<T> type) {
        Type resolved = type.getType();
        return (T) delegate.fromJson(json, resolved);
    }

    /**
     * 获取被委托的编解码。
     *
     * @return 被委托的编解码
     */
    protected JsonCodec delegate() {
        return delegate;
    }
}
