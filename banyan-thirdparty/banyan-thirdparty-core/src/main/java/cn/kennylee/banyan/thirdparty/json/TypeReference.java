package cn.kennylee.banyan.thirdparty.json;

/**
 * 带泛型参数的目标类型。
 *
 * <p>核心模块纯 JDK 实现，通过子类的泛型超类取泛型参数。用法：</p>
 *
 * <pre>{@code
 * TypeReference<List<Order>> type = new TypeReference<>() {};
 * }</pre>
 *
 * @param <T> 目标类型
 * @author kennylee
 * @since 0.1.0
 */
public abstract class TypeReference<T> {

    /** 目标类型。 */
    private final java.lang.reflect.Type type;

    /**
     * 构造实例并取泛型参数。
     */
    protected TypeReference() {
        java.lang.reflect.Type superclass = getClass().getGenericSuperclass();
        if (!(superclass instanceof java.lang.reflect.ParameterizedType parameterized)) {
            throw new IllegalArgumentException("TypeReference 必须带泛型参数，例如 new TypeReference<List<Order>>() {}");
        }
        this.type = parameterized.getActualTypeArguments()[0];
    }

    /**
     * 获取目标类型。
     *
     * @return 目标类型
     */
    public java.lang.reflect.Type getType() {
        return type;
    }
}
